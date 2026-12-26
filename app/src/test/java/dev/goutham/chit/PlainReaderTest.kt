package dev.goutham.chit

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[34],manifest=Config.NONE)
class PlainReaderTest {
 private val today=LocalDate.of(2026,11,10)
 private val payees=listOf("Blue Tokai","Uber","Coffee","Lunch","Murugan K","Namma Yatri")
 private fun read(text:String,labels:Map<String,String> = categories,known:List<String> = payees)=plainReading(text,labels,known,today)
 private fun entries(text:String,labels:Map<String,String> = categories,known:List<String> = payees):List<Entry>{
  val json=read(text,labels,known);assertNotNull(text,json);assertEquals(text,"entries",json!!.getString("kind"))
  return groundedEntries(text,json,labels,today).also{assertEquals("$text: every row survives grounding",json.getJSONArray("entries").length(),it.size)}
 }
 private fun one(text:String,labels:Map<String,String> = categories)=entries(text,labels).also{assertEquals("$text -> $it",1,it.size)}.single()
 private fun check(text:String,vararg rows:String){assertEquals(text,rows.toList(),entries(text).map{"${it.amount/100.0} ${it.title} ${it.category} ${it.direction} ${it.date.drop(5)}"})}
 private fun ask(text:String,labels:Map<String,String> = categories,known:List<String> = payees):String{
  val o=read(text,labels,known);assertNotNull(text,o);assertEquals(text,"ask",o!!.getString("kind"))
  val cats=o.getJSONArray("categories");return "${o.getString("metric")} ${o.getString("period")} ${(0 until cats.length()).map(cats::getString)} '${o.getString("merchant")}' ${o.getString("direction")}"
 }
 @Test fun everydayEntries(){
  check("250 coffee at Blue Tokai","250.0 Blue Tokai coffee out 11-10")
  check("250 coffee at blue tokai","250.0 Blue Tokai coffee out 11-10")
  check("90 auto and 140 lunch yesterday","90.0 Auto ride out 11-09","140.0 Lunch eat out 11-09")
  check("salary 85k","85000.0 Salary salary in 11-10")
  check("paid 1,200 to murugan on 3 nov","1200.0 Murugan people out 11-03")
  check("₹842.50 groceries, 60 parking","842.5 Groceries groc out 11-10","60.0 Parking park out 11-10")
  check("12,500 rent","12500.0 Rent rent out 11-10")
  check("spent 500 on petrol","500.0 Petrol fuel out 11-10")
  check("swiggy 340","340.0 Swiggy eat out 11-10")
  check("paid 5000 for diwali gifts","5000.0 Diwali Gifts shop out 11-10")
  check("1.5 lakh rent","150000.0 Rent rent out 11-10")
  check("250rs coffee","250.0 Coffee coffee out 11-10")
  check("450 uber to airport","450.0 Uber ride out 11-10")
  check("credit card bill 5000","5000.0 Credit Card Bill bill out 11-10")
 }
 @Test fun shapeMatchesTheTypedPrompt(){
  val row=read("250 coffee at Blue Tokai yesterday 6:45pm via upi")!!.getJSONArray("entries").getJSONObject(0)
  assertEquals(setOf("amountIndex","title","category","direction","date","dateText","dateIndex","time","timeText","paymentMethod","transactionRef","details"),row.keys().asSequence().toSet())
  assertEquals("2026-11-09",row.getString("date"));assertEquals("yesterday",row.getString("dateText"));assertEquals(0,row.getInt("dateIndex"))
  assertEquals("18:45",row.getString("time"));assertEquals("6:45pm",row.getString("timeText"));assertEquals("UPI",row.getString("paymentMethod"))
  assertTrue(read("90 auto")!!.getJSONArray("entries").getJSONObject(0).isNull("date"))
  assertNotNull(JSONObject(read("90 auto")!!.toString()))
 }
 @Test fun severalPaymentsInOneLine(){
  check("90 auto 140 lunch","90.0 Auto ride out 11-10","140.0 Lunch eat out 11-10")
  check("auto 90 lunch 140","90.0 Auto ride out 11-10","140.0 Lunch eat out 11-10")
  check("paid 90 auto 140 lunch","90.0 Auto ride out 11-10","140.0 Lunch eat out 11-10")
  check("auto 90, lunch 140 and parking 40","90.0 Auto ride out 11-10","140.0 Lunch eat out 11-10","40.0 Parking park out 11-10")
  check("200 lunch + 50 tea","200.0 Lunch eat out 11-10","50.0 Tea coffee out 11-10")
  check("lunch and coffee 300","300.0 Lunch And Coffee coffee out 11-10")
  check("2000 at Marks and Spencer","2000.0 Marks And Spencer other out 11-10")
  check("60 parking\n250 coffee","60.0 Parking park out 11-10","250.0 Coffee coffee out 11-10")
 }
 @Test fun datesBelongToTheirSegmentOrAreShared(){
  check("90 auto yesterday, 140 lunch today","90.0 Auto ride out 11-09","140.0 Lunch eat out 11-10")
  check("yesterday 90 auto, 140 lunch","90.0 Auto ride out 11-09","140.0 Lunch eat out 11-09")
  check("250 coffee, yesterday","250.0 Coffee coffee out 11-09")
  check("3 nov rent 12000\n5 nov petrol 800","12000.0 Rent rent out 11-03","800.0 Petrol fuel out 11-05")
  check("rent 12000 on November 3, 2026 and 90 auto","12000.0 Rent rent out 11-03","90.0 Auto ride out 11-03")
  check("450 dinner on friday","450.0 Dinner eat out 11-06")
  // Two different dates leave the undated payment for the user to confirm.
  assertTrue(entries("90 auto yesterday, 140 lunch today, 50 tea").last().note.contains("ambiguous"))
 }
 @Test fun ungroundedDatesAskForConfirmation(){
  for(text in listOf("12000 rent on the 3rd","600 dinner last night")){val e=one(text);assertEquals(today.toString(),e.date);assertTrue(e.note,e.note.contains("confirm date"));assertFalse(e.title,Regex("\\d|Night").containsMatchIn(e.title))}
 }
 @Test fun numbersThatAreNotMoney(){
  check("250 coffee at 6","250.0 Coffee coffee out 11-10");check("coffee at 6.30pm 250","250.0 Coffee coffee out 11-10")
  check("2 coffees 250","250.0 2 Coffees coffee out 11-10");check("dinner for 4 1800","1800.0 Dinner eat out 11-10")
  check("120 at A2B","120.0 A2B eat out 11-10");check("2 kg tomatoes 80","80.0 2 Kg Tomatoes other out 11-10")
  check("insurance 2026 5000","5000.0 Insurance 2026 bill out 11-10");check("2 coffee and 1 tea 60","60.0 2 Coffee And 1 Tea coffee out 11-10")
  check("5 chai","5.0 Chai coffee out 11-10")
  val timed=one("lunch 140 at 1:15 pm");assertEquals(14000L,timed.amount);assertEquals("13:15",timed.transactionTime);assertEquals("Lunch",timed.title)
  assertEquals("18:45",one("3 nov 18:45 coffee 250").transactionTime)
  for(text in listOf("","   ","coffee","coffee at 6","meeting at 5pm","on 3 nov","paid USD 20","20 dollars","3 days ago","your otp is 482913"))assertNull(text,read(text))
 }
 @Test fun directionFollowsTheWords(){
  check("got 500 from ravi","500.0 Ravi people in 11-10");check("ravi paid me back 500","500.0 Ravi people in 11-10")
  check("refund 650 from amazon","650.0 Amazon refund in 11-10");check("received 20000 from client","20000.0 Client income in 11-10")
  check("got groceries 842","842.0 Groceries groc out 11-10");check("paid salary 9000 to cook","9000.0 Cook people out 11-10")
  check("sent ravi 500","500.0 Ravi people out 11-10")
 }
 @Test fun customCategoriesAndMissingOnes(){
  val labels=categories+("custom:1" to "Board games")
  assertEquals("custom:1",one("1500 board game at Funskool",labels).category);assertEquals("fun",one("1500 board game at Funskool").category)
  assertEquals("other",one("250 coffee",mapOf("other" to "Other")).category)
 }
 @Test fun pastedBankMessages(){
  val out=one("Rs.842.00 debited from A/c XX0000 to SRI KRISHNA TRADERS on UPI. Avl Bal Rs.41,208.10")
  assertEquals(84200L,out.amount);assertEquals("SRI KRISHNA TRADERS",out.title);assertEquals("out",out.direction);assertEquals("UPI",out.paymentMethod)
  val person=one("Sent Rs.1200.00 from A/c XX0000 to MURUGAN K via UPI. Not you? Call your bank.");assertEquals("people",person.category);assertEquals("Murugan K",person.title)
  assertEquals("METRO SHOP",one("Acct XX12 debited Rs640; METRO SHOP credited. Avl Bal Rs12500").title)
  assertEquals("in",one("Refund INR650 credited to your a/c XX12").direction)
  assertNull(read("Payment of Rs 500 from A/c XX12 failed, not debited"))
 }
 @Test fun questions(){
  assertEquals("sum month [coffee] '' out",ask("how much on coffee this month?"))
  assertEquals("biggest last_month [] '' out",ask("biggest payment last month?"))
  assertEquals("left month [] '' out",ask("how much is left?"))
  assertEquals("count week [] 'Uber' out",ask("how many payments to Uber this week?"))
  assertEquals("sum month [] 'Blue Tokai' out",ask("how much at blue tokai"))
  assertEquals("sum month [] 'Murugan K' out",ask("how much did I pay murugan?"))
  assertEquals("sum month [eat, coffee, groc] '' out",ask("how much did I spend on food this month?"))
  assertEquals("sum today [] '' out",ask("what did I spend today?"));assertEquals("sum yesterday [] '' out",ask("spent yesterday?"))
  assertEquals("sum month [salary] '' in",ask("how much salary did I get this month?"))
  assertEquals("sum all [rent] '' out",ask("how much rent have I paid all time?"))
  assertEquals("sum month [] '' in",ask("how much did I earn this month?"));assertEquals("left month [] '' out",ask("how much can I spend?"))
  assertEquals("sum week [] '' out",ask("total spent this week"));assertEquals("sum month [coffee] '' out",ask("coffee this month?"))
  assertEquals("sum month [custom:1] '' out",ask("how much on board games?",categories+("custom:1" to "Board games")).replace(", fun",""))
  assertEquals("sum month [] 'Uber' out",ask("how much on uber?",known=listOf("Uber India","Uber Trip")))
 }
 @Test fun questionsThisShapeCannotAnswerReturnNothing(){
  for(text in listOf("how are you?","how much last week?","how much in october?","when did I pay rent?","how much on my dog?","how many payments over 500?","this month vs last month?","average spend per day?"))assertNull(text,read(text))
  assertNull(read("how much on uber this month?",known=emptyList()))
 }
 @Test fun questionsAndPaymentsAreNotConfused(){
  for(text in listOf("250 coffee?","show tickets 500","what a burger 250","left luggage 200","biggest pizza 600","most of the groceries 900"))assertEquals(text,1,entries(text).size)
  assertEquals("ask",read("how much did I spend yesterday")!!.getString("kind"))
 }
 @Test fun neverThrowsOnOddInput(){for(text in listOf("₹","1,","....5",", , 5","and and 20 and","+ 5 +","Rs. Rs. 40","9".repeat(40),"at at 5","💸 250 ☕","\n\n60\n","(250"))read(text)?.let{if(it.getString("kind")=="entries")groundedEntries(text,it,categories,today)}}
}
