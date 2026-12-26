package dev.goutham.chit

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.YearMonth

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[34],manifest=Config.NONE)
class MoneyTest {
 private val today=LocalDate.of(2026,12,26)
 private fun e(rupees:Long,day:String,cat:String="eat",dir:String="out",status:String="posted",title:String="Shop")=Entry(amount=rupees*100,title=title,category=cat,direction=dir,date=day,status=status)
 @Test fun todayIsTheMorningAllowanceMinusTodaysSpending(){
  // 30,000 - 18,000 before today = 12,000 over 6 days = 2,000 a day, 500 already spent.
  val m=dayMoney(listOf(e(18000,"2026-12-10"),e(500,"2026-12-26")),3_000_000,today)
  assertEquals(150_000,m.left);assertEquals(1_150_000,m.month);assertEquals(6,m.days);assertEquals(50_000,m.spentToday)
 }
 @Test fun onlyCountedSpendingThisMonthMatters(){
  val noise=listOf(e(900,"2026-12-25",status="review"),e(900,"2026-12-25",status="excluded"),e(900,"2026-12-25",dir="in"),e(900,"2026-11-30"),e(900,"2026-12-27"))
  assertEquals(dayMoney(emptyList(),3_000_000,today),dayMoney(noise,3_000_000,today))
 }
 @Test fun overspendingGoesNegativeAndTheLastDayGetsEverything(){
  assertTrue(dayMoney(listOf(e(40000,"2026-12-10")),3_000_000,today).left<0)
  val last=dayMoney(listOf(e(10000,"2026-12-10"),e(300,"2026-12-31")),3_000_000,LocalDate.of(2026,12,31));assertEquals(1,last.days);assertEquals(1_970_000,last.left);assertEquals(last.month,last.left)
 }
 @Test fun anOverspentMonthLeadsWithTheMonth(){
  val h=dayHeadline(dayMoney(listOf(e(136_000,"2026-12-10"),e(182,"2026-12-26")),4_500_000,today),"December")
  assertEquals(DayHeadline("₹91,182","over in December","₹182 spent today, 6 days to go",true),h)
  assertEquals("left for today",dayHeadline(dayMoney(emptyList(),3_000_000,today),"December").label)
 }
 @Test fun monthComparesTheSameNumberOfDays(){
  val rows=listOf(e(100,"2026-11-05"),e(700,"2026-11-26"),e(300,"2026-12-05"),e(50,"2026-12-26"),e(80,"2026-12-06",status="review"),e(10,"2026-12-05",cat="ride",title="shop "))
  val m=monthMoney(rows,categories,YearMonth.of(2026,12),today)
  assertEquals(36_000,m.spent);assertEquals(10_000L,m.previousSpent);assertEquals(31_000,m.comparedSpent);assertEquals(1,m.waiting)
  assertEquals(listOf("eat","ride"),m.categories.map{it.key});assertEquals(1,m.payees.size);assertEquals(31_000L,m.perDay[LocalDate.of(2026,12,5)])
  assertNull(monthMoney(rows,categories,YearMonth.of(2026,11),today).previousSpent)
 }
 @Test fun unsupportedQuestionsAreRefusedNotGuessed(){
  for(q in listOf("how much last week?","spent this year?","how much in november?","average on food?","payments over 500?"))assertTrue(q,unanswerable(q))
  for(q in listOf("how much on coffee this month?","biggest payment last month?","how much is left?","what did I spend yesterday?"))assertFalse(q,unanswerable(q))
 }
 @Test fun answersAddUpOnlyWhatMatches(){
  val rows=listOf(e(250,"2026-12-26",cat="eat",title="Blue Tokai"),e(300,"2026-12-02",cat="eat",title="Filter coffee"),e(900,"2026-11-20",cat="eat",title="Third Wave"),e(280,"2026-12-03",cat="eat",title="Mess"),e(400,"2026-12-26",cat="eat",status="review"),e(5000,"2026-12-01",dir="in",cat="salary"))
  fun ask(t:String,q:String)=ledgerAnswer(t,JSONObject(q),rows,categories,3_000_000,today)
  assertEquals("₹550",ask("how much on coffee this month?","""{"metric":"sum","period":"month","categories":["coffee"],"direction":"out"}""").value)
  assertEquals("spent on coffee this month, 2 payments",ask("","""{"metric":"sum","period":"month","categories":["coffee"]}""").label)
  assertEquals("food still means all of it","₹830",ask("how much on food?","""{"metric":"sum","period":"month","categories":["eat"]}""").value)
  // The words win over a model that has no "last month" option.
  assertEquals("₹900",ask("coffee last month?","""{"metric":"sum","period":"month","categories":["coffee"]}""").value)
  assertEquals("₹250",ask("at blue tokai?","""{"metric":"sum","period":"month","merchant":"blue tokai"}""").value)
  assertEquals("₹300",ask("biggest?","""{"metric":"biggest","period":"month"}""").value)
  assertEquals("₹5,000",ask("income?","""{"metric":"sum","period":"month","direction":"in"}""").value)
 }
}
