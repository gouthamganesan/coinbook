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
  assertEquals(DayHeadline("₹182","spent today","₹91,182 over in December, 6 days to go",true),h)
  assertEquals(DayHeadline("₹0","spent today","₹5,000 more today keeps you on budget, 6 days to go",false),dayHeadline(dayMoney(emptyList(),3_000_000,today),"December"))
 }
 @Test fun monthComparesTheSameNumberOfDays(){
  val rows=listOf(e(100,"2026-11-05"),e(700,"2026-11-26"),e(300,"2026-12-05"),e(50,"2026-12-26"),e(80,"2026-12-06",status="review"),e(10,"2026-12-05",cat="ride",title="shop "))
  val m=monthMoney(rows,categories,YearMonth.of(2026,12),today)
  assertEquals(36_000,m.spent);assertEquals(10_000L,m.previousSpent);assertEquals(31_000,m.comparedSpent);assertEquals(1,m.waiting)
  assertEquals(listOf("eat","ride"),m.categories.map{it.key});assertEquals(1,m.payees.size);assertEquals(31_000L,m.perDay[LocalDate.of(2026,12,5)])
  assertNull(monthMoney(rows,categories,YearMonth.of(2026,11),today).previousSpent)
 }
}
