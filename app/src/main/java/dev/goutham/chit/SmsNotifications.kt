package dev.goutham.chit

import android.Manifest
import android.app.*
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Icon
import android.os.Build
import android.os.Bundle
import android.os.SystemClock

// This gate is deliberately local. Nano runs only when the activity is resumed.
internal fun incomingFinanceCandidate(body:String):Boolean =
 isFinancialSms(body) && moneyEvidence(body).any{!balanceEvidence(body,it)}

/** A bank message Check still asks about. [entry] is null until something has read it. */
internal class Waiting(val entry:Entry?)
/** Null once the payment was counted, left out, deleted, or found not to be one. */
internal fun LedgerStore.waiting(sourceId:String):Waiting?{
 val e=entries().firstOrNull{it.sourceId==sourceId}
 return when{e!=null->e.takeIf{it.status=="review"}?.let{Waiting(it.withPayee())};messageState(sourceId) in listOf("pending","error")->Waiting(null);else->null}
}

/** What a notification asks. [picks] are category IDs and names; [canCount] is false when a category alone would not settle the payment. */
internal data class PaymentAsk(val title:String,val text:String,val picks:List<Pair<String,String>> = emptyList(),val canCount:Boolean=false)
private val selfDescribing=Regex("(?i)\\btransfer\\b|\\bannual pass\\b")
/** "₹480 to KAVERI STORES" */
internal fun paymentLine(e:Entry):String{
 val name=e.title.trim()
 return when{
  name.lowercase() in placeholderTitles->if(e.direction=="in")"${inr(e.amount)} received" else "${inr(e.amount)} payment"
  selfDescribing.containsMatchIn(name)->"${inr(e.amount)}, $name"
  else->"${inr(e.amount)} ${if(e.direction=="in")"from" else "to"} $name"
 }
}
internal fun LedgerStore.ask(w:Waiting):PaymentAsk{
 val e=w.entry?:return PaymentAsk("New payment","Open Coinbook to check it.")
 val rows=entries();val title=paymentLine(e)
 if(findEntryDuplicate(e.copy(status="posted"),rows)!=null)return PaymentAsk(title,"This may already be counted. Open Coinbook to compare.")
 // Own transfers, unclear dates and guesses need more than a category, so they are only settled in Check.
 val s=Sms(e.sourceId.orEmpty(),e.source,e.sender,e.occurredAt?:0)
 if(e.splitId!=null||e.occurredAt==null||e.note.contains("confirm",true)||movesOwnMoney(e.source)||knownFacts(s,rows)?.needsOwner(s)==true)return PaymentAsk(title,"Open Coinbook to check it.")
 val labels=categoryMap()
 val likely=suggestCategories(e,rows.filter{it.status=="posted"},labels).filter{it!="other"}.take(2)
 return PaymentAsk(title,if(e.direction=="in")"What was this money for?" else "What was this for?",likely.map{it to labels.getValue(it)},true)
}

/** One notification for each waiting payment, under a summary. Every change goes through here, one at a time. */
internal object SmsNotifications {
 private const val CHANNEL="finance_messages"
 // Also the ID of the single alert older versions posted, so an update clears it.
 private const val SUMMARY_ID=4101
 private const val PAYMENT_ID=4102
 private const val GROUP="payments"
 private const val ASKED="asked"
 private const val COUNTED_AS="counted"
 internal const val UNDO_MILLIS=30_000L
 private const val SETTLE_MILLIS=2_000L
 private val lock=Any()
 /**
  * What this process last posted, and when. The system takes a moment to list a new or replaced notification,
  * and acting on the old one in that moment would cancel its replacement.
  */
 internal val latest=HashMap<String,Pair<Notification,Long>>()
 private fun manager(context:Context)=context.getSystemService(NotificationManager::class.java)
 fun allowed(context:Context):Boolean=(Build.VERSION.SDK_INT<33||context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)==PackageManager.PERMISSION_GRANTED)&&
  manager(context).run{areNotificationsEnabled()&&getNotificationChannel(CHANNEL)?.importance!=NotificationManager.IMPORTANCE_NONE}
 /** Lets a tap change the ledger and its notification as one step. */
 fun <T> together(block:()->T):T=synchronized(lock,block)

 /** Asks about one message if it still needs the owner. Anything the rules settled stays silent. */
 fun arrived(context:Context,store:LedgerStore,sourceId:String)=together{
  val w=store.waiting(sourceId)
  if(w!=null&&allowed(context)){post(context,sourceId,question(context,sourceId,store.ask(w),w.entry?.occurredAt))}
  refresh(context,store)
 }
 /** Says what was counted, with Undo for a short while. [before] is the row Undo brings back. */
 fun counted(context:Context,store:LedgerStore,before:Entry,after:Entry)=together{
  if(!allowed(context))return@together
  val id=after.sourceId.orEmpty()
  done(context,id,"Counted as ${store.categoryMap()[after.category]?:"Other"}",paymentLine(after),after){
   addAction(button(context,"Undo",PaymentActionReceiver.undo(context,before,after)))}
  refresh(context,store)
 }
 fun cannotUndo(context:Context,store:LedgerStore,sourceId:String)=together{
  val now=store.entries().firstOrNull{it.sourceId==sourceId}
  if(now==null||!allowed(context))return@together refresh(context,store)
  done(context,sourceId,"Couldn’t undo that","This payment has changed in Coinbook since.",now)
  refresh(context,store)
 }
 /**
  * Brings what is showing in line with the ledger: settled payments go, waiting ones stay as they are.
  * It never brings back a notification the owner swiped away.
  */
 fun refresh(context:Context,store:LedgerStore):Unit=together{
  val m=manager(context);var waiting=0;var showing=0;var newest:Pair<Long,String>?=null
  fun count(id:String,w:Waiting){waiting++;val at=w.entry?.occurredAt?:0;if(newest.let{it==null||at>it.first})newest=at to id}
  val listed=m.activeNotifications.filter{it.id==PAYMENT_ID}.associate{it.tag.orEmpty() to it.notification}
  val now=SystemClock.elapsedRealtime();latest.entries.removeAll{it.key !in listed&&now-it.value.second>SETTLE_MILLIS}
  val shown=listed+latest.mapValues{it.value.first}
  fun drop(id:String){latest.remove(id);m.cancel(id,PAYMENT_ID)}
  for((id,n) in shown){
   if(n.extras.containsKey(COUNTED_AS)){
    // The Undo notice outlives the payment it settled, but not a later change to it.
    if(store.entries().firstOrNull{it.sourceId==id}?.hashCode()==n.extras.getInt(COUNTED_AS))showing++ else drop(id)
    continue
   }
   val w=store.waiting(id)
   if(w==null){drop(id);continue}
   count(id,w);showing++
   // Buttons keep their places under a finger; only a changed question or a renamed category replaces them.
   val ask=store.ask(w);val labels=store.categoryMap()
   val old=n.extras.getBundle(ASKED);val picks=old?.getStringArrayList("ids").orEmpty().zip(old?.getStringArrayList("names").orEmpty())
   if(old?.getString("title")!=ask.title||old.getString("text")!=ask.text||picks.any{(k,v)->labels[k]!=v})post(context,id,question(context,id,ask,w.entry?.occurredAt))
  }
  // Cancelling a summary takes its children with it, so it only goes when none are left.
  if(showing==0)m.cancel(SUMMARY_ID)
  else if(showing>1||m.activeNotifications.any{it.id==SUMMARY_ID})m.notify(SUMMARY_ID,builder(context,"Coinbook",when(waiting){0->"All sorted";1->"1 payment to check";else->"$waiting payments to check"},"Coinbook","Payments to check")
   .setGroupSummary(true).setContentIntent(open(context,newest?.second)) // Tapping the closed group lands in Check too.
  .apply{if(waiting==0)setTimeoutAfter(UNDO_MILLIS)}.build())
 }

 /** Swiped away or timed out. */
 fun gone(context:Context,store:LedgerStore,sourceId:String)=together{latest.remove(sourceId);refresh(context,store)}
 private fun post(context:Context,sourceId:String,n:Notification){latest[sourceId]=n to SystemClock.elapsedRealtime();manager(context).notify(sourceId,PAYMENT_ID,n)}
 private fun builder(context:Context,title:String,text:String,publicTitle:String,publicText:String):Notification.Builder{
  manager(context).createNotificationChannel(NotificationChannel(CHANNEL,"New payments",NotificationManager.IMPORTANCE_DEFAULT).apply{
   description="Asks what a payment was for when a bank message arrives"
   lockscreenVisibility=Notification.VISIBILITY_PRIVATE
  })
  fun base(t:String,x:String)=Notification.Builder(context,CHANNEL).setSmallIcon(R.drawable.ic_notification).setContentTitle(t).setContentText(x)
  // A locked phone that hides sensitive content shows only the generic words. Local-only keeps amounts off a watch.
  return base(title,text).setVisibility(Notification.VISIBILITY_PRIVATE).setPublicVersion(base(publicTitle,publicText).build())
   .setLocalOnly(true).setOnlyAlertOnce(true).setGroup(GROUP).setGroupAlertBehavior(Notification.GROUP_ALERT_CHILDREN)
 }
 private fun question(context:Context,sourceId:String,ask:PaymentAsk,at:Long?):Notification=builder(context,ask.title,ask.text,"New payment","Open Coinbook to check it.").apply{
  // It stays until the payment is settled, so looking at it in Check and leaving doesn't lose it.
  setContentIntent(open(context,sourceId)).setDeleteIntent(PaymentActionReceiver.gone(context,sourceId))
  if(at!=null)setWhen(at).setShowWhen(true)
  ask.picks.forEach{(id,name)->addAction(button(context,name,PaymentActionReceiver.count(context,sourceId,id)))}
  if(ask.canCount)addAction(button(context,"More",PendingIntent.getActivity(context,0,PickCategoryActivity.intent(context,sourceId),PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)))
  addExtras(Bundle().apply{putBundle(ASKED,Bundle().apply{putString("title",ask.title);putString("text",ask.text);putStringArrayList("ids",ArrayList(ask.picks.map{it.first}));putStringArrayList("names",ArrayList(ask.picks.map{it.second}))})})
 }.build()
 private fun done(context:Context,sourceId:String,title:String,text:String,now:Entry,more:Notification.Builder.()->Unit={})=post(context,sourceId,builder(context,title,text,"Payment sorted","Unlock to see it.")
  .setContentIntent(open(context,sourceId)).setDeleteIntent(PaymentActionReceiver.gone(context,sourceId)).setAutoCancel(true).setTimeoutAfter(UNDO_MILLIS)
  .addExtras(Bundle().apply{putInt(COUNTED_AS,now.hashCode())}).apply(more).build())
 private fun button(context:Context,label:String,intent:PendingIntent)=
  Notification.Action.Builder(Icon.createWithResource(context,R.drawable.ic_notification),label,intent).setAuthenticationRequired(true).build()
 private fun open(context:Context,sourceId:String?):PendingIntent=PendingIntent.getActivity(context,0,Intent(context,MainActivity::class.java).apply{
  flags=Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
  // The identifier keeps each payment's intent apart; extras alone would not.
  if(sourceId!=null){identifier=sourceId;putExtra("review_sms",sourceId)}
 },PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
}
