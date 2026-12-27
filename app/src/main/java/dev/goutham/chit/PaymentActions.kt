package dev.goutham.chit

import android.app.PendingIntent
import android.content.*
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.*
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.*

/** Counts, undoes and tidies up from a notification. Works the same whether or not the app was running. */
internal object PaymentActions {
 enum class Result{COUNTED,SETTLED,REPEAT}
 /** Saves exactly as Check does. A payment settled elsewhere is left alone, and a possible repeat goes back to being a question. */
 fun count(context:Context,store:LedgerStore,sourceId:String,category:String):Result=SmsNotifications.together{
  val undo=try{store.countWaiting(sourceId,category)}catch(_:EntryDuplicateException){SmsNotifications.refresh(context,store);return@together Result.REPEAT}
  val change=undo?.changes?.singleOrNull()
  if(change==null){SmsNotifications.refresh(context,store);return@together Result.SETTLED}
  SmsNotifications.counted(context,store,change.first!!,change.second!!);Result.COUNTED
 }
 /** Puts the waiting payment back and asks again. Nothing is written if the payment changed after it was counted. */
 fun undo(context:Context,store:LedgerStore,sourceId:String,title:String,category:String,note:String,counted:Int):Boolean=SmsNotifications.together{
  val now=store.entries().firstOrNull{it.sourceId==sourceId}
  // A second tap on Undo finds the payment already waiting.
  if(now?.status=="review"){SmsNotifications.arrived(context,store,sourceId);return@together true}
  val ok=now!=null&&now.hashCode()==counted&&store.undo(LedgerUndo(listOf(now.copy(status="review",title=title,category=category,note=note)),listOf(now)))
  if(ok)SmsNotifications.arrived(context,store,sourceId)else SmsNotifications.cannotUndo(context,store,sourceId)
  ok
 }
}

class PaymentActionReceiver:BroadcastReceiver(){
 override fun onReceive(context:Context,intent:Intent){
  val id=intent.getStringExtra("source")?:return
  val pending=goAsync()
  CoroutineScope(SupervisorJob()+Dispatchers.IO).launch{
   try{
    val app=context.applicationContext as ChitApp
    when(intent.action){
     COUNT->PaymentActions.count(app,app.store,id,intent.getStringExtra("category").orEmpty())
     UNDO->PaymentActions.undo(app,app.store,id,intent.getStringExtra("title").orEmpty(),intent.getStringExtra("category").orEmpty(),intent.getStringExtra("note").orEmpty(),intent.getIntExtra("counted",0))
     GONE->SmsNotifications.gone(app,app.store,id)
    }
   }catch(_:Exception){android.util.Log.w("ChitSms","A notification action could not be finished")}
   finally{pending.finish()}
  }
 }
 companion object{
  private const val COUNT="dev.goutham.chit.COUNT";private const val UNDO="dev.goutham.chit.UNDO";private const val GONE="dev.goutham.chit.GONE"
  private fun send(context:Context,action:String,sourceId:String,key:String="",extras:Intent.()->Unit={})=PendingIntent.getBroadcast(context,0,
   Intent(context,PaymentActionReceiver::class.java).setAction(action).setIdentifier("$sourceId|$key").addFlags(Intent.FLAG_RECEIVER_FOREGROUND).putExtra("source",sourceId).apply(extras),PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
  internal fun count(context:Context,sourceId:String,category:String)=send(context,COUNT,sourceId,category){putExtra("category",category)}
  /**
   * Undo has to work after the process is gone, so it carries what counting changed: the name, category and note the waiting row had.
   * The message itself is never put in an intent. The hash proves the row is still the one that was counted.
   */
  internal fun undo(context:Context,before:Entry,after:Entry)=send(context,UNDO,after.sourceId.orEmpty()){putExtra("title",before.title).putExtra("category",before.category).putExtra("note",before.note).putExtra("counted",after.hashCode())}
  /** A swiped or timed-out notification may have been the last one under the summary. */
  internal fun gone(context:Context,sourceId:String)=send(context,GONE,sourceId)
 }
}

/** "More" on a notification: only the category sheet, over whatever app is in front. */
class PickCategoryActivity:ComponentActivity(){
 private class Shown(val about:String,val likely:List<String>,val theme:String,val accent:String,val labels:Map<String,String>,val icons:Map<String,String>)
 override fun onCreate(savedInstanceState:Bundle?){super.onCreate(savedInstanceState);enableEdgeToEdge()
  val app=application as ChitApp;val store=app.store;val id=intent.getStringExtra(SOURCE)
  if(id==null){finish();return}
  lifecycleScope.launch{
   suspend fun look():Shown?=withContext(Dispatchers.IO){
    val w=store.waiting(id)?:return@withContext null;val ask=store.ask(w)
    if(!ask.canCount)null else Shown(ask.title,ask.picks.map{it.first},store.readSetting("theme","system"),store.readSetting("accent","black"),store.categoryMap(),store.perCategory(CATEGORY_ICON))
   }
   val first=try{look()}catch(e:CancellationException){throw e}catch(_:Exception){null}
   if(first==null){openInCheck(id);return@launch}
   setContent{
    var shown by remember{mutableStateOf(first)};var error by remember{mutableStateOf("")};var saving by remember{mutableStateOf(false)}
    fun pick(category:String){if(!saving){saving=true;lifecycleScope.launch{save(app,id,category)}}}
    PaperTheme(shown.theme,shown.accent,shown.labels,shown.icons){
     CategorySheet(null,shown.likely,onDismiss={if(!saving)close()},about=shown.about,newError=error,onNew={name->lifecycleScope.launch{
      try{val made=withContext(Dispatchers.IO){store.addCategory(name)};pick(made)}
      catch(e:CancellationException){throw e}catch(e:IllegalArgumentException){error=e.message?:"Choose a different name"}catch(_:Exception){error="Couldn’t save the category. Try again."}
     }},onPick=::pick)
    }
   }
  }
 }
 private suspend fun save(app:ChitApp,id:String,category:String){
  // Leaving the sheet must not stop a save halfway.
  val result=try{withContext(NonCancellable+Dispatchers.IO){PaymentActions.count(app,app.store,id,category)}}catch(e:CancellationException){throw e}catch(_:Exception){null}
  when(result){
   PaymentActions.Result.COUNTED->{if(!SmsNotifications.allowed(this))say("Counted as ${withContext(Dispatchers.IO){app.store.categoryMap()[category]}}");close()}
   PaymentActions.Result.SETTLED->{say("That payment is already sorted");close()}
   PaymentActions.Result.REPEAT->openInCheck(id)
   null->{say("Couldn’t save that. Please try again.");close()}
  }
 }
 private fun say(text:String)=Toast.makeText(this,text,Toast.LENGTH_SHORT).show()
 private fun openInCheck(id:String){startActivity(Intent(this,MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP).putExtra("review_sms",id));close()}
 private fun close(){finishAndRemoveTask()}
 companion object{
  private const val SOURCE="source"
  internal fun intent(context:Context,sourceId:String)=Intent(context,PickCategoryActivity::class.java).setIdentifier(sourceId).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK).putExtra(SOURCE,sourceId)
 }
}
