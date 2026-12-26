package dev.goutham.chit

import android.app.Application
import androidx.lifecycle.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import org.json.JSONObject
import java.time.LocalDate

data class UiState(val entries:List<Entry> = emptyList(),val budget:Long=3_000_000,val theme:String="system",val totalMessages:Int=0,val pending:Int=0,val ignored:Int=0,val errors:Int=0,val done:Int=0,val paused:Boolean=false,val sms:Boolean=true,val errorSummary:String="",val smsPermission:Boolean=false,val categoryLabels:Map<String,String> = categories,val loaded:Boolean=false)
/** One line at the bottom of the screen, with Undo when the change can be reversed. */
internal data class Notice(val text:String,val undo:LedgerUndo?=null)

class ChitViewModel(app:Application,private val savedState:SavedStateHandle):AndroidViewModel(app){
 val store=(app as ChitApp).store;val engine=(app as ChitApp).engine
 val ui=MutableStateFlow(UiState())
 internal val notice=MutableStateFlow<Notice?>(null)
 val reviewRequest=MutableStateFlow<String?>(null)
 val categoryError=MutableStateFlow("")
 val saving=MutableStateFlow(false)
 private val scanning=MutableStateFlow(false)

 // Typed sentence: the draft text, what was read from it, or the answer to a question.
 private var draftRevision=0L
 val draft=MutableStateFlow(savedState.get<String>("draft").orEmpty())
 val draftMessage=MutableStateFlow("")
 val previews=MutableStateFlow<List<Entry>>(emptyList())
 internal val answer=MutableStateFlow<LedgerAnswer?>(null)
 val analyzing=MutableStateFlow(false)
 val busy=combine(analyzing,saving,scanning){a,s,r->a||s||r}.stateIn(viewModelScope,SharingStarted.Eagerly,false)
 private val drafts=DraftAnalyzer(viewModelScope,::readTyped,::applyTypedResult,
  onError={draftMessage.value="Couldn’t read this one. Try “250 coffee”, or fill it in by hand."},
  onAnalyzing={analyzing.value=it;engine.userInputBusy=it},
  eligible={it.trim().length>=3&&it.any(Char::isLetter)&&(moneyEvidence(it,true).isNotEmpty()||it.trim().split(Regex("\\s+")).size>=2)},pauseMillis=600)
 init{
  drafts.update(draft.value)
  viewModelScope.launch{store.revision.collect{refresh()}}
 }
 override fun onCleared(){engine.userInputBusy=false;super.onCleared()}

 internal fun say(text:String,undo:LedgerUndo?=null){notice.value=Notice(text,undo)}
 private suspend fun refresh(){
  val app=getApplication<Application>();fun granted(p:String)=app.checkSelfPermission(p)==android.content.pm.PackageManager.PERMISSION_GRANTED
  ui.value=withContext(Dispatchers.IO){UiState(store.entries().map(Entry::withPayee),store.readSetting("budget","3000000").toLongOrNull()?:3000000,store.readSetting("theme","system"),store.count("all"),store.count("pending"),store.count("ignored"),store.count("error"),store.count("done"),store.readSetting("paused")=="yes",store.readSetting("sms","yes")=="yes",store.errorSummary(),granted(android.Manifest.permission.READ_SMS)&&granted(android.Manifest.permission.RECEIVE_SMS),store.categoryMap(),true)}
  val request=reviewRequest.value
  if(request!=null&&ui.value.entries.none{it.sourceId==request}){
   val state=withContext(Dispatchers.IO){store.readableDatabase.rawQuery("SELECT state FROM messages WHERE id=?",arrayOf(request)).use{if(it.moveToFirst())it.getString(0)else null}}
   if(reviewRequest.value==request&&state in listOf("ignored","error")){
    reviewRequest.value=null;say(if(state=="ignored")"That message wasn’t a completed payment." else "Couldn’t read that message. Try again in Settings, Bank messages.")
   }
  }
 }
 fun requestReview(sourceId:String){reviewRequest.value=sourceId;viewModelScope.launch{refresh()}}
 fun consumeReviewRequest(){reviewRequest.value=null}

 // Ledger changes ---------------------------------------------------------------------------------
 /** One write at a time. A repeat goes to [onRepeat] so the screen can ask in place, never silently. */
 private fun change(failure:String,done:(LedgerUndo)->Unit,onRepeat:(EntryDuplicateException)->Unit={say(it.duplicate.message)},write:()->LedgerUndo){
  if(saving.value)return;saving.value=true
  viewModelScope.launch{
   try{val undo=withContext(Dispatchers.IO){write()};refresh();done(undo)}
   catch(e:CancellationException){throw e}
   catch(e:EntryDuplicateException){onRepeat(e)}
   catch(_:Exception){say(failure)}
   finally{saving.value=false}
  }
 }
 internal fun save(e:Entry,message:String,allowRepeat:Boolean=false,onRepeat:(EntryDuplicateException)->Unit={say(it.duplicate.message)},onSaved:()->Unit={})=
  change("Couldn’t save that. Please try again.",{say(message,it);onSaved()},onRepeat){store.save(e,allowRepeat)}
 internal fun delete(e:Entry,onDone:()->Unit={})=change("Couldn’t delete that. Please try again.",{say("Entry deleted",it);onDone()}){store.delete(e.id)}
 internal fun split(e:Entry,first:SplitPart,second:SplitPart,allowRepeat:Boolean=false,onRepeat:(EntryDuplicateException)->Unit={say(it.duplicate.message)},onDone:()->Unit={})=
  change("Couldn’t split that. Please try again.",{say("Split into ${inr(first.amount)} and ${inr(second.amount)}",it);onDone()},onRepeat){store.split(e.id,first,second,allowRepeat)}
 internal fun join(e:Entry,onDone:()->Unit={}){val id=e.splitId?:return;change("Couldn’t join those. Please try again.",{say("Back to one ${inr(e.paid)} payment",it);onDone()}){store.join(id)}}
 /** Leaves [candidate] out of the budget because [existing] already records the same payment. */
 internal fun samePayment(candidate:Entry,existing:Entry,onDone:()->Unit={})=change("These entries changed. Check them again.",{say("Counted once",it);onDone()}){store.dismissDuplicate(candidate.id,existing.id)}
 internal fun undo(u:LedgerUndo){viewModelScope.launch{
  val ok=try{withContext(Dispatchers.IO){store.undo(u)}}catch(e:CancellationException){throw e}catch(_:Exception){false}
  refresh();if(!ok)say("That entry has changed since, so it can’t be undone.")
 }}

 // Categories and settings -------------------------------------------------------------------------
 fun clearCategoryError(){categoryError.value=""}
 private fun category(write:()->String,onSuccess:(String)->Unit){
  if(saving.value)return;saving.value=true;categoryError.value=""
  viewModelScope.launch{try{val id=withContext(Dispatchers.IO){write()};refresh();onSuccess(id)}catch(e:CancellationException){throw e}catch(e:IllegalArgumentException){categoryError.value=e.message?:"Choose a different name"}catch(_:Exception){categoryError.value="Couldn’t save the category. Try again."}finally{saving.value=false}}
 }
 fun addCategory(name:String,onSuccess:(String)->Unit)=category({store.addCategory(name)},onSuccess)
 fun renameCategory(id:String,name:String,onSuccess:()->Unit={})=category({store.renameCategory(id,name);id}){onSuccess()}
 fun setting(k:String,v:String){viewModelScope.launch(Dispatchers.IO){store.setting(k,v)}}

 // Bank messages -----------------------------------------------------------------------------------
 fun pause(){setting("paused",if(ui.value.paused)"no" else "yes")}
 fun scan(){if(scanning.value)return;scanning.value=true;viewModelScope.launch{store.setting("scan_requested","yes");try{val n=scanInbox(getApplication());store.setting("scan_requested","no");say("Checked $n messages. New payments will appear as they’re read.");store.retry();store.setting("paused","no")}catch(e:CancellationException){throw e}catch(_:Exception){say("Couldn’t read messages. Check the SMS permission and try again.")}finally{scanning.value=false}}}
 fun retry(){viewModelScope.launch(Dispatchers.IO){store.retry();store.setting("paused","no")}}

 // Typed sentence ----------------------------------------------------------------------------------
 private var foreground=false;private var addOpen=false
 fun setDraftPageActive(active:Boolean){addOpen=active;drafts.setActive(active&&foreground)}
 fun setDraftActive(active:Boolean){foreground=active;drafts.setActive(active&&addOpen);if(active)viewModelScope.launch{refresh()}}
 fun cancelInference(){foreground=false;drafts.setActive(false)}
 fun onDraftChanged(text:String){if(saving.value)return;draftRevision++;savedState["draft"]=text;draft.value=text;previews.value=emptyList();answer.value=null;draftMessage.value="";drafts.update(text)}
 fun submit(){if(saving.value||analyzing.value)return;draftMessage.value="";answer.value=null;previews.value=emptyList();drafts.submit(draft.value)}
 fun cancelDraft(){draftRevision++;drafts.dismiss();previews.value=emptyList();answer.value=null;savedState["draft"]="";draft.value="";draftMessage.value="";drafts.update("")}
 /** Nano first. If it is missing, busy or slow, plain rules read simple sentences so typing always works. */
 private suspend fun readTyped(text:String):JSONObject{
  val nano=try{withTimeout(12_000){engine.typed(text)}}
   catch(e:CancellationException){currentCoroutineContext().ensureActive();null}
   catch(_:Exception){null}
  if(nano!=null&&(nano.optString("kind")=="ask"||nano.optJSONArray("entries")?.length()?:0>0))return nano
  return plainReading(text,ui.value.categoryLabels,ui.value.entries.map{it.title}.distinct())?:nano?:JSONObject().put("kind","hint")
 }
 private fun applyTypedResult(text:String,result:JSONObject){
  val labels=ui.value.categoryLabels
  when(result.optString("kind")){
   "entries"->{val list=groundedEntries(text,result,labels);previews.value=list;if(list.isEmpty())draftMessage.value="Add an amount, like “250 coffee”."}
   "ask"->if(unanswerable(text))draftMessage.value=CANNOT_ANSWER else answer.value=ledgerAnswer(text,result,ui.value.entries,labels,ui.value.budget)
   else->draftMessage.value=if(text.trim().endsWith("?"))CANNOT_ANSWER else "Add an amount, like “250 coffee”."
  }
 }
 /**
  * Saves every draft together. [separate] holds the indices the user has said are separate payments.
  * Any other repeat, including one that arrived a moment ago, goes back to the screen unsaved.
  */
 internal fun saveDrafts(entries:List<Entry>,separate:Set<Int>,onRepeat:(List<Pair<Entry,EntryDuplicate>>)->Unit,onSaved:(List<Entry>)->Unit){
  if(entries.isEmpty())return
  val rows=entries.map{it.copy(status="posted")};val revision=draftRevision
  change("Couldn’t save that. Please try again.",{undo->
   if(draftRevision==revision)cancelDraft()
   say(if(rows.size==1)"${inr(rows.single().amount)} saved" else "${rows.size} entries saved",undo);onSaved(rows)
  },{onRepeat(it.conflicts)}){
   try{store.saveAll(rows,false)}
   catch(e:EntryDuplicateException){if(e.conflicts.all{(c,d)->!d.blocking&&rows.indexOfFirst{it===c} in separate})store.saveAll(rows,true)else throw e}
  }
 }
}
