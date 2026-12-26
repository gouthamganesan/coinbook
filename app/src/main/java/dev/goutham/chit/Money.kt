package dev.goutham.chit

import java.time.LocalDate
import java.time.YearMonth

/** What the Today screen answers. `left` can be negative; `month` is what remains of the whole budget. */
internal data class DayMoney(val left:Long,val month:Long,val days:Int,val spentToday:Long)
/**
 * Today's allowance is what was left at the start of today, shared over the days still to come, minus
 * today's spending. So overspending today shows up now, and tomorrow's figure adjusts by itself.
 */
internal fun dayMoney(entries:List<Entry>,budget:Long,today:LocalDate=LocalDate.now()):DayMoney{
 val first=today.withDayOfMonth(1).toString();val now=today.toString()
 val spent=entries.filter{it.status=="posted"&&it.direction=="out"&&it.date>=first&&it.date<=now}
 val month=spent.sumOf{it.amount};val day=spent.filter{it.date==now}.sumOf{it.amount};val days=today.lengthOfMonth()-today.dayOfMonth+1
 return DayMoney(Math.floorDiv(budget-month+day,days.toLong())-day,budget-month,days,day)
}
/**
 * Today leads with what was spent, like every other day. Under it is what the budget allows: once the month
 * itself is overspent, a daily share would be made up, so it says how far over the month is.
 */
internal data class DayHeadline(val amount:String,val label:String,val more:String,val over:Boolean)
internal fun dayHeadline(m:DayMoney,month:String):DayHeadline{
 val togo=if(m.days==1)"last day" else "${m.days} days to go"
 val more=if(m.month<0)"${wholeInr(-m.month)} over in $month, $togo" else if(m.left<0)"${wholeInr(-m.left)} over today’s share, ${wholeInr(m.month)} left in $month" else "${wholeInr(m.left)} more today keeps you on budget, $togo"
 return DayHeadline(wholeInr(m.spentToday),"spent today",more,m.month<0||m.left<0)
}
internal data class MonthGroup(val key:String,val label:String,val amount:Long,val entries:List<Entry>)
internal data class MonthMoney(val month:YearMonth,val spent:Long,val received:Long,val perDay:Map<LocalDate,Long>,val categories:List<MonthGroup>,val payees:List<MonthGroup>,
 /** Same number of days in both months; null when the earlier month has no records to compare with. */
 val previousSpent:Long?,val comparedSpent:Long,val waiting:Int)
internal fun monthMoney(entries:List<Entry>,labels:Map<String,String>,month:YearMonth,today:LocalDate=LocalDate.now()):MonthMoney{
 val dated=entries.mapNotNull{e->runCatching{LocalDate.parse(e.date)}.getOrNull()?.let{e to it}}.filter{it.second<=today}
 val here=dated.filter{YearMonth.from(it.second)==month};val posted=here.filter{it.first.status=="posted"};val out=posted.filter{it.first.direction=="out"}
 val current=YearMonth.from(today)==month;val upTo=if(current)today.dayOfMonth-1 else 31;val before=month.minusMonths(1)
 val hasBefore=dated.any{it.first.status=="posted"&&YearMonth.from(it.second)==before}
 fun upTo(m:YearMonth)=dated.filter{(e,d)->e.status=="posted"&&e.direction=="out"&&YearMonth.from(d)==m&&d.dayOfMonth<=upTo}.sumOf{it.first.amount}
 fun groups(key:(Entry)->String,label:(Entry)->String)=out.map{it.first}.groupBy(key).map{(k,v)->MonthGroup(k,label(v.first()),v.sumOf{it.amount},sortEntriesByChronology(v))}.sortedWith(compareByDescending<MonthGroup>{it.amount}.thenBy{it.label})
 return MonthMoney(month,out.sumOf{it.first.amount},posted.filter{it.first.direction=="in"}.sumOf{it.first.amount},out.groupBy({it.second},{it.first.amount}).mapValues{it.value.sum()},
  groups({it.category},{labels[it.category]?:"Other"}),groups({it.title.trim().lowercase()},{it.title.trim().ifBlank{"Untitled"}}),
  if(hasBefore&&upTo>0)upTo(before)else null,upTo(month),here.count{it.first.status=="review"})
}

internal const val CANNOT_ANSWER="Couldn’t work that one out. Try naming a shop, a category or some dates."
/** A figure with its label, or only a sentence. [groups] are named totals, largest first. */
internal data class LedgerAnswer(val value:String,val label:String,val entries:List<Entry>,val groups:List<Pair<String,Long>> = emptyList())
