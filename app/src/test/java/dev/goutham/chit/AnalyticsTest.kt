package dev.goutham.chit

import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class AnalyticsTest {
 private val today=LocalDate.of(2026,11,10)
 private fun e(day:String,amount:Long=10000,status:String="posted",direction:String="out",category:String="coffee",title:String="Cafe")=Entry(amount=amount,title=title,date=day,status=status,direction=direction,category=category)
 @Test fun onlyConfirmedAndValidDatesAffectTotals(){
  val entries=listOf(e("2026-11-02"),e("2026-11-03",status="review"),e("2026-11-04",status="excluded"),e("2026-11-05",amount=50000,direction="in"),e("2026-11-11"),e("not-a-date"))
  val result=spendingInsights(entries,categories,InsightPeriod.MONTH,today,today)
  assertEquals(10000L,result.expenses);assertEquals(50000L,result.income);assertEquals(2,result.entries.size);assertEquals(1,result.pendingCount)
 }
 @Test fun currentMonthComparesOnlyMatchingElapsedDays(){
  val entries=listOf(e("2026-11-09",20000),e("2026-11-10",90000),e("2026-10-09",10000),e("2026-10-10",90000))
  val c=spendingInsights(entries,categories,InsightPeriod.MONTH,today,today).comparison!!
  assertEquals(9,c.current.days.toInt());assertEquals(9,c.previous.days.toInt());assertEquals(LocalDate.of(2026,10,9),c.previous.end)
  assertEquals(20000L,c.currentExpense);assertEquals(100.0,c.percentChange!!,0.001)
 }
 @Test fun completedMonthsWithDifferentLengthsUseEqualDaysAndKeepMainTotal(){
  val date=LocalDate.of(2026,3,31)
  val result=spendingInsights(listOf(e("2026-03-01",10000),e("2026-03-31",40000),e("2026-02-28",20000)),categories,InsightPeriod.MONTH,date,LocalDate.of(2026,4,5))
  assertEquals(50000L,result.expenses);assertEquals(28,result.comparison!!.current.days.toInt());assertEquals(10000L,result.comparison.currentExpense);assertEquals(20000L,result.comparison.previousExpense)
 }
 @Test fun weekStartsMondayAndDoesNotIncludeLaterDates(){
  val r=spendingInsights(listOf(e("2026-11-08"),e("2026-11-09"),e("2026-11-10"),e("2026-11-11")),categories,InsightPeriod.WEEK,today,today)
  assertEquals(LocalDate.of(2026,11,9),r.range.start);assertEquals(20000L,r.expenses);assertEquals(2,r.trend.size)
 }
 @Test fun categoryLabelsAndPayeeGroupingUseConfirmedExpensesOnly(){
  val r=spendingInsights(listOf(e("2026-11-01",category="custom:1",title=" Cafe "),e("2026-11-02",category="custom:1",title="CAFE"),e("2026-11-03",direction="in",category="salary",title="Employer")),mapOf("custom:1" to "Board games"),InsightPeriod.MONTH,today,today)
  assertEquals("Board games",r.categories.single().label);assertEquals(20000L,r.categories.single().amount);assertEquals(2,r.merchants.single().count);assertEquals(2,r.expenseCount)
 }
 @Test fun historicalDayComparesItsWholeDayWithYesterday(){
  val r=spendingInsights(listOf(e("2026-11-09",30000),e("2026-11-08",20000),e("2026-11-10",99900)),categories,InsightPeriod.DAY,today.minusDays(1),today)
  assertEquals(30000L,r.expenses);assertEquals(1,r.comparison!!.current.days.toInt());assertEquals(50.0,r.comparison.percentChange!!,0.001)
 }
 @Test fun zeroBaselineHasNoInventedPercentage(){
  val r=spendingInsights(listOf(e("2026-11-10")),categories,InsightPeriod.DAY,today,today.plusDays(1))
  assertNull(r.comparison!!.percentChange)
 }
 @Test fun leapYearComparisonUsesEqualCalendarDayCount(){
  val date=LocalDate.of(2024,3,1)
  val r=spendingInsights(emptyList(),categories,InsightPeriod.YEAR,date,date)
  assertEquals(60,r.comparison!!.current.days.toInt());assertEquals(60,r.comparison.previous.days.toInt());assertEquals(LocalDate.of(2023,3,1),r.comparison.previous.end)
 }
 @Test fun todayHasNoComparisonAgainstACompletedYesterday(){
  val r=spendingInsights(listOf(e("2026-11-10"),e("2026-11-09")),categories,InsightPeriod.DAY,today,today)
  assertNull(r.comparison);assertEquals(10000L,r.expenses)
 }
 @Test fun futureSelectionIsEmptyAndHasNoComparison(){
  val r=spendingInsights(listOf(e("2026-12-01")),categories,InsightPeriod.MONTH,LocalDate.of(2026,12,1),today)
  assertTrue(r.entries.isEmpty());assertTrue(r.trend.isEmpty());assertNull(r.comparison)
 }
 @Test fun yearlyChartAggregatesExpensesByMonth(){
  val r=spendingInsights(listOf(e("2026-01-01",100),e("2026-01-31",200),e("2026-02-01",400),e("2026-02-02",1000,direction="in")),categories,InsightPeriod.YEAR,today,today)
  assertEquals(11,r.trend.size);assertEquals(300L,r.trend[0].amount);assertEquals(400L,r.trend[1].amount)
 }
}
