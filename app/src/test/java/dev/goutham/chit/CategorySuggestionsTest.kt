package dev.goutham.chit

import org.junit.Assert.*
import org.junit.Test

class CategorySuggestionsTest {
 private val day="2026-11-10"
 private fun past(title:String,category:String,date:String="2026-10-20",amount:Long=30000,direction:String="out",status:String="posted",source:String="",time:String?=null,id:Long=0)=Entry(id=id,amount=amount,title=title,category=category,date=date,direction=direction,status=status,source=source,transactionTime=time)
 private fun review(title:String,body:String="",category:String="other",amount:Long=30000,direction:String="out",time:String?=null,id:Long=99)=Entry(id=id,amount=amount,title=title,category=category,date=day,direction=direction,status="review",source=body,transactionTime=time)
 private fun chips(e:Entry,history:List<Entry> = emptyList(),labels:Map<String,String> = categories,limit:Int=4)=suggestCategories(e,history,labels,limit).also{
  assertTrue(it.isNotEmpty()&&it.size<=maxOf(1,limit));assertEquals(it.distinct(),it);assertTrue(labels.keys.containsAll(it))
 }
 @Test fun pastChoiceForThePayeeBeatsModelAndMerchantWords(){
  val history=listOf(past("Sri Krishna Traders Chennai","health"),past("Swiggy","people"))
  assertEquals("health",chips(review("SRI KRISHNA TRADERS",category="groc"),history).first())
  assertEquals("people",chips(review("SWIGGY",category="eat"),history).first())
  assertEquals("coffee",chips(review("BLUETOKAI"),listOf(past("Blue Tokai","coffee"))).first())
 }
 @Test fun countAndRecencyBothMatter(){
  assertEquals("groc",chips(review("Corner"),listOf(past("Corner","groc"),past("Corner","groc"),past("Corner","shop"))).first())
  assertEquals("shop",chips(review("Corner"),listOf(past("Corner","groc","2025-01-01"),past("Corner","groc","2025-01-02"),past("Corner","shop","2026-11-08"))).first())
 }
 @Test fun onlyPostedOtherEntriesTeach(){
  val history=listOf(past("Zyx Corner","health",status="excluded"),past("Zyx Corner","health",status="review"),past("Zyx Corner","health",id=99),past("Zyx Corner","other"))
  assertNotEquals("health",chips(review("Zyx Corner",amount=2000000),history).first())
 }
 @Test fun similarNamesMustReallyBeTheSamePayee(){
  val sweets=listOf(past("Sri Krishna Sweets","eat"),past("Murugan Idli Shop","eat"))
  assertNotEquals("eat",chips(review("SRI KRISHNA TRADERS"),sweets).first());assertEquals("people",chips(review("Murugan"),sweets).first())
  assertEquals("rent",chips(review("MURUGAN"),listOf(past("Murugan K","rent"))).first())
 }
 @Test fun upiAddressIdentifiesAPayeeButTheOwnersDoesNot(){
  val shop="Sent Rs.300 from goutham@okaxis to q81@ybl"
  assertEquals("health",chips(review("Q81","Rs.120 paid from goutham@okaxis to VPA q81@ybl"),listOf(past("Corner pharmacy desk","health",source=shop))).first())
  assertNotEquals("health",chips(review("Zyx","Rs.120 paid from goutham@okaxis to VPA other@ybl"),listOf(past("Corner","health",source=shop))).first())
 }
 @Test fun payeeNamedOnlyInTheMessageStillCounts()=assertEquals("shop",chips(review("Uncertain transaction","Rs.842 debited to SRI KRISHNA TRADERS on UPI"),listOf(past("Sri Krishna Traders","shop"))).first())
 @Test fun modelCategoryBeatsMerchantWords(){assertEquals(listOf("groc","shop"),chips(review("Amazon",category="groc")).take(2))}
 @Test fun indianMerchants(){
  val expected=mapOf("SWIGGY" to "eat","Zomato Limited" to "eat","SWIGGYINSTAMART" to "groc","BigBasket" to "groc","ZEPTO" to "groc","Blinkit" to "groc","UBER INDIA" to "ride","Ola Cabs" to "ride","NAMMA YATRI" to "ride","Rapido" to "ride","IRCTC" to "ride","Chennai Metro" to "ride","HP PETROL PUMP" to "fuel","IOCL" to "fuel","BPCL Adyar" to "fuel","Apollo Pharmacy" to "health","MEDPLUS" to "health","AIRTEL" to "bill","Jio" to "bill","TNEB" to "bill","NETFLIX" to "fun","PVR Cinemas" to "fun","AMAZON PAY INDIA" to "shop","Flipkart" to "shop","Myntra" to "shop","Metro Shoes" to "shop","JioMart" to "groc","Apollo Tyres" to null,"Olabisi" to null)
  for((title,id) in expected)if(id!=null)assertEquals(title,id,chips(review(title)).first()) else assertTrue(title,spendCategories(title).isEmpty())
 }
 @Test fun bankBoilerplateIsNotEvidence(){
  val body="Rs.300 spent on HDFC Bank Credit Card XX12 at ZYXCO. Avl limit Rs 90,000. Fuel surcharge waiver applies. Not you? Call your bank or visit https://amazon.in/food"
  assertTrue(messageWithoutBoilerplate(body),spendCategories(messageWithoutBoilerplate(body)).isEmpty())
  assertEquals(chips(review("Zyxco")),chips(review("Zyxco",body)))
  assertEquals("eat",chips(review("Uncertain transaction","Rs.300 spent on your credit card at SWIGGY. Call your bank")).first())
 }
 @Test fun userCategoriesAreOfferedWhenTheirWordsOccur(){
  val labels=categories+mapOf("custom:1" to "Board games","custom:2" to "Pet care")
  assertTrue("custom:1" in chips(review("Funskool board game"),labels=labels));assertEquals("custom:2",chips(review("Zyx pet care"),labels=labels).first())
  assertFalse("custom:2" in chips(review("SWIGGY"),labels=labels))
 }
 @Test fun moneyInOffersOnlyIncomeUnlessThisPayeeSaysOtherwise(){
  val history=listOf(past("Zepto","groc"),past("Amazon","shop"),past("Acme Technologies","salary",amount=8500000,direction="in"))
  for(title in listOf("Zepto","Unknown","SWIGGY","NEFT"))assertTrue(title,chips(review(title,direction="in",category="groc"),history).all{it in setOf("salary","refund","income","people")})
  assertEquals("refund",chips(review("Amazon",direction="in"),history).first());assertEquals("salary",chips(review("ACME TECHNOLOGIES",direction="in",amount=8500000),history).first())
  assertEquals("people",chips(review("Ravi Kumar",direction="in")).first());assertEquals("salary",chips(review("Zyx","Salary credited",direction="in")).first())
  assertEquals("groc",chips(review("Zepto",direction="in"),listOf(past("Zepto","groc",direction="in"))).first())
  assertTrue(chips(review("SWIGGY"),history).none{it in setOf("salary","refund","income")})
 }
 @Test fun personalNamesLeanToPeopleWithoutBecomingABusiness(){
  for(name in listOf("MURUGAN K","Ravi Kumar","Mr Anand","S Lakshmi"))assertEquals(name,"people",chips(review(name)).first())
  assertEquals("people",chips(review("Murugan K",category="eat")).first())
  for(name in listOf("Murugan Stores","Sri Krishna Traders","Kumar Pharmacy","Uncertain transaction"))assertNotEquals(name,"people",chips(review(name)).first())
 }
 @Test fun habitsForAmountAndHourShapeUnknownPayees(){
  val history=(1..9).flatMap{listOf(past("Tokai","coffee","2026-11-0$it",20000,time="08:30"),past("Mess","eat","2026-11-0$it",22000,time="13:00"),past("Landlord Zed","rent","2026-11-0$it",1500000,time="10:00"))}
  assertEquals("coffee",chips(review("Zyxco Enterprises",amount=20000,time="08:40"),history).first());assertEquals("eat",chips(review("Zyxco Enterprises",amount=21000,time="13:10"),history).first())
  assertEquals("rent",chips(review("Zyxco Enterprises",amount=1450000,time="10:20"),history).first())
 }
 @Test fun differentMessagesGetDifferentChips(){
  val sets=listOf(review("SWIGGY"),review("Murugan K",amount=120000),review("SRI KRISHNA TRADERS",amount=84200),review("Zyxco",amount=4000,time="17:30"),review("Zyxco",amount=1800000)).map{chips(it)}
  assertEquals(sets.toString(),sets.size,sets.distinct().size)
 }
 @Test fun limitsLabelsAndFallback(){
  assertEquals(1,chips(review("SWIGGY"),limit=1).size);assertEquals(1,chips(review("SWIGGY"),limit=0).size)
  assertEquals(listOf("other"),chips(review("SWIGGY"),labels=mapOf("other" to "Other")));assertFalse("other" in chips(review("Uncertain transaction"),limit=20))
  assertTrue(suggestCategories(review("SWIGGY"),emptyList(),emptyMap()).isEmpty())
  assertNotNull(chips(review("SWIGGY").copy(date="bad"),listOf(past("SWIGGY","eat",date="bad"))))
 }
 @Test fun deterministicAndFastOnALargeLedger(){
  val ids=categories.keys.filter{it !in setOf("salary","refund","income")}
  val history=(0 until 5000).map{past("Shop ${it%700} Road",ids[it%ids.size],"2026-%02d-%02d".format(1+it%10,1+it%28),1000L+it*37,source="Rs.${it} paid to shop${it%700}@ybl",time="%02d:15".format(it%24))}
  val waiting=(0 until 50).map{review("Shop $it Road","paid to shop$it@ybl",id=9000L+it)}
  val index=CategoryHistory(history);waiting.forEach{suggestCategories(it,index,categories)}
  val start=System.nanoTime();val again=CategoryHistory(history);val chips=waiting.map{suggestCategories(it,again,categories)};val millis=(System.nanoTime()-start)/1_000_000
  println("CategoryHistory 5000 rows + 50 reviews: ${millis}ms");assertTrue("${millis}ms",millis<1500)
  assertEquals(chips,waiting.map{suggestCategories(it,index,categories)});assertEquals(chips.first(),suggestCategories(waiting.first(),history,categories))
 }
}
