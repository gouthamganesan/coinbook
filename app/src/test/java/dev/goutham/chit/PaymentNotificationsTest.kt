package dev.goutham.chit

import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.*

/** Everything here uses made-up payees, references and amounts. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk=[34],application=ChitApp::class)
class PaymentNotificationsTest {
 private val app get()=RuntimeEnvironment.getApplication() as ChitApp
 private val store get()=app.store
 private val manager get()=app.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
 private val noon=LocalDateTime.of(2026,12,25,12,0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
 @Before fun setup(){SmsNotifications.latest.clear();store.setting("migrated","yes");shadowOf(app).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)}
 @After fun close(){store.close();app.deleteDatabase("chit.db")}

 private fun upi(name:String,ref:String,amount:String="480.00",day:String="25/12/26")="Sent Rs.$amount\nFrom HDFC Bank A/C *0000\nTo $name\nOn $day\nRef $ref\nNot You?\nCall 18000000000"
 private fun arrive(key:String,body:String,canAsk:Boolean=true):String{
  val s=Sms("sms:$key",body,"AD-HDFCBK-S",noon);assertTrue(store.enqueue(s));app.engine.readArrived(s,canAsk);SmsNotifications.arrived(app,store,s.id);return s.id
 }
 private fun row(id:String)=store.entries().single{it.sourceId==id}
 private fun shown(id:String):Notification?=manager.activeNotifications.firstOrNull{it.tag==id}?.notification
 private fun Notification.title()=extras.getString(Notification.EXTRA_TITLE)
 private fun Notification.text()=extras.getString(Notification.EXTRA_TEXT)
 private fun Notification.buttons()=actions.orEmpty().map{it.title.toString()}
 private fun Notification.send(label:String):Intent=shadowOf(actions.single{it.title==label}.actionIntent).savedIntent
 private fun undo(i:Intent)=PaymentActions.undo(app,store,i.getStringExtra("source")!!,i.getStringExtra("title")!!,i.getStringExtra("category")!!,i.getStringExtra("note")!!,i.getIntExtra("counted",0))
 private fun summary()=manager.activeNotifications.firstOrNull{it.tag==null}?.notification
 private fun known(name:String="KAVERI STORES",category:String="groc")=store.save(Entry(amount=100,title=name,category=category,date="2026-12-01"))

 @Test fun aKnownPayeeIsFiledInSilence(){
  known();val id=arrive("a",upi("KAVERI STORES","400000000001"))
  assertEquals("posted" to "groc",row(id).let{it.status to it.category});assertTrue("Filed like last time" in row(id).note)
  assertEquals(0,manager.activeNotifications.size)
 }
 @Test fun theBackgroundFilesExactlyWhatTheOpenAppWould(){
  known();val s=Sms("sms:x",upi("KAVERI STORES","400000000001"),"AD-HDFCBK-S",noon)
  val open=kotlinx.coroutines.runBlocking{app.engine.analyzeSms(s)}!!
  val id=arrive("x",s.body);assertEquals(open,row(id).copy(id=0))
 }
 @Test fun cardBillsAndRepeatsStaySilent(){
  val bill=arrive("bill","HDFC Bank Cardmember, Payment of Rs 20000 was credited to your card ending 0000 on 25/DEC/2026.");assertEquals("excluded",row(bill).status)
  known();arrive("a",upi("KAVERI STORES","400000000001"));arrive("b",upi("KAVERI STORES","400000000001"))
  assertEquals(1,store.entries().count{it.transactionRef=="400000000001"});assertEquals("done",store.messageState("sms:b"));assertEquals(0,manager.activeNotifications.size)
 }
 @Test fun aNewPayeeIsAskedAbout(){
  val id=arrive("a",upi("KAVERI STORES","400000000001"));val n=shown(id)!!
  assertEquals("review",row(id).status);assertEquals("₹480 to KAVERI STORES",n.title());assertEquals("What was this for?",n.text())
  assertEquals(3,n.buttons().size);assertEquals("Groceries",n.buttons()[0]);assertEquals("More",n.buttons()[2])
  assertTrue(n.actions.all{it.isAuthenticationRequired&&it.actionIntent.isImmutable})
  assertEquals(Notification.VISIBILITY_PRIVATE,n.visibility);assertEquals("New payment",n.publicVersion.title());assertTrue(n.flags and Notification.FLAG_LOCAL_ONLY!=0)
  for(words in listOf(n.publicVersion.title(),n.publicVersion.text()))assertFalse("480" in words!!||"KAVERI" in words)
 }
 @Test fun moneyComingInIsWordedAsSuch(){
  val id=arrive("in","Credit Alert!\nRs.500.00 credited to HDFC Bank A/c XX0000 on 25-12-26 from VPA someone@okbank (UPI 400000000003)")
  assertEquals("₹500 from someone@okbank",shown(id)!!.title());assertEquals("What was this money for?",shown(id)!!.text())
 }
 @Test fun whatNeedsMoreThanACategoryOnlyOpensTheApp(){
  known("Old shop")
  val far=arrive("date",upi("OLD SHOP","400000000005",day="25/11/26"));assertEquals("review",row(far).status);assertTrue(shown(far)!!.buttons().isEmpty())
  val own=arrive("own","IMPS INR 500.00\nsent from HDFC Bank A/c XX0000 on 25-12-26\nTo A/c xxxxxxxxxx1111\nRef-400000000004\nNot you?");assertEquals("₹500, Transfer to account ending 1111",shown(own)!!.title());assertTrue(shown(own)!!.buttons().isEmpty())
  store.save(Entry(amount=64000,title="Corner Books",date="2026-12-25",sourceId="sms:earlier",sender="AD-HDFCBK-S"));val twin=arrive("twin",upi("CORNER BOOKS","400000000006","640.00"))
  assertEquals("review",row(twin).status);assertTrue(shown(twin)!!.buttons().isEmpty());assertTrue("already" in shown(twin)!!.text()!!)
 }
 @Test fun unreadableOrPausedMessagesGetThePlainAlert(){
  val id=arrive("odd","Txn alert: INR 640.00 debited towards CORNER BOOKS");assertEquals("pending",store.messageState(id))
  assertEquals("New payment" to "Open Coinbook to check it.",shown(id)!!.let{it.title() to it.text()});assertTrue(shown(id)!!.buttons().isEmpty())
  store.setting("paused","yes");val held=arrive("held",upi("KAVERI STORES","400000000001"));assertEquals("pending",store.messageState(held));assertEquals("New payment",shown(held)!!.title())
 }
 @Test fun withoutAlertsAnUnknownPayeeIsLeftForTheApp(){
  known("Old shop");assertEquals("pending",store.messageState(arrive("a",upi("KAVERI STORES","400000000001"),canAsk=false)));assertEquals("done",store.messageState(arrive("b",upi("OLD SHOP","400000000002"),canAsk=false)))
 }
 @Test fun countingAndUndoRestoreTheExactRowAndTheChoices(){
  val id=arrive("a",upi("KAVERI STORES","400000000001"));val before=row(id);val choices=shown(id)!!.buttons()
  val tap=shown(id)!!.send("Groceries");assertEquals("groc",tap.getStringExtra("category"))
  assertEquals(PaymentActions.Result.COUNTED,PaymentActions.count(app,store,id,"groc"))
  assertEquals("posted" to "groc",row(id).let{it.status to it.category});assertTrue(CONFIRMED in row(id).note)
  val n=shown(id)!!;assertEquals("Counted as Groceries",n.title());assertEquals(listOf("Undo"),n.buttons());assertEquals(SmsNotifications.UNDO_MILLIS,n.timeoutAfter)
  // The app being open refreshes everything; the Undo notice must survive that.
  SmsNotifications.refresh(app,store);val back=shown(id)!!.send("Undo")
  assertTrue(undo(back));assertEquals(before,row(id));assertEquals("What was this for?",shown(id)!!.text());assertEquals(choices,shown(id)!!.buttons())
  assertTrue("a second tap",undo(back));assertEquals(before,row(id))
 }
 @Test fun aSystemListThatLagsBehindNeverCancelsTheReplacement(){
  val id=arrive("a",upi("KAVERI STORES","400000000001"));val question=shown(id)!!
  PaymentActions.count(app,store,id,"groc");val counted=shown(id)!!
  // The open app refreshes while Android still lists the old notification.
  manager.notify(id,4102,question);SmsNotifications.refresh(app,store);assertNotNull(shown(id))
  assertTrue(undo(counted.send("Undo")));manager.notify(id,4102,counted);SmsNotifications.refresh(app,store);assertNotNull(shown(id))
 }
 @Test fun theUndoIntentNeverCarriesTheMessage(){
  val id=arrive("a",upi("KAVERI STORES","400000000001"));PaymentActions.count(app,store,id,"groc")
  val extras=shown(id)!!.send("Undo").extras!!;for(k in extras.keySet())assertFalse(k,"HDFC" in extras.get(k).toString())
 }
 @Test fun aSecondTapOrAnOldButtonChangesNothing(){
  val id=arrive("a",upi("KAVERI STORES","400000000001"));PaymentActions.count(app,store,id,"groc")
  assertEquals(PaymentActions.Result.SETTLED,PaymentActions.count(app,store,id,"shop"));assertEquals("groc",row(id).category);assertEquals("Counted as Groceries",shown(id)!!.title())
  store.delete(row(id).id);assertEquals(PaymentActions.Result.SETTLED,PaymentActions.count(app,store,id,"shop"));assertTrue(store.entries().isEmpty());assertNull(shown(id))
 }
 @Test fun aCategoryThatIsGoneCountsNothing(){
  val id=arrive("a",upi("KAVERI STORES","400000000001"));assertEquals(PaymentActions.Result.SETTLED,PaymentActions.count(app,store,id,"custom:gone"))
  assertEquals("review",row(id).status);assertEquals("What was this for?",shown(id)!!.text())
 }
 @Test fun aRepeatThatTurnsUpLaterIsNotCountedTwice(){
  val id=arrive("a",upi("KAVERI STORES","400000000001"));store.save(Entry(amount=48000,title="Kaveri Stores",date="2026-12-25"),true)
  assertEquals(PaymentActions.Result.REPEAT,PaymentActions.count(app,store,id,"groc"));assertEquals("review",row(id).status);assertTrue(shown(id)!!.buttons().isEmpty())
 }
 @Test fun undoNeverOverwritesALaterEdit(){
  val id=arrive("a",upi("KAVERI STORES","400000000001"));PaymentActions.count(app,store,id,"groc");val old=shown(id)!!.send("Undo")
  store.save(row(id).copy(category="shop"));assertFalse(undo(old));assertEquals("posted" to "shop",row(id).let{it.status to it.category});assertEquals("Couldn’t undo that",shown(id)!!.title())
 }
 @Test fun eachPaymentHasItsOwnNotificationUnderASummary(){
  val a=arrive("a",upi("KAVERI STORES","400000000001"));assertNull(summary())
  val b=arrive("b",upi("CORNER BOOKS","400000000002","640.00"));assertEquals("2 payments to check",summary()!!.text());assertTrue(shadowOf(summary()!!.contentIntent).savedIntent.getStringExtra("review_sms") in listOf(a,b));assertNotEquals(shown(a)!!.send("More").identifier,shown(b)!!.send("More").identifier)
  // Settled in the app: only that one goes.
  store.save(row(a).copy(status="posted",category="groc"));SmsNotifications.refresh(app,store)
  assertNull(shown(a));assertNotNull(shown(b));assertEquals("1 payment to check",summary()!!.text())
  store.save(row(b).copy(status="excluded"));SmsNotifications.refresh(app,store);assertEquals(0,manager.activeNotifications.size)
 }
 @Test fun aPlainAlertBecomesAQuestionOnceTheMessageIsRead(){
  store.setting("paused","yes");val id=arrive("a",upi("KAVERI STORES","400000000001"));store.setting("paused","no")
  app.engine.fileKnown(store.pending().single());SmsNotifications.refresh(app,store);assertEquals("What was this for?",shown(id)!!.text())
 }
 @Test fun readingTheSameMessageTwiceRecordsItOnce(){
  val id=arrive("a",upi("KAVERI STORES","400000000001"));val s=Sms(id,upi("KAVERI STORES","400000000001"),"AD-HDFCBK-S",noon);val e=row(id)
  store.delete(e.id);store.finish(s,e.copy(id=0,status="posted"),"late");assertTrue("the slower reader is ignored",store.entries().isEmpty())
  store.fail(id,"late");assertEquals("done",store.messageState(id))
 }
}
