package dev.goutham.chit

import java.time.DayOfWeek
import java.time.LocalDate
import java.util.Locale

internal data class DateEvidence(val index:Int,val text:String,val date:String,val offset:Int,val assumedYear:Boolean=false)
internal data class ResolvedEntryDate(val date:String,val evidenceText:String?,val needsReview:Boolean,val note:String)
private const val MONTH="(?:jan(?:uary)?|feb(?:ruary)?|mar(?:ch)?|apr(?:il)?|may|jun(?:e)?|jul(?:y)?|aug(?:ust)?|sep(?:t(?:ember)?)?|oct(?:ober)?|nov(?:ember)?|dec(?:ember)?)"
private val isoDatePattern=Regex("\\b20\\d{2}-\\d{1,2}-\\d{1,2}\\b")
private val numericDatePattern=Regex("\\b\\d{1,2}[-/]\\d{1,2}[-/]\\d{2,4}\\b")
private val dayMonthPattern=Regex("(?i)\\b(\\d{1,2})(?:st|nd|rd|th)?[ \\-/]*($MONTH)(?:[ ,\\-/]*(20\\d{2}|\\d{2})(?![\\d:,]))?\\b")
private val monthDayPattern=Regex("(?i)\\b($MONTH)\\s+(\\d{1,2})(?:st|nd|rd|th)?(?:,?\\s+(20\\d{2}))?\\b")
private val relativeDatePattern=Regex("(?i)\\b(?:day before yesterday|yesterday|today|\\d{1,3}\\s+days?\\s+ago|(?:last\\s+|on\\s+)?(?:monday|tuesday|wednesday|thursday|friday|saturday|sunday))\\b")
internal fun dateLikeRanges(text:String):List<IntRange> = listOf(isoDatePattern,numericDatePattern,dayMonthPattern,monthDayPattern,relativeDatePattern).flatMap{it.findAll(text).map{m->m.range}.toList()}
private fun monthNumber(text:String)=listOf("jan","feb","mar","apr","may","jun","jul","aug","sep","oct","nov","dec").indexOf(text.take(3).lowercase(Locale.ROOT))+1
private fun yearNumber(text:String,reference:LocalDate)=text.toIntOrNull()?.let{if(it<100)2000+it else it}?:reference.year
internal fun dateEvidence(text:String,referenceDate:LocalDate=LocalDate.now()):List<DateEvidence>{
 val found=mutableListOf<DateEvidence>();val occupied=mutableListOf<IntRange>()
 fun add(match:MatchResult,assumed:Boolean=false,date:()->LocalDate){
  if(occupied.any{match.range.first<=it.last&&match.range.last>=it.first})return
  occupied.add(match.range)
  val lineStart=text.lastIndexOf('\n',match.range.first).let{if(it<0)0 else it+1}
  val prefix=text.substring(lineStart,match.range.first)
  if(Regex("(?i)^\\s*(?:statement\\s+(?:date|period)|billing\\s+period|(?:generated|printed|downloaded|report\\s+date|issued)\\s*(?:on|date)?)[ :\\t=-]*").containsMatchIn(prefix))return
  runCatching(date).getOrNull()?.let{found.add(DateEvidence(0,match.value,it.toString(),match.range.first,assumed))}
 }
 isoDatePattern.findAll(text).forEach{m->add(m){val p=m.value.split('-').map(String::toInt);LocalDate.of(p[0],p[1],p[2])}}
 numericDatePattern.findAll(text).forEach{m->add(m){val p=m.value.split('-','/');LocalDate.of(yearNumber(p[2],referenceDate),p[1].toInt(),p[0].toInt())}}
 dayMonthPattern.findAll(text).forEach{m->add(m,m.groupValues[3].isBlank()){LocalDate.of(yearNumber(m.groupValues[3],referenceDate),monthNumber(m.groupValues[2]),m.groupValues[1].toInt())}}
 monthDayPattern.findAll(text).forEach{m->add(m,m.groupValues[3].isBlank()){LocalDate.of(yearNumber(m.groupValues[3],referenceDate),monthNumber(m.groupValues[1]),m.groupValues[2].toInt())}}
 relativeDatePattern.findAll(text).forEach{m->add(m){
  val value=m.value.lowercase(Locale.ROOT)
  when{value=="today"->referenceDate;value=="yesterday"->referenceDate.minusDays(1);value=="day before yesterday"->referenceDate.minusDays(2);value.endsWith("ago")->referenceDate.minusDays(value.substringBefore(' ').toLong());else->{val day=DayOfWeek.valueOf(value.substringAfterLast(' ').uppercase(Locale.ROOT)).value;val delta=(referenceDate.dayOfWeek.value-day+7)%7;referenceDate.minusDays(if(delta==0)7 else delta.toLong())}}
 }}
 return found.sortedBy{it.offset}.mapIndexed{i,e->e.copy(index=i)}
}
/** Model dates are accepted only when they agree with source-grounded date evidence. */
internal fun resolveEntryDate(text:String,modelDate:String="",dateText:String="",dateIndex:Int=-1,referenceDate:LocalDate=LocalDate.now()):ResolvedEntryDate{
 val suppliedDate=modelDate.trim().takeUnless{it.equals("null",true)}.orEmpty()
 val candidates=dateEvidence(text,referenceDate)
 val quoted=candidates.firstOrNull{dateText.isNotBlank()&&it.text.equals(dateText.trim(),true)}
 val indexed=candidates.firstOrNull{it.index==dateIndex}
 val supportedDate=suppliedDate.takeIf{runCatching{LocalDate.parse(it)}.isSuccess}
 val selected=quoted?.takeIf{supportedDate==null||it.date==supportedDate}
  ?:indexed?.takeIf{(dateText.isBlank()||it.text.equals(dateText.trim(),true))&&(supportedDate==null||it.date==supportedDate)}
  ?:candidates.filter{it.date==supportedDate}.singleOrNull()
  ?:candidates.singleOrNull()
 if(selected!=null)return ResolvedEntryDate(selected.date,selected.text,selected.assumedYear,if(selected.assumedYear)"Year assumed from reference date; confirm." else "Date from source text")
 val hasDate=dateLikeRanges(text).isNotEmpty()
 return ResolvedEntryDate(referenceDate.toString(),null,hasDate||suppliedDate.isNotBlank(),when{hasDate->"Date is ambiguous or invalid; confirm before saving.";suppliedDate.isNotBlank()->"Model date was not present in source; confirm date.";else->"No date in source; using reference date"})
}
private val timePattern=Regex("(?i)\\b(?:(?:[01]?\\d|2[0-3]):[0-5]\\d(?::[0-5]\\d)?\\s*(?:a\\.?m\\.?|p\\.?m\\.?)?|(?:0?[1-9]|1[0-2])\\s*(?:a\\.?m\\.?|p\\.?m\\.?))\\b")
private fun normalizeTime(raw:String):String?{
 val cleaned=raw.lowercase(Locale.ROOT).replace(".","").replace(" ","");val pm=cleaned.endsWith("pm");val am=cleaned.endsWith("am")
 val parts=cleaned.removeSuffix("am").removeSuffix("pm").split(':');var hour=parts[0].toIntOrNull()?:return null;val minute=parts.getOrNull(1)?.toIntOrNull()?:0
 if(am||pm){if(hour !in 1..12)return null;hour=hour%12+if(pm)12 else 0}
 if(hour !in 0..23||minute !in 0..59)return null
 return "%02d:%02d".format(Locale.ROOT,hour,minute)
}
internal fun validatedTransactionTime(text:String,time:String,timeText:String=""):String?{
 val normalized=normalizeTime(time)?:return null
 return timePattern.findAll(text).firstOrNull{normalizeTime(it.value)==normalized&&(timeText.isBlank()||it.value.trim().equals(timeText.trim(),true))}?.let{normalized}
}
internal fun validatedPaymentMethod(text:String,value:String):String{
 val methods=linkedMapOf("UPI" to "\\bupi\\b|\\bvpa\\b","Card" to "\\b(?:card|visa|mastercard|rupay)\\b","Cash" to "\\bcash\\b","NEFT" to "\\bneft\\b","IMPS" to "\\bimps\\b","RTGS" to "\\brtgs\\b","Bank transfer" to "\\bbank\\s+transfer\\b","Wallet" to "\\bwallet\\b")
 val key=methods.keys.firstOrNull{it.equals(value.trim(),true)}?:when(value.trim().lowercase(Locale.ROOT)){"credit card","debit card"->"Card";else->return ""}
 return key.takeIf{Regex(methods.getValue(key),RegexOption.IGNORE_CASE).containsMatchIn(text)}?:""
}
internal fun validatedTransactionReference(text:String,value:String):String{
 val wanted=value.trim().takeIf{it.length in 4..80}?:return ""
 val refs=Regex("(?i)\\b(?:UTR|UPI(?:\\s+Ref)?|Ref(?:erence)?(?:\\s+(?:No|number))?|(?:transaction|txn)\\s*(?:id|no|number))[\\s:#.=-]*([a-z0-9][a-z0-9-]{3,79})").findAll(text)
 return refs.map{it.groupValues[1]}.firstOrNull{it.equals(wanted,true)}.orEmpty()
}
internal fun validatedDetails(text:String,value:String):String{
 val wanted=value.trim().takeIf{it.isNotEmpty()&&it.length<=500}?:return ""
 val at=text.indexOf(wanted,ignoreCase=true)
 return if(at>=0)text.substring(at,at+wanted.length) else ""
}

private val foreignMoneyPattern=Regex("(?i)(?:\\b(?:USD|EUR|GBP|AUD|CAD|SGD|AED|JPY)\\s*|[$€£]\\s*)[0-9][0-9,]*(?:\\.[0-9]+)?|[0-9][0-9,]*(?:\\.[0-9]+)?\\s*(?:USD|EUR|GBP|AUD|CAD|SGD|AED|JPY)\\b")
/** Exclude recognizable dates, clocks, masked accounts and labelled IDs from bare-money candidates. */
internal fun nonMoneyRanges(text:String):List<IntRange> = dateLikeRanges(text)+foreignMoneyPattern.findAll(text).map{it.range}.toList()+timePattern.findAll(text).map{it.range}.toList()+
 Regex("(?i)\\b(?:page|sheet|customer\\s+id|client\\s+id)[ \\t:#.-]*([a-z0-9-]+)").findAll(text).mapNotNull{it.groups[1]?.range}.toList()+
 Regex("(?i)\\b(?:a/c|acct|account|card)(?:\\s+(?:no|number))?[ \\t:#.*x-]*([x*0-9-]{3,})").findAll(text).mapNotNull{it.groups[1]?.range}.toList()+
 Regex("(?i)\\b(?:UTR|Ref(?:erence)?(?:\\s+(?:No|number))?|(?:transaction|txn)\\s*(?:id|no|number))[ \\t:#.=-]*([a-z0-9][a-z0-9-]{3,79})").findAll(text).mapNotNull{it.groups[1]?.range}.toList()
