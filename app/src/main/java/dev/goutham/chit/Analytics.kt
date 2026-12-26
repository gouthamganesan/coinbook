package dev.goutham.chit

import java.time.LocalDate
import java.time.DayOfWeek
import java.time.temporal.TemporalAdjusters
import java.time.temporal.ChronoUnit
import java.util.Locale

enum class InsightPeriod(val label:String) { DAY("Day"), WEEK("Week"), MONTH("Month"), YEAR("Year") }
data class InsightRange(val start:LocalDate,val end:LocalDate) {
 fun contains(date:LocalDate)=!date.isBefore(start)&&!date.isAfter(end)
 val days:Long get()=if(end<start)0 else ChronoUnit.DAYS.between(start,end)+1
}
data class InsightSlice(val key:String,val label:String,val amount:Long,val count:Int)
data class InsightBucket(val start:LocalDate,val label:String,val amount:Long)
data class InsightComparison(val current:InsightRange,val previous:InsightRange,val currentExpense:Long,val previousExpense:Long) {
 val percentChange:Double? get()=if(previousExpense==0L)null else (currentExpense-previousExpense).toDouble()/previousExpense*100
}
data class SpendingInsights(val range:InsightRange,val expenses:Long,val income:Long,val entries:List<Entry>,val categories:List<InsightSlice>,val merchants:List<InsightSlice>,val trend:List<InsightBucket>,val comparison:InsightComparison?,val pendingCount:Int) {
 val expenseCount get()=entries.count{it.direction=="out"}
 val largestExpense get()=entries.filter{it.direction=="out"}.maxByOrNull{it.amount}
}
fun insightRange(period:InsightPeriod,anchor:LocalDate):InsightRange {
 val start=when(period){InsightPeriod.DAY->anchor;InsightPeriod.WEEK->anchor.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));InsightPeriod.MONTH->anchor.withDayOfMonth(1);InsightPeriod.YEAR->anchor.withDayOfYear(1)}
 val end=when(period){InsightPeriod.DAY->start;InsightPeriod.WEEK->start.plusDays(6);InsightPeriod.MONTH->start.plusMonths(1).minusDays(1);InsightPeriod.YEAR->start.plusYears(1).minusDays(1)}
 return InsightRange(start,end)
}
fun shiftInsightAnchor(period:InsightPeriod,anchor:LocalDate,steps:Long):LocalDate=when(period){InsightPeriod.DAY->anchor.plusDays(steps);InsightPeriod.WEEK->anchor.plusWeeks(steps);InsightPeriod.MONTH->anchor.plusMonths(steps);InsightPeriod.YEAR->anchor.plusYears(steps)}
/** Uses ledger dates, not SMS receipt time. Comparison windows always contain equal calendar days. */
fun spendingInsights(entries:List<Entry>,labels:Map<String,String>,period:InsightPeriod,anchor:LocalDate,today:LocalDate=LocalDate.now()):SpendingInsights {
 val full=insightRange(period,anchor);val range=InsightRange(full.start,minOf(full.end,today))
 val dated=entries.mapNotNull{e->runCatching{LocalDate.parse(e.date)}.getOrNull()?.let{e to it}}
 val selected=dated.filter{(e,d)->e.status=="posted"&&range.contains(d)}.map{it.first}
 val out=selected.filter{it.direction=="out"}
 fun expense(r:InsightRange)=dated.filter{(e,d)->e.status=="posted"&&e.direction=="out"&&r.contains(d)}.sumOf{it.first.amount}
 val previous=insightRange(period,shiftInsightAnchor(period,full.start,-1))
 val completedRange=InsightRange(range.start,minOf(range.end,today.minusDays(1)))
 val matchedDays=minOf(completedRange.days,previous.days)
 val comparison=if(matchedDays>0){val currentMatched=InsightRange(range.start,range.start.plusDays(matchedDays-1));val previousMatched=InsightRange(previous.start,previous.start.plusDays(matchedDays-1));InsightComparison(currentMatched,previousMatched,expense(currentMatched),expense(previousMatched))}else null
 val category=out.groupBy{it.category}.map{(key,rows)->InsightSlice(key,labels[key]?:categories[key]?:"Other",rows.sumOf{it.amount},rows.size)}.sortedWith(compareByDescending<InsightSlice>{it.amount}.thenBy{it.label})
 val merchants=out.groupBy{it.title.trim().lowercase(Locale.ROOT)}.map{(key,rows)->InsightSlice(key,rows.first().title.trim().ifBlank{"Untitled expense"},rows.sumOf{it.amount},rows.size)}.sortedWith(compareByDescending<InsightSlice>{it.amount}.thenBy{it.label})
 val trend=if(range.days==0L)emptyList() else if(period==InsightPeriod.YEAR)(1..12).mapNotNull{month->val d=full.start.withMonth(month);if(d>range.end)null else InsightBucket(d,d.month.name.take(3).lowercase().replaceFirstChar{it.uppercase()},out.filter{LocalDate.parse(it.date).monthValue==month}.sumOf{it.amount})}else (0 until range.days).map{offset->val d=range.start.plusDays(offset);InsightBucket(d,if(period==InsightPeriod.WEEK)d.dayOfWeek.name.take(3).lowercase().replaceFirstChar{it.uppercase()} else d.dayOfMonth.toString(),out.filter{it.date==d.toString()}.sumOf{it.amount})}
 return SpendingInsights(range,out.sumOf{it.amount},selected.filter{it.direction=="in"}.sumOf{it.amount},selected,category,merchants,trend,comparison,dated.count{(e,d)->e.status=="review"&&range.contains(d)})
}
