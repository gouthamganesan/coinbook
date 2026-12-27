package dev.goutham.chit

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[34],manifest=Config.NONE)
class AskTest {
 private val today=LocalDate.of(2026,12,26) // a Saturday
 private var n=1L
 private fun e(rs:Long,day:String,title:String="Shop",cat:String="eat",dir:String="out",status:String="posted")=Entry(id=n++,amount=rs*100,title=title,category=cat,direction=dir,date=day,status=status)
 private val rows=listOf(e(250,"2026-12-26","Blue Tokai"),e(300,"2026-12-02","Filter coffee"),e(900,"2026-11-20","Third Wave"),e(280,"2026-12-16","Mess"),e(120,"2026-12-17","Uber","ride"),e(15000,"2026-12-03","Landlord","rent"),e(14000,"2026-10-03","Landlord","rent"),e(400,"2026-12-26",status="review"),e(5000,"2026-12-01","Office","salary","in"))
 private fun ask(q:String):LedgerAnswer?{assertTrue("a question: $q",isQuestion(q,today));return readAsk(q,categories,rows.map{it.title}.distinct(),today)?.let{answerAsk(it,rows,categories,3_000_000,today)}}
 private fun check(q:String,value:String,label:String?=null){val a=ask(q);assertNotNull("not understood: $q",a);assertEquals(q,value,a!!.value);if(label!=null)assertEquals(q,label,a.label)}
 private fun span(q:String)=askParts(q,today).spans.map{"${it.from}..${it.to} ${it.label}"}
 @Test fun datesAreReadFromTheWords(){
  mapOf("last week" to "2026-12-14..2026-12-20 last week","in november" to "2026-11-01..2026-11-30 in November","in jan 2025" to "2025-01-01..2025-01-31 in January 2025","last 7 days" to "2026-12-20..2026-12-26 in the last 7 days",
   "since 1 dec" to "2026-12-01..2026-12-26 since 1 Dec","between 3 and 10 december" to "2026-12-03..2026-12-10 from 3 Dec to 10 Dec","from 28 nov to 3 dec" to "2026-11-28..2026-12-03 from 28 Nov to 3 Dec","on 20 December" to "2026-12-20..2026-12-20 on 20 Dec",
   "this year" to "2026-01-01..2026-12-26 this year","last weekend" to "2026-12-19..2026-12-20 last weekend","on friday" to "2026-12-25..2026-12-25 on Friday, 25 Dec","last month" to "2026-11-01..2026-11-30 last month","from october to december" to "2026-10-01..2026-12-31 from October to December",
  ).forEach{(q,want)->assertEquals(q,listOf(want),span(q))}
  assertEquals(2,span("this month vs last month").size);assertTrue(span("may I spend more?").isEmpty())
 }
 @Test fun questionsThatUsedToBeRefusedAreAnswered(){
  check("how much last week?","₹400","spent last week, 2 payments")
  check("how much in november?","₹900","spent in November, 1 payment")
  check("payments over 500?","₹15,000","spent this month, 1 payment over ₹500")
  check("how many payments over 200 this month?","4")
  check("how much on coffee this month?","₹550","spent on coffee this month, 2 payments")
  check("coffee last month?","₹900");check("how much on food this month?","₹830")
  check("biggest payment this month?","₹15,000");check("smallest payment this month?","₹120")
  check("when did I pay rent?","₹15,000","last payment for rent, Thu, 3 Dec")
  check("how much did I earn this month?","₹5,000");check("how much at blue tokai","₹250")
  check("how much is left?","₹14,050","left this month")
  check("spent this year?","₹30,850")
  check("average spend per day this month?","₹613","a day on average this month, ₹15,950 over 26 days")
 }
 @Test fun everydayWordingIsUnderstood(){
  check("top 5 payments this month","₹15,000");check("last payment to uber","₹120","last payment at Uber, Thu, 17 Dec");check("when did I last go to blue tokai?","₹250")
  check("average grocery bill","₹0","nothing counted on groceries this month");check("cab rides this month","₹120");check("list everything over 5k this month","₹15,000")
  check("how much can I spend per day?","₹2,342","a day keeps you on budget, ₹14,050 left for 6 days");check("am I over budget?","₹14,050","left this month")
  check("how many times did I order from uber?","1");assertEquals(listOf("Food & dining","Transport"),ask("food vs transport this month")!!.groups.map{it.first})
  assertEquals("₹15,050",ask("compare november and december")!!.value)
  val two=answerAsk(modelAsk("how much on uber and blue tokai?",JSONObject("""{"kind":"ask","metric":"sum","merchant":"Uber and Blue Tokai"}"""),categories,today),rows,categories,0,today);assertEquals("₹370",two.value)
 }
 @Test fun breakdownsAndComparisonsAddUp(){
  val by=ask("where did my money go this month?")!!;assertEquals(listOf("Rent" to 1_500_000L,"Food & dining" to 83_000L,"Transport" to 12_000L),by.groups);assertEquals("Rent had the most this month, out of ₹15,950 spent",by.label)
  assertEquals("Landlord",ask("which shop did I spend the most at this month?")!!.groups[0].first);assertEquals("December 2026",ask("which month did I spend the most?")!!.groups[0].first)
  val c=ask("compare this month with last month")!!;assertEquals("₹15,050",c.value);assertEquals("more this month than last month, by the same day",c.label)
  assertEquals("₹0",ask("how much on fuel this month?")!!.value)
 }
 private val more=listOf(e(480,"2026-12-24","KAVERI STORES","groc"),e(2500,"2026-12-05","LAKSHMI S","people").copy(details="maid salary",paymentMethod="UPI"),e(1800,"2026-12-10","SAMPLE PETS","shop").copy(details="dog food"),e(600,"2026-12-19","MEENA R","people"),e(300,"2026-12-22","MEENA R","people","in"),e(15000,"2026-12-03","Landlord","rent"),e(900,"2026-11-20","Third Wave"),e(5000,"2026-12-01","Office","salary","in"))
 private fun read(q:String)=readAsk(q,categories,more.map{it.title}.distinct(),today,more)
 private fun reads(q:String,value:String,label:String?=null){assertTrue("a question: $q",isQuestion(q,today));val a=read(q)?.let{answerAsk(it,more,categories,3_000_000,today)};assertNotNull("not understood: $q",a);assertEquals(q,value,a!!.value);if(label!=null)assertEquals(q,label,a.label)}
 @Test fun theOwnersOwnWordsAreLookedUp(){
  reads("how much did I spend on my dog?","₹1,800","spent on “dog” this month, 1 payment");reads("how much on dog food?","₹1,800");reads("how much did I give the maid?","₹2,500")
  reads("how much at kavery?","₹480");reads("where did I spend 480?","₹480","to KAVERI STORES, Thu, 24 Dec");reads("what was the 1800 for?","₹1,800")
 }
 @Test fun questionsThatUsedToShowTheMonthTotal(){
  reads("how much without rent?","₹5,380","spent without rent this month, 4 payments");reads("how much did I spend apart from rent and people?","₹2,280")
  reads("how much on upi?","₹2,500","spent by UPI this month, 1 payment");reads("how much did I spend on weekends?","₹3,100")
  reads("what percentage of my spending is rent?","74%");reads("how many days did I not spend anything?","21");reads("how much did I save this month?","₹15,080","more went out than came in this month")
  reads("how much can I spend today?","₹1,603");reads("what's left for today?","₹1,603");reads("how much did I spend in the first week of december?","₹17,500")
  reads("who sent me money?","₹5,000");reads("how much did Meena send me?","₹300","received from MEENA R this month, 1 payment")
  reads("did I spend more than last month?","₹19,480","more this month than last month, by the same day");reads("how much do I usually spend on groceries?","₹480")
 }
 @Test fun aReadingThatFoundNothingToLookForIsNotAnswered(){
  // What Nano returns when it doesn't recognise the thing asked about. This used to become the whole month's total.
  val blank=JSONObject("""{"kind":"ask","metric":"sum","categories":[],"merchant":"","direction":"out"}""")
  for(q in listOf("how much on swiggy?","how much does Meena owe me?","what are my recurring payments?","how much without swiggy?")){assertNull(q,read(q));assertFalse(q,modelAsk(q,blank,categories,today).understood())}
  assertTrue(modelAsk("how much for the cab?",JSONObject("""{"kind":"ask","categories":["ride"]}"""),categories,today).understood())
  val said=notUnderstood("how much on swiggy?",categories,more,today);assertEquals("",said.value);assertTrue(said.label,"“swiggy”" in said.label)
 }
 @Test fun unknownWordsGoToTheModel(){
  for(q in listOf("how much on my dog?","how much did I give the maid?"))assertNull(q,ask(q))
  // Its reading picks the shop; the dates still come from the words.
  val a=answerAsk(modelAsk("how much for the cab last week?",JSONObject("""{"kind":"ask","metric":"sum","categories":["ride"],"merchant":"","period":"all"}"""),categories,today),rows,categories,0,today)
  assertEquals("₹120",a.value);assertEquals("spent on transport last week, 1 payment",a.label)
 }
 @Test fun paymentsAreNotTakenForQuestions(){for(t in listOf("250 coffee","250 coffee?","90 auto and 140 lunch yesterday","paid 500 to Meena on 12 dec","spent 500 yesterday","show tickets 500","lunch yesterday 200","15k rent"))assertFalse(t,isQuestion(t,today))}
 @Test fun openAnswersMayOnlyRepeatGivenFigures(){
  assertTrue(isOpenQuestion("how am I doing this month?"));assertTrue(isQuestion("summarise my spending",today));assertFalse(isOpenQuestion("how much did I spend?"))
  val d=ledgerDigest("how am I doing?",rows,categories,3_000_000,today);assertTrue(d,"Rent ₹15,000 (1 payments, 94%)" in d);assertFalse(d,"400" in d)
  assertNotNull(groundedSentence("Rent took ₹15,000, which is 94% of this month.",d,""));assertNull(groundedSentence("You could save ₹2,345 a month.",d,""));assertNull(groundedSentence("About 15k went on rent.",d,""))
 }
 @Test fun aCategoryTotalIsNeverCalledAPayment(){
  val more=rows+e(9000,"2026-12-05","Shoes","shop")+e(8000,"2026-12-06","Jacket","shop");val d=ledgerDigest("",more,categories,3_000_000,today)
  assertTrue(d,"Shopping ₹17,000" in d)
  assertEquals("Shopping came to ₹17,000.",groundedSentence("Shopping came to ₹17,000. The largest single payment this month was ₹17,000 for Shopping.",d,""))
  assertNull(groundedSentence("The biggest purchase was ₹17,000 for Shopping.",d,""))
  assertNotNull(groundedSentence("The largest payment was ₹15,000 to Landlord.",d,""))
  assertEquals("Shopping was the largest category at ₹17,000.",groundedSentence("Shopping was the largest category at ₹17,000.",d,""))
  val mr=ledgerDigest("",listOf(e(700,"2026-12-05","Mr. Kumar")),categories,0,today);assertEquals("The largest payment was to Mr. Kumar for ₹700.",groundedSentence("The largest payment was to Mr. Kumar for ₹700.",mr,""))
 }
 @Test fun aPayeeStillInCheckIsNamed(){
  val more=rows+e(480,"2026-12-26","KAVERI STORES",status="review")
  val a=waitingAnswer("how much did I pay kaveri?",categories,more,today);assertNotNull(a);assertEquals("",a!!.value);assertEquals("₹480 to KAVERI STORES is waiting in Check, so it isn’t counted yet.",a.label);assertEquals(1,a.entries.size)
  assertNotNull(waitingAnswer("how much to kavery?",categories,more,today))
  for(q in listOf("how much on swiggy?","how much did I pay Landlord?","how much this month?"))assertNull(q,waitingAnswer(q,categories,more,today))
  assertNull("already counted before",waitingAnswer("how much did I pay kaveri?",categories,more+e(90,"2026-12-01","KAVERI STORES"),today))
 }
 @Test fun whatIsLeftUsesTheCategoryBudget(){
  fun left(q:String,limits:Map<String,Long>)=answerAsk(readAsk(q,categories,emptyList(),today)!!,rows,categories,3_000_000,today,limits)
  assertEquals("₹1,170",left("how much is left for food this month?",mapOf("eat" to 200_000L)).value);assertEquals("over on transport this month, ₹120 spent",left("how much is left for transport?",mapOf("ride" to 10_000L)).label)
  assertEquals("",left("how much is left for food?",emptyMap()).value)
  assertTrue("Food & dining ₹1,170 left of ₹2,000" in ledgerDigest("",rows,categories,3_000_000,today,mapOf("eat" to 200_000L)))
 }
 @Test fun categoryOrderIconsAndBudgetsAreKept(){
  val app=RuntimeEnvironment.getApplication();app.deleteDatabase("chit.db")
  LedgerStore(app).use{store->val usual=store.categoryMap().keys.toList();assertEquals(categories.keys.toList(),usual)
   store.setting(CATEGORY_ORDER,(moved(usual,"rent",0)+"gone").joinToString(","));assertEquals("rent",store.categoryMap().keys.first());assertEquals(usual.size,store.categoryMap().size)
   val id=store.addCategory("Board games");assertEquals("new ones go last",id,store.categoryMap().keys.last())
   store.setting(CATEGORY_ICON+id,"dice");store.setting(CATEGORY_ICON+"gone","pet");store.setting(CATEGORY_BUDGET+"eat","500000");store.setting(CATEGORY_BUDGET+"ride","")
   assertEquals(mapOf(id to "dice"),store.perCategory(CATEGORY_ICON));assertEquals(mapOf("eat" to "500000"),store.perCategory(CATEGORY_BUDGET))}
  app.deleteDatabase("chit.db")
  assertEquals(listOf("b","c","a"),moved(listOf("a","b","c"),"a",2));assertEquals(CategoryIcons.size,CategoryIcons.map{it.key}.distinct().size);for(k in categories.keys)assertTrue(k,CategoryIcons.any{it.key==k})
 }
 @Test fun unreadMessagesCanBeAddedDismissedAndPutBack(){
  val app=RuntimeEnvironment.getApplication();app.deleteDatabase("chit.db")
  LedgerStore(app).use{store->val s=Sms("sms:x","Txn alert INR 640.00 moved, CORNER BOOKS","VM-ICICIT-S",1_766_700_000_000);store.enqueue(s);repeat(3){store.fail(s.id,"no")}
   assertEquals(listOf(s),store.unread());val draft=unreadEntry(s);assertEquals(64000L,draft.amount);assertTrue(draft.id<0)
   val undo=store.save(draft.copy(id=0,status="posted",title="Corner Books",category="shop"));assertTrue(store.unread().isEmpty());assertTrue(CONFIRMED in store.entries().single().note)
   assertTrue(store.undo(undo));assertEquals(listOf(s),store.unread());assertTrue(store.entries().isEmpty())
   val gone=store.dismissMessage(s.id);assertTrue(store.unread().isEmpty());assertEquals(1,store.count("ignored"));assertTrue(store.undo(gone));assertEquals(listOf(s),store.unread())}
  app.deleteDatabase("chit.db")
 }
}
