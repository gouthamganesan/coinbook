package dev.goutham.chit

import android.app.Application
import androidx.lifecycle.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import java.time.LocalDate

data class UiState(val entries:List<Entry> = emptyList(),val budget:Long=3_000_000,val theme:String="system",val palette:String="peony",val totalMessages:Int=0,val pending:Int=0,val ignored:Int=0,val errors:Int=0,val done:Int=0,val paused:Boolean=false,val sms:Boolean=true,val errorSummary:String="",val smsPermission:Boolean=false,val categoryLabels:Map<String,String> = categories)
/** Resolve the exact candidates displayed in a duplicate prompt, retaining the first new payment. */
internal fun remainingAfterUsingExisting(entries:List<Entry>,conflicts:List<Pair<Entry,EntryDuplicate>>,current:List<Entry>):List<Entry>{
 for((candidate,duplicate) in conflicts){
  check(entries.any{it===candidate}){"This batch changed. Compare its entries again."}
  val existing=if(duplicate.existing.id>0)current.firstOrNull{it.id==duplicate.existing.id}else entries.firstOrNull{it===duplicate.existing}
  check(existing!=null&&entryDuplicate(candidate,existing)!=null){"The matching entry changed. Compare this batch again."}
 }
 return entries.filterNot{entry->conflicts.any{it.first===entry}}
}
class ChitViewModel(app:Application,private val savedState:SavedStateHandle):AndroidViewModel(app){
 val store=(app as ChitApp).store;val engine=(app as ChitApp).engine
 internal val imports=StatementImportController(app,engine,store,viewModelScope)
 internal val duplicatePrompt=MutableStateFlow<DuplicateSavePrompt?>(null)
 private var duplicateRetry:(()->Unit)?=null
 private var duplicateKeepExisting:(()->Unit)?=null
 internal fun resolveDuplicateSave(confirm:Boolean){val retry=duplicateRetry;val blocked=duplicatePrompt.value?.blocking!=false;duplicateRetry=null;duplicateKeepExisting=null;duplicatePrompt.value=null;if(confirm&&!blocked)retry?.invoke()}
 internal fun useExistingDuplicate(){val action=duplicateKeepExisting;resolveDuplicateSave(false);action?.invoke()}
 private fun requestDuplicateSave(error:EntryDuplicateException,retry:()->Unit,useExisting:(()->Unit)?=null){
  duplicateRetry=if(error.duplicate.blocking)null else retry;duplicateKeepExisting=useExisting
  duplicatePrompt.value=DuplicateSavePrompt(error.conflicts,error.duplicate.blocking,useExisting!=null)
 }
 val reviewRequest=MutableStateFlow<String?>(null)
 val ui=MutableStateFlow(UiState());val notice=MutableStateFlow("");val previews=MutableStateFlow<List<Entry>>(emptyList());val answer=MutableStateFlow("")
 private var draftRevision=0L
 val draft=MutableStateFlow(savedState.get<String>("draft").orEmpty());val draftMessage=MutableStateFlow("");val categoryError=MutableStateFlow("");val analyzing=MutableStateFlow(false);val saving=MutableStateFlow(false);private val scanning=MutableStateFlow(false)
 val busy=combine(analyzing,saving,scanning,imports.state){a,s,r,i->a||s||r||i.working}.stateIn(viewModelScope,SharingStarted.Eagerly,false)
 private val drafts=DraftAnalyzer(viewModelScope,engine::typed,::applyTypedResult,
  onError={draftMessage.value=if(it is TimeoutCancellationException)"This is taking longer than usual. Tap the arrow to retry." else "Couldn’t read this entry. Tap the arrow to retry or fill in the fields above."},
  onAnalyzing={analyzing.value=it;refreshNanoPriority()},
  eligible={it.trim().length>=4 && it.any(Char::isLetter) && (moneyEvidence(it,true).isNotEmpty() || it.trim().split(Regex("\\s+")).size>=2)})
 private fun refreshNanoPriority(){engine.userInputBusy=analyzing.value||imports.state.value.working}
 init{
  drafts.update(draft.value)
  viewModelScope.launch(start=CoroutineStart.UNDISPATCHED){imports.state.collect{refreshNanoPriority()}}
  viewModelScope.launch{store.revision.collect{refresh()}}
 }
 override fun onCleared(){duplicateRetry=null;duplicateKeepExisting=null;engine.userInputBusy=false;super.onCleared()}
 private suspend fun refresh(){ui.value=withContext(Dispatchers.IO){UiState(store.entries(),store.readSetting("budget","3000000").toLongOrNull()?:3000000,store.readSetting("theme","system"),store.readSetting("palette","peony"),store.count("all"),store.count("pending"),store.count("ignored"),store.count("error"),store.count("done"),store.readSetting("paused")=="yes",store.readSetting("sms","yes")=="yes",store.errorSummary(),getApplication<Application>().checkSelfPermission(android.Manifest.permission.READ_SMS)==android.content.pm.PackageManager.PERMISSION_GRANTED && getApplication<Application>().checkSelfPermission(android.Manifest.permission.RECEIVE_SMS)==android.content.pm.PackageManager.PERMISSION_GRANTED,store.categoryMap())}
  val request=reviewRequest.value
  if(request!=null && ui.value.entries.none{it.sourceId==request}){
   val state=withContext(Dispatchers.IO){store.readableDatabase.rawQuery("SELECT state FROM messages WHERE id=?",arrayOf(request)).use{if(it.moveToFirst())it.getString(0)else null}}
   if(reviewRequest.value==request && state in listOf("ignored","error")){
    reviewRequest.value=null;notice.value=if(state=="ignored")"This message didn’t contain a completed expense."else"Couldn’t read this message. Retry it in Settings → Messages."
   }
  }
 }
 fun requestReview(sourceId:String){reviewRequest.value=sourceId;viewModelScope.launch{refresh()}}
 fun consumeReviewRequest(){reviewRequest.value=null}
 fun clearCategoryError(){categoryError.value=""}
 fun addCategory(name:String,onSuccess:(String)->Unit){
  if(saving.value)return;saving.value=true;categoryError.value=""
  viewModelScope.launch{try{val id=withContext(Dispatchers.IO){store.addCategory(name)};refresh();onSuccess(id)}catch(e:IllegalArgumentException){categoryError.value=e.message?:"Choose a different category name"}catch(_:Exception){categoryError.value="Couldn’t save the category. Try again."}finally{saving.value=false}}
 }
 fun renameCategory(id:String,name:String,onSuccess:()->Unit={}){
  if(saving.value)return;saving.value=true;categoryError.value=""
  viewModelScope.launch{try{withContext(Dispatchers.IO){store.renameCategory(id,name)};refresh();onSuccess()}catch(e:IllegalArgumentException){categoryError.value=e.message?:"Choose a different category name"}catch(_:Exception){categoryError.value="Couldn’t rename the category. Try again."}finally{saving.value=false}}
 }
 fun setting(k:String,v:String){viewModelScope.launch(Dispatchers.IO){store.setting(k,v)}}
 fun save(e:Entry,onSuccess:()->Unit={})=saveEntry(e,false,onSuccess)
 private fun saveEntry(e:Entry,allowLikelyDuplicates:Boolean,onSuccess:()->Unit){
  if(saving.value)return;saving.value=true
  viewModelScope.launch{try{
   withContext(Dispatchers.IO){store.save(e,allowLikelyDuplicates)}
   notice.value=if(e.status=="excluded")"Excluded from your budget" else "Saved to your ledger";onSuccess()
  }catch(error:EntryDuplicateException){
   val original=if(e.id>0)withContext(Dispatchers.IO){store.entries().firstOrNull{it.id==e.id}}else null
   val keep:(()->Unit)?=when{
    e.id==0L->{{viewModelScope.launch{saving.value=true;try{
     withContext(Dispatchers.IO){val current=store.entries().firstOrNull{it.id==error.duplicate.existing.id};check(current!=null&&entryDuplicate(e,current)!=null)}
     notice.value="Kept the existing entry";onSuccess()
    }catch(_:Exception){notice.value="These entries changed. Review them again before choosing."}finally{saving.value=false}}}}
    original!=null&&original.status=="review"&&entryDuplicate(original,error.duplicate.existing)!=null->{{viewModelScope.launch{saving.value=true;try{withContext(Dispatchers.IO){store.dismissDuplicate(e.id,error.duplicate.existing.id)};notice.value="Kept the existing entry";onSuccess()}catch(_:Exception){notice.value="These entries changed. Review them again before choosing."}finally{saving.value=false}}}}
    else->null
   }
   requestDuplicateSave(error,retry={saveEntry(e,true,onSuccess)},useExisting=keep)
  }
  catch(_:Exception){notice.value="Couldn’t save the entry. Please try again."}finally{saving.value=false}}
 }
 fun delete(e:Entry,onSuccess:()->Unit={}){if(saving.value)return;saving.value=true;viewModelScope.launch{try{withContext(Dispatchers.IO){store.delete(e.id)};notice.value="Entry removed";onSuccess()}catch(_:Exception){notice.value="Couldn’t remove the entry. Please try again."}finally{saving.value=false}}}
 fun pause(){setting("paused",if(ui.value.paused)"no" else "yes")}
 fun scan(){if(scanning.value)return;scanning.value=true;viewModelScope.launch{store.setting("scan_requested","yes");try{val n=scanInbox(getApplication());store.setting("scan_requested","no");notice.value="Read $n received messages. Analysis continues while Chit is open.";store.retry();store.setting("paused","no")}catch(e:Exception){notice.value="Could not read SMS. Check permission and try again."}finally{scanning.value=false}}}
 fun retry(){viewModelScope.launch(Dispatchers.IO){store.retry();store.setting("paused","no")}}
 private var foreground=false
 private var draftPageActive=false
 fun setDraftPageActive(active:Boolean){draftPageActive=active;drafts.setActive(active&&foreground)}
 fun setDraftActive(active:Boolean){foreground=active;drafts.setActive(active&&draftPageActive);if(active)viewModelScope.launch{refresh()}}
 fun cancelInference(){foreground=false;drafts.setActive(false);imports.pause()}
 fun onDraftChanged(text:String){if(saving.value)return;draftRevision++;savedState["draft"]=text;draft.value=text;previews.value=emptyList();answer.value="";draftMessage.value="";drafts.update(text)}
 fun cancelPreview(){drafts.dismiss();previews.value=emptyList();draftMessage.value=""}
 fun submit(text:String){if(saving.value||analyzing.value)return;draft.value=text;draftMessage.value="";answer.value="";previews.value=emptyList();drafts.submit(text)}
 private fun applyTypedResult(text:String,result:org.json.JSONObject){
  val categoryMap=store.categoryMap()
  when(result.optString("kind")){
   "entries"->{val list=groundedEntries(text,result,categoryMap);previews.value=list;if(list.isEmpty())draftMessage.value="Add an amount, like ‘250 coffee yesterday’."}
   "ask"->{val period=result.optString("period","month");val cats=result.optJSONArray("categories");val allowed=if(cats==null)emptyList() else (0 until cats.length()).mapNotNull{resolveCategory(cats.optString(it),categoryMap)};val merchant=result.optString("merchant").take(100);val direction=if(result.optString("direction")=="in")"in" else "out";val from=periodStart(period);val end=if(period=="yesterday")LocalDate.now() else LocalDate.now().plusDays(1)
    val hits=ui.value.entries.filter{it.status=="posted"&&it.direction==direction&&it.date>=from.toString()&&it.date<end.toString()&&(allowed.isEmpty()||it.category in allowed)&&(merchant.isBlank()||it.title.contains(merchant,true))}
    val metric=result.optString("metric");val value=when(metric){"count"->"${hits.size} entries";"biggest"->hits.maxByOrNull{it.amount}?.let{"${inr(it.amount)} · ${it.title}"}?:"No matching entries";"left"->inr(ui.value.budget-ui.value.entries.filter{it.status=="posted"&&it.direction=="out"&&it.date>=LocalDate.now().withDayOfMonth(1).toString()&&it.date<=LocalDate.now().toString()}.sumOf{it.amount});else->inr(hits.sumOf{it.amount})}
    answer.value="$value\n${if(metric=="left")"Left this month" else "${if(direction=="in")"Received" else "Spent"} · $period · ${hits.size} entries"}\nCalculated from confirmed ledger entries."
   }
   else->draftMessage.value="Add an amount, or ask a question about your spending."
  }
 }
 fun cancelDraft(){draftRevision++;drafts.dismiss();previews.value=emptyList();answer.value="";savedState["draft"]="";draft.value="";draftMessage.value="";drafts.update("")}
 fun savePreviews(){saveDraftEntries(previews.value)}
 fun saveDraftEntries(entries:List<Entry>,onSuccess:()->Unit={})=saveDraftBatch(entries,false,onSuccess)
 private fun saveDraftBatch(entries:List<Entry>,allowLikelyDuplicates:Boolean,onSuccess:()->Unit){
  if(saving.value||entries.isEmpty())return
  if(entries.any{it.amount<=0||it.title.isBlank()||runCatching{LocalDate.parse(it.date)}.isFailure}){draftMessage.value="Check the amount, description and date before saving.";return}
  val list=entries.map{it.copy(status="posted")};val savedRevision=draftRevision
  drafts.dismiss();saving.value=true
  viewModelScope.launch{try{
   withContext(Dispatchers.IO){store.saveAll(list,allowLikelyDuplicates)}
   if(draftRevision==savedRevision)cancelDraft()
   notice.value="${list.size} ${if(list.size==1)"entry" else "entries"} saved";onSuccess()
  }catch(error:EntryDuplicateException){
   requestDuplicateSave(error,retry={saveDraftBatch(list,true,onSuccess)},useExisting={
    viewModelScope.launch{
     if(draftRevision!=savedRevision){draftMessage.value="This draft changed. Check its entries before saving.";return@launch}
     saving.value=true
     val remaining=try{withContext(Dispatchers.IO){remainingAfterUsingExisting(list,error.conflicts,store.entries())}}
      catch(_:Exception){draftMessage.value="The matching entries changed. Check this batch again before saving.";null}
      finally{saving.value=false}
     if(remaining!=null){
      if(remaining.isEmpty()){if(draftRevision==savedRevision)cancelDraft();notice.value="Kept the existing entries";onSuccess()}
      else saveDraftBatch(remaining,false,onSuccess)
     }
    }
   })
  }catch(_:Exception){draftMessage.value="Couldn’t save your entries. Please try again."}finally{saving.value=false}}
 }
}
