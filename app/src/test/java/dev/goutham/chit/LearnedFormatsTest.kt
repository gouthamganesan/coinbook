package dev.goutham.chit

import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.time.*

class LearnedFormatsTest {
 private val day=LocalDate.of(2026,12,25);private val icici="VM-ICICIT-S"
 private fun taught(body:String,amount:Long,title:String,direction:String="out",sender:String=icici,note:String="x · $CONFIRMED",status:String="posted",id:Long=1)=Entry(id=id,amount=amount,title=title,direction=direction,sender=sender,source=body,note=note,status=status,sourceId="sms:$id",occurredAt=id)
 private fun read(body:String,vararg lessons:Entry,sender:String=icici)=readLearned(body,sender,day,lessons.toList())
 private val first="ICICI Bank Acct XX111 debited for Rs 640.00 on 24-Dec-26; METRO SHOP credited. UPI:000000000002. Avl Bal Rs 12500.00."
 private val next="ICICI Bank Acct XX111 debited for Rs 1,275.50 on 25-Dec-26; CORNER BOOKS credited. UPI:000000000009. Avl Bal Rs 11224.50."
 @Test fun oneConfirmationReadsTheNextShopAndAmount(){
  val f=read(next,taught(first,64000,"METRO SHOP"))!!
  assertEquals(listOf(127550L,"out","CORNER BOOKS",day,false),listOf(f.amount,f.direction,f.title,f.date,f.hold))
  assertEquals("sender route may differ",f,read(next,taught(first,64000,"Metro Shop"),sender="AX-ICICIT-T"))
 }
 @Test fun amountAfterThePayeeWorksToo(){
  val f=read("Paid to CORNER BOOKS an amount of INR 75.00 using your Axis card 1111 on 25-12-2026",taught("Paid to METRO SHOP an amount of INR 50.00 using your Axis card 1111 on 24-12-2026",5000,"METRO SHOP",sender="AXISBK"),sender="AXISBK")!!
  assertEquals(7500L to "CORNER BOOKS",f.amount to f.title)
 }
 @Test fun aRenamedPayeeOnlyMatchesTheSameShop(){
  val lesson=taught(first,64000,"Weekly groceries")
  assertNull(read(next,lesson));assertEquals("Weekly groceries",read(next.replace("CORNER BOOKS","METRO SHOP"),lesson)!!.title)
 }
 @Test fun onlyTheOwnersOwnConfirmationsTeach(){
  assertNull(read(next));assertNull(read(next,taught(first,64000,"METRO SHOP",note="Rs 640.00 from SMS")))
  for(s in listOf("review","excluded"))assertNull(s,read(next,taught(first,64000,"METRO SHOP",status=s)))
 }
 @Test fun onlyBanksTeachOrAreRead(){
  val lesson=taught(first,64000,"METRO SHOP")
  for(s in listOf("+919000000000","9000000000","VM-SHOPIN-S","AD-HDFCBK-S",""))assertNull(s,read(next,lesson,sender=s))
  assertNull(read(next,taught(first,64000,"METRO SHOP",sender="+919000000000"),sender="+919000000000"))
 }
 @Test fun differentWordsAreNotTheSameFormat(){
  val lesson=taught(first,64000,"METRO SHOP")
  assertNull(read(next.replace("debited","credited"),lesson));assertNull(read("$next Click here to claim",lesson));assertNull(read(next.replace("debited","will be debited"),lesson))
  assertNull(read("Your OTP is 1234. $next",lesson))
 }
 @Test fun unsafeLessonsAreRefused(){
  assertNull("too short",LearnedFormat.from(taught("Paid Rs 10 SHOP",1000,"SHOP")))
  assertNull("amount not in message",LearnedFormat.from(taught(first,65000,"METRO SHOP")))
  assertNull("balance is not the amount",LearnedFormat.from(taught(first,1250000,"METRO SHOP")))
  assertNull("disagreeing directions",read(next,taught(first,64000,"METRO SHOP"),taught(first,64000,"METRO SHOP","in",id=2)))
 }
 @Test fun severalDatesNeedALook(){
  val a="ICICI Bank plan paid Rs 640.00 to METRO SHOP on 24-Dec-26, valid until 24-Dec-27"
  assertTrue(read(a.replace("640","700"),taught(a,64000,"METRO SHOP"))!!.hold)
 }
}
@RunWith(RobolectricTestRunner::class)
@Config(sdk=[34],manifest=Config.NONE)
class LearnedEngineTest {
 private val app get()=RuntimeEnvironment.getApplication()
 @Before fun setup(){app.deleteDatabase("chit.db")}
 @After fun clean(){app.deleteDatabase("chit.db")}
 @Test fun countingInCheckTeachesAndUndoForgets(){LedgerStore(app).use{store->
  val stamp=LocalDateTime.of(2026,12,25,12,0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
  fun body(a:String,ref:String)="ICICI Bank Acct XX111 debited for Rs $a on 25-Dec-26; METRO SHOP credited. UPI:$ref."
  store.finish(Sms("sms:1",body("640.00","400000000001"),"VM-ICICIT-S",stamp),Entry(amount=64000,title="METRO SHOP",date="2026-12-25",status="review",sourceId="sms:1",source=body("640.00","400000000001"),sender="VM-ICICIT-S",occurredAt=stamp),"")
  val waiting=store.entries().single();val undo=store.save(waiting.copy(status="posted",category="shop"))
  assertTrue(CONFIRMED in store.entries().single().note)
  val e=kotlinx.coroutines.runBlocking{LocalEngine(store).analyzeSms(Sms("sms:2",body("99.00","400000000002"),"VM-ICICIT-S",stamp))}!!
  assertEquals(listOf(9900L,"posted","shop","METRO SHOP"),listOf(e.amount,e.status,e.category,e.title))
  assertTrue(store.undo(undo));assertEquals(waiting,store.entries().single());assertNull(readLearned(body("99.00","400000000002"),"VM-ICICIT-S",LocalDate.of(2026,12,25),store.entries()))
 }}
}
