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
 * The one line Today leads with. Once the month itself is overspent, "over for today" would be a made-up
 * share of old spending, so it says how far over the month is and what today added.
 */
internal data class DayHeadline(val amount:String,val label:String,val more:String,val over:Boolean)
internal fun dayHeadline(m:DayMoney,month:String):DayHeadline{
 val togo=if(m.days==1)"last day" else "${m.days} days to go"
 return if(m.month<0)DayHeadline(wholeInr(-m.month),"over in $month","${wholeInr(m.spentToday)} spent today, $togo",true)
 else DayHeadline(wholeInr(kotlin.math.abs(m.left)),if(m.left<0)"over for today" else "left for today","${wholeInr(m.month)} left in $month, $togo",m.left<0)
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

internal const val CANNOT_ANSWER="Can’t answer that one yet. Try “how much on coffee this month?” or “biggest payment last month?”"
/** Questions outside what the app adds up. Better no answer than this month's total under another name. */
internal fun unanswerable(text:String)=Regex("(?i)\\b(?:last|past|previous)\\s+(?:week|year|quarter|\\d+)|\\b(?:this|per|a|each|every)\\s+(?:year|quarter)\\b|\\baverage\\b|\\bcompar|\\b(?:in|during|since|for)\\s+(?:jan|feb|mar|apr|may|june?|july?|aug|sep|oct|nov|dec)[a-z]*\\b|\\b(?:over|above|below|under|more than|less than)\\s+(?:₹|rs\\.?)?\\s*\\d").containsMatchIn(text)
internal data class LedgerAnswer(val value:String,val label:String,val entries:List<Entry>)
/** The model only picks the filter. Every number here is added up from counted entries. */
internal fun ledgerAnswer(text:String,query:org.json.JSONObject,entries:List<Entry>,labels:Map<String,String>,budget:Long,today:LocalDate=LocalDate.now()):LedgerAnswer{
 val period=if(Regex("(?i)\\blast month\\b").containsMatchIn(text))"last_month" else query.optString("period","month")
 val metric=query.optString("metric","sum")
 if(metric=="left"){val m=dayMoney(entries,budget,today);return LedgerAnswer(wholeInr(kotlin.math.abs(m.month)),if(m.month>=0)"left this month" else "over this month",emptyList())}
 val from=if(period=="last_month")today.minusMonths(1).withDayOfMonth(1)else periodStart(period,today)
 val until=when(period){"yesterday"->today;"last_month"->today.withDayOfMonth(1);else->today.plusDays(1)}
 val wanted=query.optJSONArray("categories")?.let{a->(0 until a.length()).map{resolveCategory(a.optString(it),labels)}.filter{it!="other"||a.length()==1}}.orEmpty().distinct()
 val merchant=query.optString("merchant").take(100).takeUnless{it.equals("null",true)}.orEmpty();val income=query.optString("direction")=="in"
 val coffeeOnly=wanted==listOf("eat")&&merchant.isBlank()&&(asksAboutCoffee(text)||query.optJSONArray("categories")?.optString(0).equals("coffee",true))
 val hits=sortEntriesByChronology(entries.filter{it.status=="posted"&&(it.direction=="in")==income&&it.date>=from.toString()&&it.date<until.toString()&&(wanted.isEmpty()||it.category in wanted)&&(merchant.isBlank()||it.title.contains(merchant,true))&&(!coffeeOnly||isCoffee(it))})
 val on=when{merchant.isNotBlank()->" at $merchant";coffeeOnly->" on coffee";wanted.isNotEmpty()->" on "+wanted.joinToString(" and "){(labels[it]?:"Other").lowercase()};else->""}
 val span=when(period){"today"->"today";"yesterday"->"yesterday";"week"->"this week";"last_month"->"last month";"all"->"in all your records";else->"this month"}
 val count="${hits.size} ${if(hits.size==1)"payment" else "payments"}"
 return when{
  metric=="count"->LedgerAnswer("${hits.size}",(if(hits.size==1)"payment" else "payments")+"$on $span",hits.take(5))
  metric=="biggest"&&hits.isNotEmpty()->hits.sortedByDescending{it.amount}.let{LedgerAnswer(inr(it.first().amount),"biggest payment$on $span",it.take(3))}
  else->LedgerAnswer(wholeInr(hits.sumOf{it.amount}),"${if(income)"received" else "spent"}$on $span, $count",hits.take(5))
 }
}
