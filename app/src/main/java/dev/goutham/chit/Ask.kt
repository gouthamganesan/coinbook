package dev.goutham.chit

import org.json.JSONArray
import org.json.JSONObject
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit

/*
 * Questions about the ledger. Dates, limits and every sum are worked out here. The model only helps with what was meant:
 * which shop or category, or a sentence about figures this file has already added up.
 */

/** Days asked about, ends included. [label] reads after "spent", as in "last week" or "in October". */
internal data class Span(val from:LocalDate,val to:LocalDate,val label:String)
internal data class Limits(val min:Long?=null,val max:Long?=null){val label get()=when{min!=null&&min==max->" of ${inr(min)}";min!=null&&max!=null->" between ${wholeInr(min)} and ${wholeInr(max)}";min!=null->" over ${wholeInr(min)}";max!=null->" under ${wholeInr(max)}";else->""}}
/**
 * Metrics: sum, count, average, biggest, smallest, latest, list, compare, left, today, net, share, free, which. Groups: category, payee, day, month.
 * [words] are the owner's own words found in names and notes. [without] narrows by leaving out. [than] sets the period now against the one named.
 */
internal data class Ask(val metric:String="sum",val spans:List<Span> = emptyList(),val limits:Limits=Limits(),val categories:List<String> = emptyList(),val merchant:String="",val income:Boolean=false,val group:String="",val per:String="",val coffee:Boolean=false,val words:List<String> = emptyList(),val without:Without=Without(),val method:String="",val days:String="",val than:Boolean=false)
internal data class Without(val categories:List<String> = emptyList(),val merchant:String="")
internal data class AskParts(val spans:List<Span>,val limits:Limits,val rest:String)

private const val MON="jan(?:uary)?|feb(?:ruary)?|mar(?:ch)?|apr(?:il)?|may|june?|july?|aug(?:ust)?|sep(?:t(?:ember)?)?|oct(?:ober)?|nov(?:ember)?|dec(?:ember)?"
private const val DAY_IN="(?:([0-3]?\\d)(?:st|nd|rd|th)?\\s+(?:of\\s+)?($MON)|($MON)\\s+([0-3]?\\d)(?:st|nd|rd|th)?(?!\\d))(?:,?\\s+(20\\d\\d))?"
private const val MONEY="(?:₹|rs\\.?|inr)?\\s*(\\d[\\d,]*(?:\\.\\d{1,2})?)\\s*(k|thousand|l|lakhs?)?\\b"
private val numberWords=mapOf("two" to 2,"three" to 3,"four" to 4,"five" to 5,"six" to 6,"seven" to 7,"ten" to 10,"few" to 3,"couple of" to 2,"couple" to 2)
private val weekdays=DayOfWeek.entries.associateBy{it.name.lowercase()}
private fun rx(p:String)=Regex("(?i)$p")
private fun has(p:String,t:String)=rx(p).containsMatchIn(t)
private fun monthNumber(s:String)=listOf("jan","feb","mar","apr","may","jun","jul","aug","sep","oct","nov","dec").indexOf(s.lowercase().take(3))+1
private fun paise(n:String,unit:String)=amountPaise(n)?.times(when(unit.lowercase().firstOrNull()){'k','t'->1_000L;'l'->100_000L;else->1L})
private fun shortDay(d:LocalDate,today:LocalDate)=datePattern(d,if(d.year==today.year)"d MMM" else "d MMM yyyy")

/** Takes the dates and limits out of a question and leaves the words. */
internal fun askParts(text:String,today:LocalDate):AskParts{
 var rest=text;val found=mutableListOf<Pair<Int,Span>>()
 fun take(p:String,read:(List<String>)->Span?){while(true){val m=rx(p).findAll(rest).firstOrNull{read(it.groupValues)!=null}?:return;found+=m.range.first to read(m.groupValues)!!;rest=rest.replaceRange(m.range," ".repeat(m.value.length))}}
 /** Without a year, the last time that date came round. */
 fun day(d:String,m:String,m2:String,d2:String,y:String):LocalDate?{val month=monthNumber(m.ifEmpty{m2});val n=d.ifEmpty{d2}.toInt()
  fun on(year:Int)=runCatching{LocalDate.of(year,month,n)}.getOrNull()
  return if(y.isNotEmpty())on(y.toInt())else on(today.year)?.takeIf{it<=today}?:on(today.year-1)}
 fun month(m:String,y:String):YearMonth{val n=monthNumber(m);return if(y.isNotEmpty())YearMonth.of(y.toInt(),n)else YearMonth.of(today.year,n).let{if(it>YearMonth.from(today))it.minusYears(1)else it}}
 fun monthName(m:YearMonth)=datePattern(m.atDay(1),if(m.year==today.year)"MMMM" else "MMMM yyyy")
 take("\\b(?:between|from)\\s+$DAY_IN\\s+(?:and|to|till|until)\\s+$DAY_IN"){g->val a=day(g[1],g[2],g[3],g[4],g[5]);val b=day(g[6],g[7],g[8],g[9],g[10]);if(a==null||b==null)null else (if(a<=b)a to b else a.minusYears(1) to b).let{(x,y)->Span(x,y,"from ${shortDay(x,today)} to ${shortDay(y,today)}")}}
 take("\\b(?:between|from)\\s+([0-3]?\\d)(?:st|nd|rd|th)?\\s+(?:and|to|till|until)\\s+$DAY_IN"){g->val b=day(g[2],g[3],g[4],g[5],g[6]);val a=b?.let{runCatching{it.withDayOfMonth(g[1].toInt())}.getOrNull()};if(a==null||a>b)null else Span(a,b,"from ${shortDay(a,today)} to ${shortDay(b,today)}")}
 take("\\b(?:between|from)\\s+($MON)\\s+(?:and|to|till|until)\\s+($MON)\\b"){g->val b=month(g[2],"");val a=month(g[1],"").let{if(it>b)it.minusYears(1)else it};Span(a.atDay(1),b.atEndOfMonth(),"from ${monthName(a)} to ${monthName(b)}")}
 take("\\bsince\\s+$DAY_IN"){g->day(g[1],g[2],g[3],g[4],g[5])?.let{Span(it,today,"since ${shortDay(it,today)}")}}
 take("\\bsince\\s+($MON)(?:\\s+(20\\d\\d))?\\b"){g->month(g[1],g[2]).let{Span(it.atDay(1),today,"since ${monthName(it)}")}}
 take("\\bsince\\s+yesterday\\b"){Span(today.minusDays(1),today,"since yesterday")}
 take("\\b(?:in\\s+|over\\s+|for\\s+)?(?:the\\s+)?(?:last|past|previous)\\s+(\\d{1,3}|${numberWords.keys.sortedByDescending{it.length}.joinToString("|")})\\s+(day|week|month|year)s?\\b"){g->
  val n=(g[1].toIntOrNull()?:numberWords[g[1].lowercase()]?:0).toLong();if(n<1)null else{val from=when(g[2].lowercase()){"day"->today.minusDays(n-1);"week"->today.minusDays(n*7-1);"month"->today.minusMonths(n).plusDays(1);else->today.minusYears(n).plusDays(1)};Span(from,today,"in the last $n ${g[2].lowercase()}${if(n==1L)"" else "s"}")}}
 val monday=today.minusDays(today.dayOfWeek.value-1L)
 take("\\b(?:in\\s+|during\\s+)?(?:the\\s+)?(first|second|third|fourth|last)\\s+week\\s+of\\s+(?:(this|last)\\s+month|($MON))\\b"){g->
  val m=if(g[3].isNotEmpty())month(g[3],"")else YearMonth.from(today).minusMonths(if(g[2].equals("last",true))1 else 0);val n=listOf("first","second","third","fourth").indexOf(g[1].lowercase())
  val from=if(n<0)m.atEndOfMonth().minusDays(6)else m.atDay(1+7*n);Span(from,from.plusDays(6),"in the ${g[1].lowercase()} week of ${monthName(m)}")}
 take("\\bthis\\s+(?:morning|afternoon|evening)\\b"){Span(today,today,"today")}
 take("\\bday\\s+before\\s+yesterday\\b"){today.minusDays(2).let{Span(it,it,"the day before yesterday")}}
 take("\\byesterday(?:'s)?\\b"){today.minusDays(1).let{Span(it,it,"yesterday")}}
 take("\\b(?:today(?:'s)?|tonight)\\b"){Span(today,today,"today")}
 take("\\b(?:on\\s+|over\\s+)?(?:the\\s+)?(this\\s+|last\\s+|previous\\s+)?weekend\\b"){g->val sat=monday.plusDays(5);val now=today>=sat;val back=g[1].isNotBlank()&&!g[1].startsWith("this",true);val s=if(now&&!back)sat else sat.minusDays(7);Span(s,s.plusDays(1),if(now&&!back)"this weekend" else "last weekend")}
 take("\\b(?:this|current)\\s+week(?:'s)?\\b"){Span(monday,today,"this week")}
 take("\\b(?:last|previous|past)\\s+week(?:'s)?\\b"){Span(monday.minusDays(7),monday.minusDays(1),"last week")}
 take("\\b(?:this|current)\\s+month(?:'s)?\\b"){Span(today.withDayOfMonth(1),today,"this month")}
 take("\\b(?:last|previous|past)\\s+month(?:'s)?\\b"){YearMonth.from(today).minusMonths(1).let{Span(it.atDay(1),it.atEndOfMonth(),"last month")}}
 take("\\b(?:this|current)\\s+year(?:'s)?\\b"){Span(today.withDayOfYear(1),today,"this year")}
 take("\\b(?:last|previous|past)\\s+year(?:'s)?\\b"){Span(LocalDate.of(today.year-1,1,1),LocalDate.of(today.year-1,12,31),"last year")}
 take("\\b(?:on\\s+)?$DAY_IN"){g->day(g[1],g[2],g[3],g[4],g[5])?.let{Span(it,it,"on ${shortDay(it,today)}")}}
 // "may" and "mar" are also ordinary words, so on their own they need "in" or the like in front.
 take("\\b(?:in|for|during|of|vs\\.?|versus|than|and)\\s+($MON)(?:\\s+(20\\d\\d))?(?:'s)?\\b"){g->month(g[1],g[2]).let{Span(it.atDay(1),it.atEndOfMonth(),"in ${monthName(it)}")}}
 take("\\b(${MON.replace("|may|","|").replace("mar(?:ch)?","march")})(?:\\s+(20\\d\\d))?(?:'s)?\\b"){g->month(g[1],g[2]).let{Span(it.atDay(1),it.atEndOfMonth(),"in ${monthName(it)}")}}
 take("\\b(?:in|during|for)\\s+(20\\d\\d)\\b"){g->val y=g[1].toInt();Span(LocalDate.of(y,1,1),LocalDate.of(y,12,31),"in $y")}
 take("\\b(?:on\\s+|last\\s+|this\\s+)*(${weekdays.keys.joinToString("|")})(?:'s)?\\b"){g->val want=weekdays.getValue(g[1].lowercase());val back=(today.dayOfWeek.value-want.value+7)%7;val d=today.minusDays((if(back==0&&!has("\\bthis\\b",g[0]))7 else back).toLong());Span(d,d,"on ${datePattern(d,"EEEE, d MMM")}")}
 take("\\b(?:(?:for|of)\\s+)?(?:ever|all\\s+time|overall|till\\s+(?:date|now)|in\\s+total|since\\s+the\\s+(?:start|beginning))\\b"){Span(LocalDate.of(1970,1,1),today,"in all your records")}
 var limits=Limits()
 fun limit(p:String,read:(List<String>)->Limits?){val m=rx(p).find(rest)?:return;read(m.groupValues)?.let{limits=Limits(it.min?:limits.min,it.max?:limits.max);rest=rest.replaceRange(m.range," ".repeat(m.value.length))}}
 limit("\\bbetween\\s+$MONEY\\s+(?:and|to)\\s+$MONEY"){g->val a=paise(g[1],g[2].ifEmpty{g[4]});val b=paise(g[3],g[4]);if(a==null||b==null)null else Limits(minOf(a,b),maxOf(a,b))}
 limit("\\b(?:over|above|(?:more|greater|bigger|higher)\\s+than|at\\s+least|exceeding)\\s+$MONEY"){g->paise(g[1],g[2])?.let{Limits(min=it)}}
 limit("\\b(?:under|below|(?:less|smaller|lower)\\s+than|at\\s+most|up\\s*to)\\s+$MONEY"){g->paise(g[1],g[2])?.let{Limits(max=it)}}
 return AskParts(found.sortedBy{it.first}.map{it.second},limits,rest)
}

private const val SPENDING="\\b(?:spen[dt]|spending|spends|paid|pay|payments?|expenses?|transactions?|purchases?|bought|buy|cost|received?|earn(?:ed)?|income)\\b"
private const val OPEN="^(?:compare|why|should|am\\s+i|is\\s+(?:my|it)|are\\s+my|can\\s+you|tell\\s+me|explain|give\\s+me|how\\s+(?:am|is|are|do)\\b)|\\b(?:summar\\w+|overview|unusual|strange|odd|insights?|advice|trend\\w*|habits?|too\\s+much|cut\\s+(?:down|back)|save\\s+(?:more|money))\\b"
private const val TOP="^(?:my\\s+|the\\s+)*top\\s+(?:\\d{1,2}\\s+)?(?=payments?|expenses?|purchases?|transactions?|spends?|categor|shops?|payees?|places?)"
private const val SHAPED="\\b(?:average|avg|vs|versus)\\b|\\b(?:last|latest|most\\s+recent)\\s+(?:payment|expense|order|purchase|transaction)\\b"
internal fun isQuestion(text:String,today:LocalDate=LocalDate.now()):Boolean{
 val a=askParts(text,today);val words=a.rest.trim().trimEnd('?',' ');val money=moneyEvidence(a.rest,true).isNotEmpty()
 if(!money&&a.limits!=Limits()&&has(SPENDING,words))return true
 if(!money&&words.contains(' ')&&(has(OPEN,words)||has(SHAPED,words)))return true
 // Nobody writes down one payment as "this month", so with no amount a longer stretch of time means a question.
 if(!money&&words.isNotEmpty()&&a.spans.any{it.from!=it.to})return true
 if(has(TOP,words))return true
 return readsAsQuestion(words+(if(a.spans.isEmpty()||money)"" else " today")+if(text.trim().endsWith("?"))"?" else "",money)
}
/** Needs a sentence rather than a figure. */
internal fun isOpenQuestion(text:String)=has(OPEN,text.trim())&&!has("^compare\\b|\\bbudget\\b|\\bthan\\b|\\bon\\s+track\\b|^is\\s+my\\b",text.trim())&&!has("^how\\s+(?:much|many|often)\\b",text.trim())

private class Shape(val metric:String?,val group:String,val per:String,val rest:String)
private fun shapeOf(words:String,spans:Int,today:Boolean=false):Shape{
 var rest=words;fun took(p:String)=rx(p).containsMatchIn(rest).also{if(it)rest=rx(p).replace(rest," ")}
 // What today still allows is not what the month still allows.
 if(has("\\bcan\\s+(?:i|we)\\b.*\\bspend\\b|\\b(?:left|remaining)\\b",rest)&&today)return Shape("today","","",rest.replace(rx("\\bfor\\s*$")," ")+" left")
 if(took("\\b(?:how\\s+many|number\\s+of)\\s+days\\b.*(?:\\b(?:not|no|without|nothing|zero)\\b|n['’]t\\b).*$|\\bno[\\s-]spend\\s+days?\\b"))return Shape("free","","",rest)
 if(took("\\b(?:what|which)?\\s*(?:percentage|percent|share|fraction|proportion|%)(?:\\s+of)?(?:\\s+(?:my|the|total))*(?:\\s+(?:spending|spend|expenses?|money|budget))?\\b"))return Shape("share","","",rest)
 if(took("\\b(?:did|have|do|am)\\s+i\\s+(?:sav(?:e|ed|ing))\\b|\\bmy\\s+savings\\b|\\bnet\\b"))return Shape("net","","",rest)
 // "Can I spend" asks about what the budget still allows, not about what was spent.
 if(has("\\bcan\\s+(?:i|we)\\b.*\\bspend\\b",rest)&&took("\\b(?:per|a|each|every)\\s+day\\b|\\bdaily\\b"))return Shape("allowance","","",rest)
 if(took("\\b(?:over|within|under|on|above|crossed|exceeded)\\s+(?:my\\s+|the\\s+)*budget\\b|\\bon\\s+track\\b"))return Shape("left","","","$rest left")
 val top=took(TOP);if(top&&!has("^\\s*(?:categor|shops?|payees?|places?)",rest))return Shape("biggest","","",rest)
 if(top)rest="top "+rest.trim()
 val each=when{took("\\b(?:per|a|each|every)\\s+day\\b|\\bdaily\\b")->"day";took("\\b(?:per|a|each|every)\\s+week\\b|\\bweekly\\b")->"week";took("\\b(?:per|a|each|every)\\s+month\\b|\\bmonthly\\b")->"month";else->""}
 val usual=took("\\b(?:usually|normally|typically|generally)\\b");if(usual&&each.isEmpty())return Shape("average","","month",rest)
 val average=took("\\b(?:on\\s+)?(?:an?\\s+|my\\s+)?(?:average|avg)\\b")
 val compare=took("\\b(?:compared?(?:\\s+(?:to|with))?|vs\\.?|versus|difference|more\\s+than|less\\s+than|than)\\b")
 val group=when{
  took("\\b(?:which|what|top|by|per|each|every|biggest)\\s+(?:\\w+\\s+)?categor(?:y|ies)\\b|\\bcategory\\s*wise\\b|\\b(?:break\\s*(?:down|up)|split\\s*up)\\b|^\\s*where\\s+(?:did|does|do|is|has|have|am)\\b(?:.*\\b(?:money|salary|go(?:ing)?|gone|went)\\b)?")->"category"
  took("^\\s*what\\s+(?:did|do|have|am)\\s+i\\s+spen[dt](?:ing)?\\s+(?:the\\s+)?most(?:\\s+(?:money\\s+)?on)?\\b")->"category"
  took("\\b(?:which|what|top|by|per)\\s+(?:\\w+\\s+)?(?:shops?|stores?|merchants?|payees?|persons?|people|places?|apps?|restaurants?)\\b|^\\s*who(?:m)?\\b")->"payee"
  took("\\b(?:which|what|by)\\s+days?\\b")->"day";took("\\b(?:which|what|by)\\s+months?\\b")->"month";else->""}
 val metric=when{
  average||each.isNotEmpty()&&!has("\\b(?:how\\s+many|how\\s+often)\\b",rest)->"average"
  compare||spans>1->"compare"
  took("^\\s*when\\b")->{took("\\blast\\b");"latest"}
  took("\\b(?:last\\s+time|latest|most\\s+recent)\\b|\\blast\\s+(?=(?:payment|transaction|order|expense|purchase)\\b)")->"latest"
  took("\\b(?:smallest|lowest|cheapest|least)\\b")->"smallest"
  took("^\\s*(?:show|list|see|find)\\b(?:\\s+(?:me|all|my))*|^\\s*what\\s+did\\s+i\\s+buy\\b")->"list"
  else->null}
 if(group.isNotEmpty())took("\\b(?:most|money|top)\\b")
 return Shape(metric,group,each,rest)
}
/** Parts of a question that narrow it by something other than a shop or category. [rest] is what remains to be read. */
private class Narrowing(val method:String,val days:String,val without:Without,val exact:Long?,val rest:String)
/** Null when it leaves out something that can't be placed; ignoring that would give a wrong total. */
private fun narrowing(text:String,labels:Map<String,String>,payees:List<String>,today:LocalDate):Narrowing?{
 var rest=text.replace(rx("\\b(?:eat|eats|ate|eaten)\\s+out\\b"),"eating out")
 fun take(p:String):MatchResult?=rx(p).find(rest)?.also{rest=rest.replaceRange(it.range," ".repeat(it.value.length))}
 val out=take("\\b(?:without|excluding|except(?:\\s+for)?|apart\\s+from|other\\s+than|not\\s+counting|leaving\\s+out|besides)\\s+(?:the\\s+|my\\s+)?(.+?)(?=\\s+(?:this|last|in|on|for|since|during|today|yesterday)\\b|[?.]|$)")?.groupValues?.get(1)
 val left=out?.let{question("spent $it",labels,payees,today)?.let{q->Without(q.getJSONArray("categories").let{c->(0 until c.length()).map(c::getString)},q.optString("merchant"))}}
 if(out!=null&&(left==null||left==Without()))return null
 val method=take("\\b(?:on|by|via|using|through|with|in)\\s+(?:my\\s+)?(upi|gpay|google\\s+pay|phone\\s?pe|cash|neft|imps|rtgs|(?:credit\\s+|debit\\s+)?cards?)\\b(?!\\s+(?:bills?|payments?|dues?))")?.groupValues?.get(1)?.lowercase().orEmpty()
  .let{when{it.startsWith("g")||it.startsWith("phone")->"UPI";"card" in it->"Card";it=="cash"->"Cash";else->it.uppercase()}}
 val days=take("\\b(?:on\\s+|over\\s+|during\\s+)?(?:the\\s+)?(weekends|weekdays)\\b")?.groupValues?.get(1)?.lowercase().orEmpty()
 // "Where did I spend 480?" asks for that payment.
 val exact=if(has("^\\s*(?:what|where|when|who|which)\\b",rest)&&!has(TOP,rest)&&askParts(rest,today).limits==Limits())moneyEvidence(askParts(rest,today).rest,true).singleOrNull()?.takeIf{it.paise>=1000} else null
 if(exact!=null)rest=rest.replace(exact.text," ")
 return Narrowing(method,days,left?:Without(),exact?.paise,rest)
}
/** The word itself, or the start of a longer one: "dog" finds "dog food" and "maid" finds "Maid salary", in names, notes and typed sentences. */
internal fun mentions(e:Entry,word:String)=Regex("(?i)(?<![\\p{L}\\p{N}])"+Regex.escape(word)).let{r->r.containsMatchIn(e.title)||r.containsMatchIn(e.details)||e.splitTitle?.let(r::containsMatchIn)==true||e.sourceId.isNullOrBlank()&&r.containsMatchIn(e.source)}
/** One letter wrong, missing or extra. */
private fun nearly(a:String,b:String):Boolean{
 if(kotlin.math.abs(a.length-b.length)>1||a==b)return a==b
 val i=a.zip(b).takeWhile{(x,y)->x==y}.size
 return a.drop(i+1)==b.drop(i+1)||a.drop(i)==b.drop(i+1)||a.drop(i+1)==b.drop(i)
}
private fun plainWords(text:String)=Regex("[\\p{L}][\\p{L}'’]+").findAll(text).map{it.value.lowercase().removeSuffix("'s").removeSuffix("’s")}.toList()
/** Words that aren't part of asking, a category, a date or a known payee. */
private fun strangers(rest:String,labels:Map<String,String>,payees:List<String>):List<String>{
 val names=payees.flatMap(::nameTokens).toSet();val kinds=labels.values.flatMap(::labelWords).toSet()
 return plainWords(blankSpendWords(rest)).filter{it.length>=3&&it !in askVocabulary&&it !in names&&labelWords(it).none(kinds::contains)}.distinct()
}
/** The whole question read by rules, or null when a word in it isn't understood and the model should look. */
internal fun readAsk(text:String,labels:Map<String,String>,payees:List<String>,today:LocalDate=LocalDate.now(),entries:List<Entry> = emptyList()):Ask?{
 val n=narrowing(text,labels,payees,today)?:return null
 val a=askParts(n.rest,today);val s=shapeOf(a.rest.replace("?"," "),a.spans.size,a.spans.singleOrNull()?.label=="today")
 // The owner's own words come before the model: a note that says "maid" answers a question about the maid.
 var rest=s.rest;val words=mutableListOf<String>()
 for(w in strangers(rest,labels,payees)){
  val stem=labelWords(w).firstOrNull()?:w
  val found=if(entries.any{mentions(it,stem)})stem else if(w.length>=5)entries.flatMap{nameTokens(it.title)}.firstOrNull{nearly(it,w)} else null
  if(found==null)return null
  words+=found;rest=rx("(?<![\\p{L}])"+Regex.escape(w)+"(?:['’]s)?(?![\\p{L}])").replace(rest," ")
 }
 val q=question("spent "+rest.trim().replace(Regex("\\s+")," "),labels,payees,today)?:return null
 // A total that quietly ignores a word would be wrong, so every word has to be accounted for.
 val known=askVocabulary+nameTokens(q.optString("merchant"))+q.getJSONArray("categories").let{c->(0 until c.length()).flatMap{nameTokens(labels[c.getString(it)].orEmpty())}}
 if(plainWords(blankSpendWords(rest)).any{it !in known})return null
 // In "grocery bill", bill is only the word for a payment.
 val cats=q.getJSONArray("categories").let{c->(0 until c.length()).map(c::getString)}
 if(cats.size>1&&"bill" in cats&&!has("\\b(?:and|vs|versus|or)\\b|[,&+]",text))q.put("categories",JSONArray(cats-"bill"))
 // "Dog food" is filed where the owner put it, which need not be food.
 if(words.isNotEmpty()&&cats.isNotEmpty()&&entries.none{e->e.category in cats&&words.all{mentions(e,it)}})q.put("categories",JSONArray())
 if(has(TO_ME,text))q.put("direction","in")
 return shaped(q,text,a,s,labels).copy(words=words).narrowed(n)
}
private const val TO_ME="\\b(?:sen[dt]|gave|give|given|paid|pay|transfer(?:red)?|return(?:ed)?|refund(?:ed)?)\\s+(?:(?:money|it)\\s+)?(?:back\\s+)?(?:to\\s+)?me\\b"
private fun Ask.narrowed(n:Narrowing)=copy(categories=categories-n.without.categories.toSet(),merchant=merchant.takeUnless{it.isNotEmpty()&&it.equals(n.without.merchant,true)}.orEmpty(),without=n.without,method=n.method,days=n.days)
 .let{if(n.exact==null)it else it.copy(metric=if(it.metric=="latest")"latest" else "which",limits=Limits(n.exact,n.exact),group="")}
/** The rules already answer every plain total, so a reading with nothing to look for means the question was not understood. */
internal fun Ask.understood()=metric !in setOf("sum","count","list","average","biggest","smallest","latest")||group.isNotEmpty()||categories.isNotEmpty()||merchant.isNotBlank()||words.isNotEmpty()||method.isNotEmpty()||days.isNotEmpty()||without!=Without()||coffee
/** Says which word was the trouble, instead of showing a total for something else. */
internal fun notUnderstood(text:String,labels:Map<String,String>,entries:List<Entry>,today:LocalDate=LocalDate.now()):LedgerAnswer{
 val odd=strangers(askParts(text,today).rest,labels,entries.map{it.title}.distinct()).filter{w->entries.none{mentions(it,w)}}
 return LedgerAnswer("",if(odd.isEmpty())CANNOT_ANSWER else "Couldn’t match ${odd.take(2).joinToString(" or "){"“$it”"}} to anything in your records. Try a shop, a category or some dates.",emptyList())
}
/** A payee known only from payments still in Check: say what is waiting, since nothing has been counted for them yet. */
internal fun waitingAnswer(text:String,labels:Map<String,String>,entries:List<Entry>,today:LocalDate=LocalDate.now()):LedgerAnswer?{
 val (waiting,rest)=entries.partition{it.status=="review"}
 val asked=strangers(askParts(text,today).rest,labels,rest.map{it.title}.distinct())
 val hits=waiting.filter{e->nameTokens(e.title).any{t->asked.any{w->t==w||w.length>=5&&nearly(t,w)}}}.ifEmpty{return null}
 val one=hits.singleOrNull()
 return LedgerAnswer("",if(one!=null)"${inr(one.amount)} ${if(one.direction=="in")"from" else "to"} ${one.title.trim()} is waiting in Check, so it isn’t counted yet." else "${hits.size} payments matching that are waiting in Check, so they aren’t counted yet.",hits.sortedByDescending{it.date}.take(5))
}
/** Words that shape a question without naming what it is about. */
private val askVocabulary=("how much many often did do does have has had been be is are was were am the an my me we our us all any and or of on at to from for with in by it that this what which where show list tell see find so ok please just only "+
 "spend spent spending spends spendings paid pay paying payment payments transaction transactions purchase purchases expense expenses expenditure bought buy cost costs money total totals amount count number times time sum entries entry entries order orders ordered ride rides trip trips bill bills everything anything things stuff "+
 "left remaining still can budget biggest largest highest costliest expensive most more income earn earned earning earnings receive received get got come came make made give gave given send sent go went gone going credited used using use now overall single one per far take took taken buying exactly roughly about already really actually also total whole entire altogether back does was day days").split(" ").toSet()
/** The model's reading, with dates, limits and the kind of question still taken from the words themselves. */
internal fun modelAsk(text:String,q:JSONObject,labels:Map<String,String>,today:LocalDate=LocalDate.now(),payees:List<String> = emptyList()):Ask{
 val n=narrowing(text,labels,payees,today);if(n!=null){val a=askParts(n.rest,today);return shaped(q,text,a,shapeOf(a.rest.replace("?"," "),a.spans.size,a.spans.singleOrNull()?.label=="today"),labels).narrowed(n)}
 val a=askParts(text,today);return shaped(q,text,a,shapeOf(a.rest.replace("?"," "),a.spans.size),labels)
}
private fun shaped(q:JSONObject,text:String,a:AskParts,s:Shape,labels:Map<String,String>):Ask{
 val names=q.optJSONArray("categories")?:JSONArray()
 val raw=(0 until names.length()).map{names.optString(it)};val wanted=raw.map{resolveCategory(it,labels)}.filter{it!="other"||raw.size==1&&raw[0].equals("other",true)}.distinct()
 val merchant=q.optString("merchant").take(100).trim().takeUnless{it.equals("null",true)}.orEmpty()
 val metric=s.metric?:q.optString("metric","sum").takeIf{it in setOf("sum","count","average","biggest","smallest","latest","list","compare","left")}?:"sum"
 val coffee=merchant.isBlank()&&(wanted.isEmpty()||wanted==listOf("eat"))&&(asksAboutCoffee(text)||raw.singleOrNull().equals("coffee",true))
 val spans=a.spans.ifEmpty{when(q.optString("period")){"today"->listOf("today");"yesterday"->listOf("yesterday");"week"->listOf("this week");"last_month"->listOf("last month");"all"->listOf("all time");else->emptyList()}.flatMap{askParts(it,LocalDate.now()).spans}.takeIf{!q.has("kind")||q.optString("kind")!="ask"||q.optBoolean("trustPeriod")}.orEmpty()}
 return Ask(metric,spans,a.limits,if(coffee)listOf("eat")else wanted,merchant,q.optString("direction")=="in",s.group.ifEmpty{q.optString("group").takeIf{it in setOf("category","payee","day","month")&&metric in setOf("sum","biggest")}.orEmpty()},s.per,coffee,than=metric=="compare"&&spans.size==1&&has("\\bthan\\b",text))
}

/** Every figure is added up from counted entries. */
internal fun answerAsk(ask:Ask,entries:List<Entry>,labels:Map<String,String>,budget:Long,today:LocalDate=LocalDate.now(),limits:Map<String,Long> = emptyMap()):LedgerAnswer{
 if(ask.metric=="left"&&ask.categories.isNotEmpty()){
  val named=ask.categories.joinToString(" and "){labels[it]?:"Other"};val set=ask.categories.filter{it in limits}
  if(set.isEmpty())return LedgerAnswer("","$named has no budget yet. You can set one in Settings, Budget.",emptyList())
  val used=entries.filter{it.status=="posted"&&it.direction=="out"&&it.category in set&&it.date.startsWith(today.toString().take(7))&&it.date<=today.toString()}.sumOf{it.amount};val left=set.sumOf{limits.getValue(it)}-used
  return LedgerAnswer(wholeInr(kotlin.math.abs(left)),(if(left>=0)"left for " else "over on ")+set.joinToString(" and "){(labels[it]?:"Other").lowercase()}+" this month, ${wholeInr(used)} spent",emptyList())
 }
 if(ask.metric=="left"){val m=dayMoney(entries,budget,today);return LedgerAnswer(wholeInr(kotlin.math.abs(m.month)),if(m.month>=0)"left this month" else "over this month",emptyList())}
 if(ask.metric=="allowance"){val m=dayMoney(entries,budget,today);return if(m.month<0)LedgerAnswer(wholeInr(-m.month),"over budget this month, so nothing is left to share out",emptyList())else LedgerAnswer(wholeInr(m.month/m.days),"a day keeps you on budget, ${wholeInr(m.month)} left for ${m.days} ${if(m.days==1)"day" else "days"}",emptyList())}
 if(ask.metric=="today"){val m=dayMoney(entries,budget,today);return LedgerAnswer(wholeInr(kotlin.math.abs(if(m.month<0)m.month else m.left)),if(m.month<0)"over budget this month, so nothing is left for today" else if(m.left<0)"over today’s share, ${wholeInr(m.month)} left this month" else "left for today, ${wholeInr(m.month)} left this month",emptyList())}
 // "Swiggy and Zomato" may be two shops or one name, so the whole name is tried first.
 val shops=ask.merchant.takeIf{it.isNotBlank()}?.let{whole->if(entries.any{it.title.contains(whole,true)||it.details.contains(whole,true)})listOf(whole)else whole.split(Regex("(?i)\\s+and\\s+|\\s*[,&]\\s*")).filter{it.length>=3}.ifEmpty{listOf(whole)}}.orEmpty()
 val counted=entries.filter{it.status=="posted"&&(it.direction=="in")==ask.income&&(ask.categories.isEmpty()||it.category in ask.categories)&&(shops.isEmpty()||shops.any{s->it.title.contains(s,true)||it.details.contains(s,true)})&&(!ask.coffee||isCoffee(it))&&(ask.limits.min==null||it.amount>=ask.limits.min)&&(ask.limits.max==null||it.amount<=ask.limits.max)&&
  ask.words.all{w->mentions(it,w)}&&it.category !in ask.without.categories&&(ask.without.merchant.isBlank()||!it.title.contains(ask.without.merchant,true))&&(ask.method.isEmpty()||it.paymentMethod.contains(ask.method,true))&&
  (ask.days.isEmpty()||(LocalDate.parse(it.date).dayOfWeek.value>5)==(ask.days=="weekends"))}
 val month=Span(today.withDayOfMonth(1),today,"this month");val always=Span(LocalDate.of(1970,1,1),today,"in all your records")
 val span=ask.spans.firstOrNull()?:if(ask.metric in setOf("latest","which")||ask.group=="month"||ask.per=="month")always else month
 fun within(s:Span)=counted.filter{it.date>=s.from.toString()&&it.date<=s.to.toString()}
 val hits=sortEntriesByChronology(within(span));val total=hits.sumOf{it.amount}
 val on=(when{ask.merchant.isNotBlank()->" ${if(ask.income)"from" else "at"} ${ask.merchant}";ask.coffee->" on coffee";ask.categories.isNotEmpty()->" ${if(ask.income)"as" else "on"} "+ask.categories.joinToString(" and "){(labels[it]?:"Other").lowercase()};ask.words.isNotEmpty()->" ${if(ask.income)"from" else "on"} “${ask.words.joinToString(" ")}”";else->""})+
  (if(ask.method.isEmpty())"" else " by ${if(ask.method=="UPI"||ask.method.length==4&&ask.method.all(Char::isUpperCase))ask.method else ask.method.lowercase()}")+(if(ask.days.isEmpty())"" else " on ${ask.days}")+
  (if(ask.without==Without())"" else " without "+(ask.without.categories.map{(labels[it]?:"Other").lowercase()}+listOf(ask.without.merchant).filter(String::isNotBlank)).joinToString(" or "))
 val spent=if(ask.income)"received" else "spent";fun payments(n:Int)="$n ${if(n==1)"payment" else "payments"}${ask.limits.label}"
 val sides=ask.metric=="compare"&&!ask.than&&ask.categories.size>1&&ask.spans.size<2
 if(ask.metric=="compare"&&!sides){
  // "More than last month" is about now, so now comes first.
  if(ask.than&&!(today in span.from..span.to)){val now=when(span.label){"last week"->Span(today.minusDays(today.dayOfWeek.value-1L),today,"this week");"yesterday"->Span(today,today,"today");"last year"->Span(today.withDayOfYear(1),today,"this year");else->month}
   return answerAsk(ask.copy(spans=listOf(now,span),than=false),entries,labels,budget,today,limits)}
  val second=ask.spans.getOrNull(1)?:when(span.label){"this week"->askParts("last week",today).spans[0];"last month"->month;"last week"->Span(today.minusDays(today.dayOfWeek.value-1L),today,"this week");else->askParts("last month",today).spans[0]}
  // A month still running is compared with the same number of days, or it would always look smaller.
  val running=listOf(span,second).firstOrNull{it.label in setOf("this month","this week","this year")||today in it.from..it.to}
  fun part(s:Span)=if(running==null||s==running)s else s.copy(to=minOf(s.to,s.from.plusDays(ChronoUnit.DAYS.between(running.from,minOf(today,running.to)))))
  val a=within(part(span)).sumOf{it.amount};val b=within(part(second)).sumOf{it.amount}
  return LedgerAnswer(wholeInr(kotlin.math.abs(a-b)),(if(a==b)"no difference" else if(a>b)"more ${span.label} than ${second.label}" else "less ${span.label} than ${second.label}")+on+if(running!=null)", by the same day" else "",emptyList(),listOf(span.label.replaceFirstChar(Char::uppercase) to a,second.label.replaceFirstChar(Char::uppercase) to b))
 }
 if(ask.metric=="net"){val rows=entries.filter{it.status=="posted"&&it.date>=span.from.toString()&&it.date<=span.to.toString()};val got=rows.filter{it.direction=="in"}.sumOf{it.amount};val gone=rows.filter{it.direction=="out"}.sumOf{it.amount}
  return LedgerAnswer(wholeInr(kotlin.math.abs(got-gone)),"${if(got>=gone)"more came in than went out" else "more went out than came in"} ${span.label}",emptyList(),listOf("Received" to got,"Spent" to gone))}
 if(ask.metric=="free"){val to=minOf(span.to,today);val first=entries.minOfOrNull{it.date}?.let(LocalDate::parse)?:today;val from=maxOf(span.from,first);val used=hits.map{it.date}.toSet()
  val free=generateSequence(from){it.plusDays(1)}.takeWhile{it<=to}.count{it.toString() !in used};return LedgerAnswer("$free","${if(free==1)"day" else "days"} with nothing spent$on ${span.label}",emptyList())}
 if(ask.metric=="share"){val all=entries.filter{it.status=="posted"&&it.direction=="out"&&it.date>=span.from.toString()&&it.date<=span.to.toString()}.sumOf{it.amount}
  return if(on.isEmpty()||all==0L)LedgerAnswer("",if(all==0L)"Nothing was spent ${span.label}." else CANNOT_ANSWER,emptyList())else LedgerAnswer("${Math.round(total*100.0/all)}%","of what you spent ${span.label} was$on, ${wholeInr(total)} of ${wholeInr(all)}",hits.take(5))}
 if(ask.metric=="which"&&hits.size==1)return hits[0].let{LedgerAnswer(inr(it.amount),"${if(ask.income)"from" else "to"} ${it.title.ifBlank{"Untitled"}}, ${dayLabel(it.date,today).let{d->if(d=="Today"||d=="Yesterday")d.lowercase()else d}}",hits)}
 if(hits.isEmpty())return LedgerAnswer(if(ask.metric=="count")"0" else "₹0","nothing counted$on${ask.limits.label} ${span.label}",emptyList())
 val each=when(if(sides)"category" else ask.group){"category"->hits.groupBy{labels[it.category]?:"Other"};"payee"->hits.groupBy{it.title.trim().ifBlank{"Untitled"}.lowercase()}.values.associateBy{it.first().title.trim().ifBlank{"Untitled"}};"day"->hits.groupBy{dayLabel(it.date,today)};"month"->hits.groupBy{datePattern(LocalDate.parse(it.date),"MMMM yyyy")};else->null}
 if(each!=null&&ask.metric!="average"){val sums=each.map{(k,v)->k to v.sumOf{it.amount}}.sortedByDescending{it.second};return LedgerAnswer(wholeInr(sums[0].second),"${sums[0].first} had the most$on ${span.label}, out of ${wholeInr(total)} $spent",emptyList(),sums.take(8))}
 return when(ask.metric){
  "count"->LedgerAnswer("${hits.size}",payments(hits.size).substringAfter(' ')+"$on ${span.label}, ${wholeInr(total)} in all",hits.take(5))
  "biggest"->hits.sortedByDescending{it.amount}.let{LedgerAnswer(inr(it[0].amount),"biggest payment$on${ask.limits.label} ${span.label}",it.take(5))}
  "smallest"->hits.sortedBy{it.amount}.let{LedgerAnswer(inr(it[0].amount),"smallest payment$on${ask.limits.label} ${span.label}",it.take(3))}
  "latest"->hits.maxWith(compareBy<Entry>{it.date}.thenBy{it.occurredAt?:0L}.thenBy{it.id}).let{e->LedgerAnswer(inr(e.amount),"last ${if(ask.income)"money in" else "payment"}${on.replaceFirst(" on "," for ")}, ${dayLabel(e.date,today).let{if(it=="Today"||it=="Yesterday")it.lowercase()else it}}",hits.sortedByDescending{it.date}.take(5))}
  "average"->{
   val from=maxOf(span.from,LocalDate.parse(hits.minOf{it.date}).let{if(span.from.year<=1970)it else span.from});val to=minOf(span.to,today);val days=ChronoUnit.DAYS.between(from,to)+1
   val (n,unit)=when(ask.per){"month"->(ChronoUnit.MONTHS.between(YearMonth.from(from),YearMonth.from(to))+1) to "month";"week"->((days+6)/7) to "week";"day"->days to "day";else->if(on.isEmpty()&&ask.limits==Limits())days to "day" else hits.size.toLong() to "payment"}
   LedgerAnswer(wholeInr(total/maxOf(n,1)),"a $unit on average$on ${span.label}, ${wholeInr(total)} over $n ${unit}${if(n==1L)"" else "s"}",emptyList())}
  "list","which"->LedgerAnswer(wholeInr(total),"$spent$on ${span.label}, ${payments(hits.size)}",hits.take(30))
  else->LedgerAnswer(wholeInr(total),"$spent$on ${span.label}, ${payments(hits.size)}",hits.take(5))
 }
}

/** Figures for an open question, already added up, so the model has nothing to calculate. */
internal fun ledgerDigest(text:String,entries:List<Entry>,labels:Map<String,String>,budget:Long,today:LocalDate=LocalDate.now(),limits:Map<String,Long> = emptyMap()):String{
 val asked=askParts(text,today).spans;val spans=(asked+askParts("this month and last month",today).spans).distinctBy{it.label}.take(3)
 val posted=entries.filter{it.status=="posted"};val left=dayMoney(entries,budget,today)
 return buildString{
  appendLine("Today is ${datePattern(today,"d MMMM yyyy")}, day ${today.dayOfMonth} of ${today.lengthOfMonth()}. Monthly budget ${wholeInr(budget)}; ${wholeInr(kotlin.math.abs(left.month))} ${if(left.month>=0)"left" else "over"} this month.")
  if(limits.isNotEmpty())appendLine("Category budgets this month: "+limits.map{(id,l)->"${labels[id]?:"Other"} "+limitLine(posted.filter{it.direction=="out"&&it.category==id&&it.date.startsWith(today.toString().take(7))}.sumOf{it.amount},l)}.joinToString("; ")+".")
  for(s in spans){val rows=posted.filter{it.date>=s.from.toString()&&it.date<=s.to.toString()};val out=rows.filter{it.direction=="out"};if(rows.isEmpty()){appendLine("${s.label}: nothing recorded.");continue}
   val sum=out.sumOf{it.amount};appendLine("${s.label}: spent ${wholeInr(sum)} in ${out.size} payments; received ${wholeInr(rows.filter{it.direction=="in"}.sumOf{it.amount})}.")
   appendLine(" Category totals, each many payments added up: "+out.groupBy{labels[it.category]?:"Other"}.map{(k,v)->Triple(k,v.sumOf{it.amount},v.size)}.sortedByDescending{it.second}.take(8).joinToString("; "){(k,v,n)->"$k ${wholeInr(v)} ($n payments, ${if(sum==0L)0 else v*100/sum}%)"})
   appendLine(" Payee totals: "+out.groupBy{it.title.trim().lowercase()}.values.map{it.first().title.trim() to it.sumOf{e->e.amount}}.sortedByDescending{it.second}.take(6).joinToString("; "){(k,v)->"$k ${wholeInr(v)}"})
   appendLine(" $LARGEST "+out.sortedByDescending{it.amount}.take(4).joinToString("; "){"${it.title.trim()} ${wholeInr(it.amount)} on ${shortDay(LocalDate.parse(it.date),today)}"})
  }
 }
}
private const val LARGEST="Largest single payments:"
private val sentenceEnd=Regex("(?<=[.!?])(?<!\\b(?:Mr|Mrs|Ms|Dr|St|Ltd|Pvt|Co|No)\\.)\\s+")
private val topPayment=Regex("(?i)\\b(?:single|largest|biggest|highest|most\\s+expensive)(?:\\s+(?:single|individual|one))*\\s+(?:payment|purchase|transaction)\\b")
/** A category's total is a real figure but not a payment, so "the largest payment was" has to give the largest payment. */
private fun truePayments(answer:String,digest:String):String{
 val amount=Regex("₹[\\d,]*\\d");val largest=digest.lines().filter{LARGEST in it}.mapNotNull{amount.find(it.substringAfter(LARGEST))?.value}
 return answer.split(sentenceEnd).filter{s->!topPayment.containsMatchIn(s)||amount.findAll(s).any{it.value in largest}}.joinToString(" ")
}
/** Every number in the model's sentence has to be one it was given. */
internal fun groundedSentence(sentence:String,digest:String,question:String):String?{
 val number=Regex("\\d[\\d,]*(?:\\.\\d+)?");fun all(s:String)=number.findAll(s).map{it.value.replace(",","").trimEnd('.')}.toSet()
 val clean=truePayments(sentence.trim().replace(Regex("\\s+")," ").take(400),digest);val known=all(digest)+all(question)
 return clean.takeIf{it.length>=8&&all(it).all{n->n in known}&&!Regex("(?i)\\b\\d[\\d.,]*\\s*(?:k|lakhs?|crores?)\\b").containsMatchIn(it)}
}
