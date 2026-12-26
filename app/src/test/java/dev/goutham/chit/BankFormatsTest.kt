package dev.goutham.chit

import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.time.*

private val noon=LocalDateTime.of(2026,12,25,12,0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
private const val TAIL="\nNot You?\nCall 18000000000/SMS BLOCK UPI to 7000000000\n"
private fun upi(name:String,ref:String="400000000001",amount:String="250.00")="Sent Rs.$amount\nFrom HDFC Bank A/C *0000\nTo $name\nOn 25/12/26\nRef $ref$TAIL"

class BankFormatsTest {
 private fun read(body:String,sender:String="AD-HDFCBK-S")=readBankMessage(body,sender)
 @Test fun everyKnownWording(){
  val day=LocalDate.of(2026,12,25);val card="Not You? To Block+Reissue Call 18000000000/SMS BLOCK CC 0000 to 7000000000"
  assertEquals(BankFacts(25000,"out","MEENA R",day,method="UPI",ref="400000000001"),read(upi("MEENA R")))
  assertEquals(BankFacts(9900,"out","Sample Music",day,method="UPI",ref="400000000002"),read("UPI Mandate:\nSent Rs.99.00\nfrom HDFC Bank A/c 0000\nTo Sample Music\n25/12/26\nRef 400000000002$TAIL"))
  assertEquals(BankFacts(1239990,"out","SAMPLE RETAI",day,"21:05",method="Card"),read("Spent Rs.12399.9 On HDFC Bank Card 0000 At ..SAMPLE RETAI_ On 2026-12-25:21:05:44.$card"))
  assertEquals(BankFacts(1000050,"in","someone-1@okbank",day,method="UPI",ref="400000000003"),read("Credit Alert!\nRs.10000.50 credited to HDFC Bank A/c XX0000 on 25-12-26 from VPA someone-1@okbank (UPI 400000000003)"))
  assertEquals(BankFacts(45000,"in","Sample Travel",day,method="Card",category="refund"),read("Alert! Rs. 450 refunded by Sample Travel on 25/DEC/2026 & adjusted against HDFC Bank Credit Card 0000"))
  assertEquals(BankFacts(2000000,"out","Card bill payment",day,category="bill",hold=true,leaveOut=CARD_BILL),read("HDFC Bank Cardmember, Payment of Rs 20000 was credited to your card ending 0000 on 25/DEC/2026."))
  assertEquals(BankFacts(2000000,"out","Card bill payment",day,category="bill",hold=true,leaveOut=CARD_BILL),read("DEAR HDFCBANK CARDMEMBER, PAYMENT OF Rs. 20000.00 RECEIVED TOWARDS YOUR CREDIT CARD ENDING WITH 0000 ON 25-12-2026.YOUR AVAILABLE LIMIT IS RS. 90000.00"))
  assertEquals(BankFacts(12345678,"out","RTGS transfer",method="RTGS",hold=true),read("RTGS transaction initiated:\nOf Rs.1,23,456.78 from your HDFC Bank A/c XX0000 using Online Banking.\nNot you?Call 18000000000/SMS BLOCK OB to 7000000000"))
  assertEquals(BankFacts(50000,"out","Transfer to account ending 1111",day,method="IMPS",ref="400000000004",hold=true),read("IMPS INR 500.00\nsent from HDFC Bank A/c XX0000 on 25-12-26\nTo A/c xxxxxxxxxx1111\nRef-400000000004\nNot you?Call 18000000000/SMS BLOCK OB to 7000000000"))
  assertEquals(BankFacts(300000,"out","FASTag annual pass",category="ride",hold=true),read("Hi, annual pass issued on FASTag against TN00A0000. Validity: 25/12/2026 to 24/12/2027 or 200 tolls/year. Amt. paid: Rs.3000. - IDFC FIRST Bank","AX-IDFCFB-S"))
 }
 @Test fun anythingElseIsLeftAlone(){
  for(sender in listOf("+919000000000","HDFCBKX","AD-HDFCBN-S","FRIEND",""))assertNull(sender,read(upi("MEENA R"),sender))
  assertNull(read("Fwd: "+upi("MEENA R")));assertNull(read("Rs.250 will be debited on 25/12/26"));assertNull(read("123456 is OTP for Rs.250 at SAMPLE"))
  assertNull(read(upi("MEENA R",amount="0.00")));assertNull(read("Your UPI payment of Rs.250 failed"))
 }
 @Test fun aFarOffDateIsNotTrusted(){
  val old=read(upi("MEENA R").replace("25/12/26","25/12/25"))!!
  assertTrue(old.dateUnclear(noon));val e=old.entry(Sms("sms:x","","AD-HDFCBK-S",noon));assertEquals("2026-12-25",e.date);assertTrue(e.note.contains("confirm date"))
 }
}
class PayeeMemoryTest {
 private fun past(title:String,category:String,date:String="2026-12-20",status:String="posted",id:Long=1,direction:String="out",note:String="",split:String?=null)=Entry(id=id,amount=100,title=title,category=category,date=date,status=status,direction=direction,note=note,splitId=split)
 @Test fun entriesFiledTogetherTeachNothing(){
  val real=Entry(id=1,amount=100,title="MEENA R",category="people",date="2026-11-01");val bulk=Entry(id=2,amount=100,title="MEENA R",category="other",date="2026-12-01",note="Rs.1.00 from SMS · $FILED_TOGETHER")
  val next=Entry(amount=200,title="MEENA R",category="other",date="2026-12-20")
  assertNull(rememberedCategory(next,listOf(bulk),categories));assertEquals("people",rememberedCategory(next,listOf(real,bulk),categories))
 }
 @Test fun cardBillWordingIsNotAPurchase(){
  for(t in listOf("Payment of Rs 20000 was credited to your card ending 0000","Payment Rs12000 received towards credit card","We have received payment of INR 500 on your ICICI Bank Credit Card XX0000","Your credit card payment of Rs 900 was successful"))assertTrue(t,isCardBill(t))
  for(t in listOf("Spent Rs.500 On HDFC Bank Card 0000 At SHOP","Payment of Rs 500 at METRO SHOP credited using your card","Refund of Rs 90 credited to your card","Rs 500 credited to your A/c by payment from MEENA","Purchase payment received via debit card"))assertFalse(t,isCardBill(t))
  assertEquals("card_bill",smsResponseKind("card_bill"))
 }
 private fun recall(title:String,vararg h:Entry,direction:String="out",labels:Map<String,String> = categories)=rememberedCategory(Entry(amount=200,title=title,direction=direction),h.toList(),labels)
 @Test fun theLatestChoiceWins(){
  assertEquals("people",recall("MEENA R",past("Meena R","people")));assertEquals("other",recall("MEENA R",past("Meena R","other")))
  assertEquals("eat",recall("MEENA R",past("MEENA R","people","2026-12-01",id=9),past("MEENA R","eat","2026-12-02")))
 }
 @Test fun itAsksWhenThereIsNoClearChoice(){
  assertNull(recall("MEENA R"));assertNull(recall("MEENA R",past("MEENA K","people")));assertNull(recall("MEENA R",past("MEENA R","people",status="review")))
  assertNull("left out since",recall("MEENA R",past("MEENA R","people","2026-12-01"),past("MEENA R","people","2026-12-02",status="excluded",id=2)))
  assertEquals("a removed repeat is not a choice","people",recall("MEENA R",past("MEENA R","people","2026-12-01"),past("MEENA R","eat","2026-12-02",status="excluded",id=2,note="Duplicate of an existing entry (ID 1). ")))
  assertNull("split",recall("MEENA R",past("MEENA R","people",split="a")));assertNull("money in",recall("MEENA R",past("MEENA R","people"),direction="in"))
  for(t in listOf("Uncertain transaction","UPI","Payment",""))assertNull(t,recall(t,past(t,"people")))
  assertNull("category gone",recall("MEENA R",past("MEENA R","custom:gone")))
 }
 @Test fun onlyWellKnownShopNamesSettleACategory(){
  fun of(t:String)=settledCategory(Entry(amount=1,title=t),categories)
  assertEquals("eat",of("SWIGGY"));assertEquals("health",of("SAMPLE HOSPITAL"));for(t in listOf("MEENA R","SAMPLE TRADERS","MILK KUMAR"))assertNull(t,of(t))
 }
}
@RunWith(RobolectricTestRunner::class)
@Config(sdk=[34],manifest=Config.NONE)
class BankEngineTest {
 private val app get()=RuntimeEnvironment.getApplication()
 @Before fun setup(){app.deleteDatabase("chit.db")}
 @After fun clean(){app.deleteDatabase("chit.db")}
 private fun sms(id:String,body:String)=Sms("sms:$id",body,"AD-HDFCBK-S",noon)
 private fun read(store:LedgerStore,s:Sms)=kotlinx.coroutines.runBlocking{LocalEngine(store).analyzeSms(s)}
 @Test fun aFiledPayeeIsCountedWithoutTheModel(){LedgerStore(app).use{store->
  store.save(Entry(amount=100,title="Meena R",category="people",date="2026-12-01"))
  val e=read(store,sms("a",upi("MEENA R")))!!;assertEquals(listOf("posted","people","2026-12-25"),listOf(e.status,e.category,e.date))
  // The same amount to the same payee on one day is still a question when its reference is missing.
  store.finish(sms("a",upi("MEENA R")),e,"");val twin=read(store,sms("b",upi("MEENA R","400000000009")))!!;store.finish(sms("b",""),twin.copy(transactionRef="",source="x"),"")
  assertEquals("review",store.entries().single{it.sourceId=="sms:b"}.status)
 }}
 @Test fun cardBillsAreLeftOutAndTransfersHeld(){LedgerStore(app).use{store->
  store.save(Entry(amount=100,title="Card bill payment",category="bill",date="2026-12-01"))
  assertEquals("excluded",read(store,sms("c","HDFC Bank Cardmember, Payment of Rs 20000 was credited to your card ending 0000 on 25/DEC/2026."))!!.status)
 }}
 @Test fun uncertainRowsAreCorrectedButNeverCounted(){LedgerStore(app).use{store->
  val body="Credit Alert!\nRs.500.00 credited to HDFC Bank A/c XX0000 on 25-12-26 from VPA someone@okbank (UPI 400000000003)"
  store.save(Entry(amount=50000,title="Uncertain transaction",date="2026-12-25",status="review",sourceId="sms:u",source=body,sender="AD-HDFCBK-S",occurredAt=noon,note="Nano could not determine what this was. Confirm amount and direction."))
  store.save(Entry(amount=70000,title="Uncertain transaction",date="2026-12-25",status="review",sourceId="sms:v",source="Something else Rs.700",sender="AD-HDFCBK-S",occurredAt=noon,note="Nano could not determine what this was. Confirm amount and direction."))
  assertEquals(1,store.rereadUncertain());assertEquals(0,store.rereadUncertain())
  val e=store.entries().single{it.sourceId=="sms:u"};assertEquals(listOf("in","someone@okbank","review"),listOf(e.direction,e.title,e.status));assertEquals("out",store.entries().single{it.sourceId=="sms:v"}.direction)
 }}
}
