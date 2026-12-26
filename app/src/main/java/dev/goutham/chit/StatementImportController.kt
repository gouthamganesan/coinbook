package dev.goutham.chit

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import org.json.JSONObject
import java.security.MessageDigest

internal data class ImportAttachment(val uri:Uri,val name:String)
internal data class ImportState(
 val attachments:List<ImportAttachment> = emptyList(),val pastedText:String="",val password:String="",
 val working:Boolean=false,val saving:Boolean=false,val progress:String="",val entries:List<Entry> = emptyList(),val selected:Set<Int> = emptySet(),
 val duplicates:Set<Int> = emptySet(),val alreadyImported:Set<Int> = emptySet(),val warnings:List<String> = emptyList(),
 val error:String="",val complete:Boolean=false,val extractedText:String="",val partial:Boolean=false,val columnMappedDocuments:Int=0,val columnMappings:List<String> = emptyList(),
)
/** Test seam only: production always supplies the real reader, Nano and SQLite operations below. */
internal data class StatementImportServices(
 val read:suspend(ImportAttachment,String,(String)->Unit)->StatementDocument,
 val analyze:suspend(String)->JSONObject,
 val existing:suspend()->List<Entry>,
 val labels:suspend()->Map<String,String>,
 val saveNew:suspend(List<Entry>)->Unit,
 val saveReviewed:(suspend(List<Entry>,Boolean)->Unit)?=null,
 val schema:(suspend(String)->JSONObject)?=null,
)
internal class StatementImportController(
 private val scope:CoroutineScope,private val services:StatementImportServices,
 private val attachmentName:(Uri)->String={"Statement"},
){
 constructor(context:Context,engine:LocalEngine,store:LedgerStore,scope:CoroutineScope):this(scope,StatementImportServices(
  read={file,password,progress->readStatement(context,file.uri,password,progress)},
  analyze=engine::statement,
  schema=engine::statementSchema,
  existing={withContext(Dispatchers.IO){store.entries()}},
  labels={withContext(Dispatchers.IO){store.categoryMap()}},
  saveNew={rows->withContext(Dispatchers.IO){store.saveNewImports(rows);Unit}},
  saveReviewed={rows,allow->withContext(Dispatchers.IO){store.saveNewImports(rows,allowLikelyDuplicates=allow);Unit}},
 ),{uri->kotlin.runCatching{context.contentResolver.query(uri,arrayOf(OpenableColumns.DISPLAY_NAME),null,null,null)?.use{if(it.moveToFirst())it.getString(0)else null}}.getOrNull()?:"Statement"})
 val state=MutableStateFlow(ImportState())
 private var job:Job?=null
 private var generation=0
 private var committing=false
 private fun mutate(version:Int,change:(ImportState)->ImportState){if(version==generation)state.update(change)}
 private fun changeSource(change:(ImportState)->ImportState){
  if(committing)return
  generation++;job?.cancel();job=null
  state.update{change(it).copy(working=false,saving=false,progress="",complete=false,partial=false,error="",entries=emptyList(),selected=emptySet(),duplicates=emptySet(),alreadyImported=emptySet(),warnings=emptyList(),extractedText="",columnMappedDocuments=0,columnMappings=emptyList())}
 }
 fun addAttachments(uris:List<Uri>){
  if(committing)return
  val unique=(state.value.attachments.map{it.uri}+uris).distinct()
  if(unique.size>6){state.update{it.copy(error="Choose up to 6 files at a time.")};return}
  if(unique==state.value.attachments.map{it.uri})return
  changeSource{it.copy(attachments=unique.map{uri->ImportAttachment(uri,attachmentName(uri))})}
 }
 fun removeAttachment(uri:Uri){if(state.value.attachments.any{it.uri==uri})changeSource{it.copy(attachments=it.attachments.filterNot{a->a.uri==uri})}}
 fun setText(value:String){if(value!=state.value.pastedText)changeSource{it.copy(pastedText=value)}}
 fun setPassword(value:String){if(value!=state.value.password)changeSource{it.copy(password=value)}}
 fun toggle(index:Int){if(!state.value.working&&index in state.value.entries.indices&&index !in state.value.alreadyImported)state.update{it.copy(selected=if(index in it.selected)it.selected-index else it.selected+index)}}
 fun selectAll(value:Boolean){if(!state.value.working)state.update{it.copy(selected=if(value)it.entries.indices.filterNot{i->i in it.alreadyImported}.toSet()else emptySet())}}
 fun updateEntry(original:Entry,updated:Entry){
  if(state.value.working)return
  val index=state.value.entries.indexOfFirst{it===original||(original.sourceId!=null&&it.sourceId==original.sourceId)};if(index<0)return
  state.update{it.copy(entries=it.entries.toMutableList().apply{set(index,updated.copy(id=0,sourceId=original.sourceId,status="review"))})}
 }
 fun cancelWork(){
  if(committing||!state.value.working)return
  generation++;job?.cancel();job=null
  state.update{it.copy(working=false,saving=false,progress="",password="",complete=false,partial=true,warnings=(it.warnings+"Analysis stopped. Only detected entries are shown; some content was not analyzed.").distinct())}
 }
 fun pause(){if(state.value.working&&!committing)cancelWork()}
 fun reset(){if(committing)return;generation++;job?.cancel();job=null;state.value=ImportState()}
 fun analyze(){
  if(state.value.working||committing)return
  val initial=state.value
  if(initial.attachments.isEmpty()&&initial.pastedText.isBlank()){state.update{it.copy(error="Choose a statement or paste some text first.")};return}
  if(initial.pastedText.length>100_000){state.update{it.copy(error="Paste up to 100,000 characters at a time.")};return}
  val version=++generation
  state.update{it.copy(working=true,saving=false,progress="Reading your statement…",entries=emptyList(),selected=emptySet(),duplicates=emptySet(),alreadyImported=emptySet(),warnings=emptyList(),error="",complete=false,partial=false,extractedText="",columnMappedDocuments=0,columnMappings=emptyList())}
  job=scope.launch{
   var partial=false
   var stoppedReason:String?=null
   fun warn(message:String){partial=true;mutate(version){it.copy(warnings=(it.warnings+message).distinct())}}
   try{
    val documents=mutableListOf<StatementDocument>()
    if(initial.pastedText.isNotBlank())documents.add(StatementDocument("Pasted text",initial.pastedText))
    for(file in initial.attachments){
     ensureActive();mutate(version){it.copy(progress="Reading ${file.name}…")}
     try{
      val document=services.read(file,initial.password){progress->mutate(version){it.copy(progress=progress)}}
      ensureActive();if(version!=generation)return@launch
      documents.add(document)
     }catch(e:CancellationException){throw e}catch(e:Exception){warn("${file.name}: ${e.message?:"Couldn’t read this file."}")}
    }
    mutate(version){it.copy(extractedText=documents.joinToString("\n\n"){d->d.name+"\n"+d.text})}
    val labels=services.labels()
    suspend fun appendBindings(document:StatementDocument,bindings:List<GroundedStatementEntry>,part:String){
     val existing=services.existing()
     ensureActive();if(version!=generation)return
     val previous=state.value.entries
     val (combined,marks)=withContext(Dispatchers.Default){
      val documentHash=importHash(document.text.trim())
      val newEntries=bindings.map{binding->
       // Identity uses source evidence location, not model wording or later user edits.
       binding.entry.copy(status="review",sourceId="import:"+importHash("$documentHash|$part|${binding.sourceOffset}"),sender=document.name,note=binding.entry.note+" · Imported from ${document.name}; review against the statement")
      }
      val rows=previous+newEntries
      rows to importDuplicateMarks(rows,existing)
     }
     ensureActive();if(version!=generation)return
     mutate(version){old->
      val newSelection=(previous.size until combined.size).filterNot{it in marks.first||it in marks.second||combined[it].note.contains("Balance check failed")||combined[it].note.contains("Statement totals differ")||combined[it].note.contains("Check column mapping")}
      old.copy(entries=combined,alreadyImported=marks.first,duplicates=marks.second,selected=(old.selected+newSelection).toSet())
     }
    }
    for(document in documents){
     ensureActive();mutate(version){it.copy(warnings=(it.warnings+document.warnings).distinct())}
     var structured=withContext(Dispatchers.Default){structuredStatementEntries(document.text,labels)}
     if(!structured.recognized){
      val sample=withContext(Dispatchers.Default){statementSchemaSample(document.text)}
      if(sample!=null){
       val schema=services.schema
       if(stoppedReason!=null||schema==null){warn("${document.name}: Column mapping unavailable. Check the statement headings and try again later.");continue}
       mutate(version){it.copy(progress="Identifying ${document.name} columns…")}
       try{
        val mapping=schema(sample)
        ensureActive();if(version!=generation)return@launch
        structured=withContext(Dispatchers.Default){structuredStatementEntries(document.text,labels,mapping)}
       }catch(e:TimeoutCancellationException){
        stoppedReason=importModelStopReason(e);warn("${document.name}: Column mapping unavailable. $stoppedReason");continue
       }catch(e:CancellationException){throw e}catch(e:Exception){
        val stop=importModelStopReason(e);if(stop!=null)stoppedReason=stop
        warn("${document.name}: Column mapping unavailable. ${stop?:modelErrorReason(e)}");continue
       }
       if(!structured.recognized){warn("${document.name}: Couldn’t safely identify the amount columns. Check the statement headings before trying again.");continue}
      }
     }
     if(structured.recognized){
      mutate(version){it.copy(columnMappedDocuments=it.columnMappedDocuments+1,columnMappings=(it.columnMappings+structured.mapping).filter(String::isNotBlank).distinct(),progress="Reading ${document.name} columns…")}
      structured.warnings.forEach{warn("${document.name}: $it")}
      if(structured.entries.isEmpty()&&structured.warnings.isEmpty())warn("${document.name}: No valid transaction rows found in the statement columns.")
      appendBindings(document,structured.entries,"table")
      continue
     }
     if(stoppedReason!=null){warn("${document.name}: Analysis postponed. $stoppedReason");continue}
     val chunks=try{statementChunks(document.text)}catch(e:IllegalArgumentException){warn("${document.name}: ${e.message}");continue}
     if(chunks.isEmpty()){warn("${document.name}: No readable transaction text found.");continue}
     for((chunkIndex,chunk) in chunks.withIndex()){
      ensureActive();mutate(version){it.copy(progress="${document.name} · Part ${chunkIndex+1} of ${chunks.size}")}
      try{
       val response=services.analyze(chunk)
       ensureActive();if(version!=generation)return@launch
       val bindings=groundedStatementEntries(chunk,response,labels)
       val grounded=bindings.map{it.entry}
       val returned=response.optJSONArray("entries")
       if(response.optString("kind","entries")!="entries"||returned==null)warn("${document.name}, part ${chunkIndex+1}: Unexpected extraction format; check the source.")
       if(returned!=null&&returned.length()>grounded.size)warn("${document.name}, part ${chunkIndex+1}: Some returned rows failed source validation and were not included.")
       val likelyRows=chunk.lineSequence().count{line->moneyEvidence(line,true).any{!balanceEvidence(line,it)}}
       if(grounded.size<likelyRows)warn("${document.name}, part ${chunkIndex+1}: Some amount-bearing lines may not have been detected. Compare the batch with the source.")
       appendBindings(document,bindings,chunkIndex.toString())
      }catch(e:TimeoutCancellationException){
       stoppedReason=importModelStopReason(e);warn("${document.name}, part ${chunkIndex+1}: $stoppedReason");break
      }catch(e:CancellationException){throw e}catch(e:Exception){
       val stop=importModelStopReason(e)
       warn("${document.name}, part ${chunkIndex+1}: ${stop?:modelErrorReason(e)}")
       if(stop!=null){stoppedReason=stop;break}
      }
     }
    }
    mutate(version){it.copy(working=false,progress="",password="",complete=!partial,partial=partial,error=stoppedReason?:if(it.entries.isEmpty())"No entries found. Check the source or try a clearer image or smaller statement."else"",warnings=if(partial)(it.warnings+"This is a partial batch. Only detected entries are shown.").distinct()else it.warnings)}
   }catch(e:CancellationException){mutate(version){it.copy(complete=false,partial=true)};throw e}
   catch(e:Exception){mutate(version){it.copy(working=false,password="",progress="",complete=false,partial=true,error=e.message?:"Couldn’t process this statement. Try again.")}}
   finally{mutate(version){it.copy(working=false,password="")}}
  }
 }
 fun saveSelected(onSuccess:()->Unit){
  val current=state.value;if(current.working||current.selected.isEmpty()||committing)return
  val version=++generation;committing=true
  state.update{it.copy(working=true,saving=true,progress="Checking selected entries…",error="")}
  // Start immediately; once saving begins, lifecycle cancellation cannot interrupt the atomic batch.
  job=scope.launch(start=CoroutineStart.UNDISPATCHED){withContext(NonCancellable){
   try{
    val existing=services.existing()
    val marks=withContext(Dispatchers.Default){importDuplicateMarks(current.entries,existing)}
    val newWarnings=(marks.second-current.duplicates).intersect(current.selected)-marks.first
    if(newWarnings.isNotEmpty()){
     mutate(version){it.copy(working=false,saving=false,progress="",duplicates=marks.second,alreadyImported=marks.first,selected=it.selected-newWarnings-marks.first,error="Your ledger changed. New possible duplicates are unselected; review them before adding.")}
     return@withContext
    }
    val rows=current.selected.sorted().filterNot{it in marks.first}.mapNotNull{current.entries.getOrNull(it)}
    if(rows.isNotEmpty()){
     val posted=rows.map{it.copy(id=0,status="posted")}
     val allowLikely=current.selected.any{it in marks.second}
     services.saveReviewed?.invoke(posted,allowLikely)?:services.saveNew(posted)
    }
    if(version==generation){state.value=ImportState();onSuccess()}
   }catch(_:Exception){mutate(version){it.copy(working=false,saving=false,progress="",error="Couldn’t add these entries. Your batch is still here; try again.")}}
   finally{committing=false;mutate(version){it.copy(working=false,saving=false,progress="")}}
  }}
 }
}
/** Match exactly the valid money selections that groundedEntries retained, preserving output order. */
internal fun groundedMoneyIndices(text:String,result:JSONObject):List<Int>{
 val evidence=moneyEvidence(text,true);val used=mutableSetOf<Int>();val rows=result.optJSONArray("entries")?:return emptyList()
 return buildList{for(i in 0 until rows.length()){
  val row=rows.optJSONObject(i)?:continue;val index=row.optInt("amountIndex",-1)
  val money=evidence.firstOrNull{it.index==index}?:continue
  if(index in used||balanceEvidence(text,money)||row.optString("direction") !in listOf("in","out"))continue
  used.add(index);add(money.offset)
 }}
}
internal fun importDuplicateMarks(rows:List<Entry>,existing:List<Entry>):Pair<Set<Int>,Set<Int>>{
 // Source identity is independent of money; all other duplicate rules require equal money/direction.
 val sources=mutableMapOf<String,MutableList<Entry>>()
 val amounts=mutableMapOf<Pair<Long,String>,MutableList<Entry>>()
 fun index(entry:Entry){
  entry.sourceId?.takeIf{it.isNotBlank()}?.let{sources.getOrPut(it){mutableListOf()}.add(entry)}
  amounts.getOrPut(entry.amount to entry.direction){mutableListOf()}.add(entry)
 }
 existing.forEach(::index)
 val already=mutableSetOf<Int>();val duplicates=mutableSetOf<Int>()
 rows.forEachIndexed{i,row->
  val sameSource=row.sourceId?.takeIf{it.isNotBlank()}?.let{sources[it]}.orEmpty()
  var blocked=sameSource.any{entryDuplicate(row,it)?.blocking==true}
  var likely=false
  if(!blocked){
   for(candidate in amounts[row.amount to row.direction].orEmpty()){
    val match=entryDuplicate(row,candidate)?:continue
    if(match.blocking){blocked=true;break}
    likely=true
   }
  }
  if(blocked)already.add(i)else if(likely)duplicates.add(i)
  // Include every earlier row, even one already marked duplicate, matching review/save semantics.
  index(row)
 }
 return already to duplicates
}
internal fun importHash(text:String)=MessageDigest.getInstance("SHA-256").digest(text.toByteArray()).joinToString(""){"%02x".format(it)}
internal fun possibleImportDuplicate(a:Entry,b:Entry):Boolean{
 if(a.amount!=b.amount||a.direction!=b.direction)return false
 val ar=a.transactionRef.ifBlank{reference(a.source).orEmpty()};val br=b.transactionRef.ifBlank{reference(b.source).orEmpty()}
 if(ar.isNotBlank()&&br.isNotBlank())return ar.equals(br,true)
 return a.date==b.date&&a.title.trim().equals(b.title.trim(),true)
}
/** Reader separators and identifier-only headers are context, never transaction rows. */
internal fun statementMetadataLine(line:String):Boolean {
 val value=line.trim()
 if(Regex("^-{3,}.*-{3,}$").matches(value))return true
 if(Regex("(?i)^page\\s+\\d+(?:\\s+(?:of|/)\\s*\\d+)?$").matches(value))return true
 val identifier=Regex("(?i)^(?:(?:credit|debit)\\s+card|account|a/c|acct|card|customer|client|sheet)\\b").containsMatchIn(value)
 return identifier&&moneyEvidence(value,true).isEmpty()
}
/** Never split a source row; repeat table column headers as context across bounded Nano calls. */
internal fun statementChunks(text:String):List<String>{
 val lines=text.lineSequence().map{it.trim()}.filter{it.isNotEmpty()&&!statementMetadataLine(it)}.toList()
 val header=lines.firstOrNull{Regex("(?i)date").containsMatchIn(it)&&Regex("(?i)debit|credit|withdrawal|deposit|amount").containsMatchIn(it)}?.take(240).orEmpty()
 val result=mutableListOf<String>();val current=StringBuilder();var candidates=0;var transactionLines=0
 fun flush(){if(current.isNotBlank()){result.add(current.toString());current.clear();candidates=0;transactionLines=0}}
 for(line in lines){
  require(line.length<=1800){"One line is too long to analyze safely. Split the pasted text into transaction rows."}
  val money=moneyEvidence(line,true).size
  require(money<=12){"One line contains too many amounts. Put each transaction on its own line before analyzing."}
  if(current.length+line.length+1>1850||candidates+money>12||(money>0&&transactionLines>=5)){flush();if(header.isNotBlank()&&line!=header)current.append(header).append('\n')}
  current.append(line).append('\n');candidates+=money;if(money>0)transactionLines++
 }
 flush();return result
}
