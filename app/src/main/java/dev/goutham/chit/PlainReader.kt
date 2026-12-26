package dev.goutham.chit

import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.util.Locale

/** Reads a typed line without a model, in the shape Nano answers in, so [groundedEntries] checks both the same way. */
internal fun plainReading(text:String,labels:Map<String,String>,payees:List<String>,today:LocalDate=LocalDate.now()):JSONObject?{
 if(text.isBlank()||isOtp(text))return null
 val money=spokenAmounts(text)
 if(readsAsQuestion(text,money.isNotEmpty()))return if(money.isEmpty())question(text,labels,payees,today)else null
 if(money.isEmpty())return null
 val entries=if(isBankMessage(text))listOfNotNull(bankEntry(text,labels,payees,today))else typedEntries(text,money,labels,payees,today)
 return if(entries.isEmpty())null else JSONObject().put("kind","entries").put("entries",JSONArray(entries))
}

private fun has(pattern:String,text:String)=Regex("(?i)$pattern").containsMatchIn(text)
private fun blank(text:String,range:IntRange)=text.replaceRange(range," ".repeat(range.last-range.first+1))
private fun titleCase(text:String)=Regex("(^|[\\s(])(\\p{Ll})").replace(text){it.groupValues[1]+it.groupValues[2].uppercase(Locale.ROOT)}
private fun phrase(words:String)=Regex("(?i)(?<![\\p{L}\\p{N}])${Regex.escape(words.trim())}(?![\\p{L}\\p{N}])")

/* Amounts */
private const val DATE_ONLY="\\bon\\s+(?:the\\s+)?(\\d{1,2})(?:st|nd|rd|th)\\b(?!\\s+(?:floor|cross|street|main|avenue))"
private val clock=Regex("(?i)\\b(?:(?:[01]?\\d|2[0-3]):[0-5]\\d(?::[0-5]\\d)?\\s*(?:[ap]\\.?m\\b\\.?)?|(?:0?[1-9]|1[0-2])(?:\\.[0-5]\\d)?\\s*[ap]\\.?m\\b\\.?)")
private val bareClock=Regex("(?i)(?:\\bat|\\baround|\\bby)\\s+(?:1[0-2]|[1-9])(?:\\.[0-5]\\d)?(?![\\d,.]*\\d|\\s*(?:k|lakhs?|lacs?|rs|rupees|bucks)\\b|/-)")
private fun marked(text:String,m:MoneyEvidence)=!m.text.first().isDigit()||m.text.last().isLetter()||has("^\\s*(?:rs\\b|rupees?\\b|bucks\\b|/-)",text.substring(m.offset+m.text.length))
/** Numbers the shared evidence pass allows but a reader would not call money: "2 shirts", "at 6", "3rd", "A2B", "5 km". */
private fun spokenAmounts(text:String):List<MoneyEvidence>{
 val times=(clock.findAll(text)+bareClock.findAll(text)+Regex("(?i)$DATE_ONLY").findAll(text)).map{it.range}.toList()
 val hard=moneyEvidence(text,true).filterNot{balanceEvidence(text,it)}.filter{m->
  val after=text.substring(m.offset+m.text.length);val before=text.substring(0,m.offset)
  if(marked(text,m))return@filter true
  !(before.lastOrNull()?.let{it.isLetterOrDigit()||it=='#'||it=='.'}==true||times.any{m.offset in it}||has("^(?:st|nd|rd|th|[ap]\\.?m)\\b|^\\s*%|^-\\d|^\\s*(?:kgs?|gms?|grams?|g|ltrs?|lit(?:re|er)s?|ml|kms?|people|persons|pax|weeks?|months?|years?|yrs|hours?|hrs?|mins?|minutes|nights?|x|times|dollars?|euros?|pounds?)\\b|^\\s*days?\\b(?!\\s*care)",after))
 }
 val largest=hard.maxOfOrNull{it.paise}?:0
 return hard.filter{m->
  if(marked(text,m)||hard.size==1)return@filter true
  val rupees=m.paise/100;val whole=m.paise%100==0L&&m.text.all(Char::isDigit)
  val before=text.substring(0,m.offset);val after=text.substring(m.offset+m.text.length)
  val counted=whole&&largest>m.paise&&has("^\\s*\\p{L}",after)&&(rupees<=4||rupees<=12&&has("\\d\\s*$",text)&&hard.size==2)
  val share=whole&&rupees<=12&&largest>m.paise&&has("\\bfor\\s+$",before)
  val label=has("\\b(?:flat|room|gate|floor|no\\.?|platform|sector|block|phase|iphone|seat|route|invoice|pin(?:code)?|phone|mobile)\\s*$",before)
  val year=whole&&rupees in 2020..2035&&largest>m.paise&&has("\\p{L}\\s+$",before)&&has("^\\s+[\\p{L}\\d]",after)&&!has("\\b(?:and|paid|spent|gave|sent)\\s+$",before)
  !(counted||share||label||year)
 }
}

/* Entries */
private val separator=Regex("(?i)\\n+|;|,(?=\\s)|\\s+(?:and|&|plus|then)\\s+|\\s*\\+\\s*|(?<!\\brs)(?<!\\binr)(?<!\\bdr)(?<!\\bst)(?<!\\bmr)(?<!\\bmrs)\\.\\s+")
private const val METHOD="(?:upi|gpay|google\\s+pay|phone\\s?pe|paytm|cash|neft|imps|rtgs|bank\\s+transfer|wallet|(?:(?:credit|debit|hdfc|icici|axis|sbi|kotak|my)\\s+)*card)"
private val methodPhrase=Regex("(?i)\\b(?:via|by|using|through|with|on|in)\\s+(?:my\\s+)?$METHOD\\b(?!\\s+(?:bill|payment|due|recharge))|\\b(?:upi|gpay|cash)\\s*$")
private val filler=Regex("(?i)\\b(?:spent|spend|paid|pay|bought|buy|received|got|rupees?|rs|inr|bucks|only|just|i|i've|we|my|have|had|was|were|some|about|around|approx|cost|costs|sent|send|gave|give|lent|borrowed|transferred|credited|debited|me|back|please|add|this\\s+(?:morning|afternoon|evening)|tonight|last\\s+night|morning|evening|afternoon)\\b|/-|₹")
private const val STOP="(?:\\s+(?:for|with|via|using|by|on|in|at|from|to|through|towards|because|after|before|near)\\b|\\s*[,;:(\\n]).*$"
private val vaguePlace=Regex("(?i)^(?:(?:the|my|our)\\s+)?(?:home|work|office|school|college|airport|station|night|noon|lunch|dinner|breakfast|me|get|buy|the)$")
private fun tidy(raw:String)=raw.replace(filler," ").replace(Regex("\\s+")," ").trim(' ',',','.','-',':',';','&','+','(',')','?','!').replace(Regex("(?i)^(?:(?:for|on|at|a|an|the|to|from|of|in|and|as|towards|by|with)\\s+)+|(?:\\s+(?:for|on|at|to|from|of|in|and|by|with|the))+$|^(?:for|on|at|a|an|the|to|from|of|in|and|by|with)$"),"").trim()
private fun named(preposition:String,rest:String):String?=Regex("(?i)(?:^|\\s)$preposition\\s+(?:the\\s+)?(?=[\\p{L}\\p{N}])(.+)$").find(rest)?.groupValues?.get(1)?.replace(Regex("(?i)$STOP",RegexOption.DOT_MATCHES_ALL),"")?.trim(' ','.','-','!','?')?.takeUnless{it.isEmpty()||vaguePlace.matches(it)}
private fun splitEntries(text:String,money:List<MoneyEvidence>):List<Pair<IntRange,MoneyEvidence>>{
 val dates=dateLikeRanges(text)
 val cuts=separator.findAll(text).map{it.range}.filterNot{c->dates.any{c.first>=it.first&&c.last<=it.last}}.toList()
 val parts=mutableListOf<IntRange>();var from=0
 for(c in cuts){if(c.first>from)parts.add(from until c.first);from=c.last+1};if(from<text.length)parts.add(from until text.length)
 fun amounts(r:IntRange)=money.filter{it.offset in r}
 val quiet=(dates+money.map{it.offset until it.offset+it.text.length}).fold(text,::blank)
 fun words(r:IntRange)=if(r.isEmpty())"" else tidy(quiet.substring(r))
 fun endsWithAmount(r:IntRange)=amounts(r).lastOrNull()?.let{words(r.first until it.offset).isNotEmpty()&&words(it.offset+it.text.length..r.last).isEmpty()}==true
 // A piece without an amount belongs to a neighbour: "Marks and Spencer", "lunch and coffee 300".
 val joined=mutableListOf<IntRange>();var waiting:Int?=null
 for((i,p) in parts.withIndex()){
  if(amounts(p).isNotEmpty()){joined.add((waiting?:p.first)..p.last);waiting=null;continue}
  if(waiting!=null)continue
  val next=parts.drop(i+1).firstOrNull{amounts(it).isNotEmpty()}
  val forward=joined.isEmpty()||next!=null&&words(p).isNotEmpty()&&(words(next).isEmpty()||endsWithAmount(joined.last())&&endsWithAmount(next))
  if(forward)waiting=p.first else joined[joined.lastIndex]=joined.last().first..p.last
 }
 return joined.flatMap{r->
  val own=amounts(r)
  if(own.size==1)return@flatMap listOf(r to own[0])
  val leads=words(r.first until own[0].offset).isEmpty()
  own.mapIndexed{i,m->
   val start=if(i==0)r.first else if(leads)m.offset else own[i-1].offset+own[i-1].text.length
   val end=if(i==own.lastIndex)r.last else if(leads)own[i+1].offset-1 else m.offset+m.text.length-1
   start..end to m
  }
 }
}
private fun looseDate(part:String,today:LocalDate):LocalDate?{
 if(has("\\blast\\s+night\\b",part))return today.minusDays(1)
 val day=Regex("(?i)$DATE_ONLY").find(part)?.groupValues?.get(1)?.toInt()?:return null
 return (0L..2L).firstNotNullOfOrNull{back->runCatching{today.withDayOfMonth(1).minusMonths(back).withDayOfMonth(day)}.getOrNull()?.takeIf{it<=today}}
}
private fun typedEntries(text:String,money:List<MoneyEvidence>,labels:Map<String,String>,payees:List<String>,today:LocalDate):List<JSONObject>{
 val dates=dateEvidence(text,today);val shared=dates.takeIf{d->d.map{it.date}.distinct().size==1}?.first()
 return splitEntries(text,money).map{(range,amount)->
  val raw=text.substring(range);val date=dates.firstOrNull{it.offset in range}?:shared
  val time=clock.find(raw)?.value?.trim().orEmpty();val at=validatedTransactionTime(raw,time,time)
  val quiet=(dateLikeRanges(text)+(clock.findAll(text)+bareClock.findAll(text)+Regex("(?i)$DATE_ONLY").findAll(text)).map{it.range}+listOf(amount.offset until amount.offset+amount.text.length)).fold(text,::blank).substring(range).replace('\n',' ')
  val moneyIn=isMoneyIn(quiet);val category=typedCategory(quiet,moneyIn,labels)
  entryJson(amount,typedTitle(quiet,category,labels,payees),category,moneyIn,date,at,time,if(date==null)looseDate(raw,today)else null)
   .put("paymentMethod",paymentMethod(raw))
 }
}
private fun entryJson(amount:MoneyEvidence,title:String,category:String,moneyIn:Boolean,date:DateEvidence?,at:String?,time:String,guess:LocalDate?=null)=JSONObject()
 .put("amountIndex",amount.index).put("title",title).put("category",category).put("direction",if(moneyIn)"in" else "out")
 .put("date",date?.date?:guess?.toString()?:JSONObject.NULL).put("dateText",date?.text.orEmpty()).put("dateIndex",date?.index?:-1)
 .put("time",at?:JSONObject.NULL).put("timeText",if(at==null)"" else time).put("paymentMethod","").put("transactionRef","").put("details","")
private fun paymentMethod(text:String):String{
 if(has("\\bcard\\s+(?:bill|payment|due)",text))return ""
 return listOf("UPI","Cash","Card","NEFT","IMPS","RTGS","Bank transfer","Wallet").firstOrNull{validatedPaymentMethod(text,it).isNotEmpty()}.orEmpty()
}
private fun isMoneyIn(part:String):Boolean{
 if(has("\\b(?:(?:paid|sent|gave|transferred|returned)\\s+(?:it\\s+)?(?:me|us)\\b|got\\s+paid|was\\s+paid|borrowed)",part)||has("\\b(?:paid|sent|gave)\\s+back\\s+(?:by|from)\\b",part))return true
 if(has("\\b(?:paid|sent|gave|spent|bought|lent|debited|pay|transferred)\\b",part)||has("\\bsalary\\s+(?:to|for)\\b",part))return false
 if(has("\\b(?:received|credited|earned|sold)\\b",part)||incomeCategories(part).isNotEmpty())return true
 // "got 500 from Ravi" is money in; "got groceries 842" is shopping.
 return spendCategories(part).isEmpty()&&has("\\bgot\\s+(?:back\\b|from\\b|\\s*$)|^\\s*from\\s+\\p{L}|\\bgot\\b.*\\b(?:from|back)\\b",part)
}
private fun typedCategory(part:String,moneyIn:Boolean,labels:Map<String,String>):String{
 val words=labelWords(part)
 labels.keys.firstOrNull{it !in categories&&labelMatch(labels.getValue(it),words)==1.0}?.let{return it}
 val found=if(moneyIn)incomeCategories(part)else spendCategories(part)
 found.firstOrNull{it in labels}?.let{return it}
 labels.keys.firstOrNull{it!="other"&&(it=="people"||(it in moneyInCategories)==moneyIn)&&labelMatch(labels.getValue(it),words)==1.0}?.let{return it}
 val who=named("(?:to|from|by)",part)?:Regex("(?i)\\b(?:paid|sent|gave|lent|transferred)\\s+(.+)").find(part)?.groupValues?.get(1)?.let(::tidy)
 val person=who!=null&&personLikelihood(tidy(who))>0||moneyIn&&personLikelihood(tidy(part))==2
 return if(person&&"people" in labels&&!has("\\b(?:client|customer|company)\\b",part))"people" else if(moneyIn&&"income" in labels&&has("\\b(?:received|credited|earned|sold)\\b",part))"income" else "other"
}
private fun typedTitle(part:String,category:String,labels:Map<String,String>,payees:List<String>):String{
 val rest=part.replace(methodPhrase," ").replace(Regex("(?i)\\bfor\\s+\\d+(?:\\s+(?:people|persons|pax))?\\b")," ").replace(Regex("\\s+")," ")
 val travelling=category=="ride"
 val named=named("(?:at|@)",rest)?:if(travelling)null else named("to",rest)?:named("from",rest)
 val before=rest.replace(Regex("(?i)(?<=\\p{L})\\s+(?:${if(travelling)"to|from|" else ""}for|with|at|because)\\s+.*$"),"")
 val title=(named?.let(::tidyName)?:tidy(before).ifEmpty{tidy(rest)}).take(60).trim()
 if(title.isEmpty())return labels[category].takeIf{category!="other"}.orEmpty()
 return knownPayee(title,payees)?:titleCase(title)
}
private fun tidyName(raw:String)=raw.replace(Regex("(?i)\\s+(?:rs|rupees|only|today|back|this\\s+(?:morning|afternoon|evening)|tonight|last\\s+night)\\b.*$|/-"),"").trim()
/** Use the ledger's spelling, but never turn everyday words like "coffee" into a payee. */
private fun knownPayee(title:String,payees:List<String>):String?{
 val names=payees.filter{nameTokens(it).isNotEmpty()}
 return names.firstOrNull{it.trim().equals(title,true)}?:names.filter{it.trim().length>=3&&!everyday(it)&&phrase(it).containsMatchIn(title)}.maxWithOrNull(compareBy<String>{it.length}.thenByDescending{it})
}
private fun everyday(name:String)=nameTokens(blankSpendWords(name)).isEmpty()

/* Pasted bank messages */
private fun isBankMessage(text:String)=has("\\b(?:a/c|acct|account|avl|vpa|txn|utr|upi\\s*ref|card\\s+(?:no|ending|[x*]+\\d))|[x*]{2,}\\d{3,}",text)&&has("\\b(?:debited|credited|spent|sent|received|withdrawn|paid|refunded|transferred)\\b",text)&&moneyEvidence(text).isNotEmpty()
private fun bankEntry(text:String,labels:Map<String,String>,payees:List<String>,today:LocalDate):JSONObject?{
 if(rejectedTransaction(text))return null
 val marked=moneyEvidence(text).map{it.offset}.toSet()
 val amount=moneyEvidence(text,true).firstOrNull{it.offset in marked&&!balanceEvidence(text,it)}?:return null
 val body=messageWithoutBoilerplate(text).replace(Regex("\\s+")," ")
 // The recipient's "credited" inside an owner's debit alert is still money out.
 val moneyIn=!has("\\b(?:debited|spent|sent|withdrawn|paid)\\b",body)&&has("\\b(?:credited|received|refunded|refund|reversed)\\b",body)
 val own="(?:your\\b|a/c|ac\\b|acct|account|card|hdfc|icici|axis|sbi|kotak|upi\\b|vpa\\b|rs\\b|inr\\b|₹|[x*]{2}|\\d)"
 val stop="(?=\\s+(?:on|via|using|ref|upi|utr|credited|dated|avl|avbl|from|for|thru|info)\\b|\\s*[.;,(]|\\s+\\d|\\s*$)"
 val name=(if(moneyIn)listOf("from","by","at")else listOf("at","to","towards")).firstNotNullOfOrNull{p->Regex("(?i)\\b$p\\s+(?:vpa\\s+)?(?!$own)(\\p{L}[\\p{L}\\p{N}&' *._-]{1,60}?)$stop").find(body)?.groupValues?.get(1)}
  ?:Regex("(?i);\\s*(\\p{L}[\\p{L}\\p{N}&' .-]{1,60}?)\\s+credited\\b").find(body)?.groupValues?.get(1)?.takeUnless{moneyIn}
 val title=name?.trim(' ','.','-','*')?.let{knownPayee(it,payees)?:it}.orEmpty()
 val found=if(moneyIn)incomeCategories(body)else spendCategories("$title ")+spendCategories(body)
 val category=found.firstOrNull{it in labels}?:if(personLikelihood(title)==2&&"people" in labels)"people" else "other"
 val dates=dateEvidence(text,today);val time=clock.find(text)?.value?.trim().orEmpty();val at=validatedTransactionTime(text,time,time)
 return entryJson(amount,title,category,moneyIn,dates.firstOrNull(),at,time).put("paymentMethod",paymentMethod(text)).put("transactionRef",reference(text).orEmpty())
}

/* Questions */
private const val PERIOD="\\b(?:day\\s+before\\s+yesterday|today|tonight|yesterday|this\\s+week|last\\s+week|this\\s+month|last\\s+month|previous\\s+month|this\\s+year|ever|all\\s+time|overall|so\\s+far)\\b"
private const val BIGGEST="\\b(?:biggest|largest|highest|costliest|most)\\b"
private fun readsAsQuestion(text:String,hasMoney:Boolean):Boolean{
 val t=text.trim()
 if(has("^(?:and\\s+|so\\s+|ok\\s+)?how\\s+(?:much|many|often)\\b",t))return true
 val opens=has("^(?:how|what|what's|whats|where|which|when|who|why|did|do|does|have|can|am|is|show|list|count|total|number\\s+of|(?:my\\s+)?(?:biggest|largest|highest|costliest|most\\s+expensive))\\b",t)
 // "250 coffee?" and "Show tickets 500" are payments; only a real question may hide an amount.
 if(hasMoney)return opens&&t.endsWith("?")
 return opens||t.endsWith("?")||has("\\b(?:spent|spending|spend|total|expenses?|payments?|left|remaining)\\b",t)&&has(PERIOD,t)
}
private val askWords=setOf("this","that","last","previous","the","my","me","all","now","date","far","ever","everything","anything","things","stuff","it","total","today","yesterday","tonight","week","month","time","spend","pay","buy","be","have","do","make","payment","payments","expense","expenses","entry","entries","spending","average","budget","date","sure","use","what","which","day")
/** Null when the shape cannot express the question; a confident wrong total is worse than asking again. */
private fun question(text:String,labels:Map<String,String>,payees:List<String>,today:LocalDate):JSONObject?{
 val t=text.trim()
 if(has("^(?:when|who|why)\\b|\\b(?:average|avg|compared?|versus|vs|than|per|smallest|lowest|cheapest|least|which\\s+(?:category|day|week|month))\\b",t))return null
 if(has("\\b(?:last|previous|past)\\s+(?:week|year|quarter|weekend|\\d+|few|two|three|six)\\b|\\b(?:year|quarter|weekend|since|between)\\b|\\b(?:in|during|of|for|since)\\s+(?:jan|feb|mar|apr|may|jun|jul|aug|sep|oct|nov|dec)[a-z]*\\b",t))return null
 if(dateLikeRanges(t).any{!has("^(?:today|yesterday)$",t.substring(it))})return null
 val periods=buildList{
  if(has("\\b(?:today|tonight)\\b",t))add("today");if(has("\\byesterday\\b",t))add("yesterday");if(has("\\bweek\\b",t))add("week")
  if(has("\\b(?:last|previous)\\s+month\\b",t))add("last_month");if(has("\\bthis\\s+month\\b",t))add("month");if(has("\\b(?:ever|all\\s+time|till\\s+(?:date|now)|overall)\\b",t))add("all")
 }
 if(periods.size>1)return null
 val merchant=askedPayee(t,labels,payees);var rest=merchant?.let{(shown,found)->found.replace(t," ")}?:t
 val customs=labels.keys.filter{it !in categories&&labelMatch(labels.getValue(it),labelWords(rest))==1.0}
 val dining=has("\\bfood\\s*(?:&|and)\\s*dining\\b",rest)
 val asked=(customs+(if(has("\\bfoods?\\b",rest)&&!dining)listOf("eat","coffee","groc")else emptyList())+spendCategories(rest,brands=false)+incomeCategories(rest).filter{it!="income"}+labels.keys.filter{it in categories&&it!="other"&&it!="income"&&labelMatch(labels.getValue(it),labelWords(rest))==1.0}).filter{it in labels}.distinct()
 // Asking about a brand that is not in the ledger must not answer for its whole category.
 if(merchant==null&&mentionsBrand(rest))return null
 rest=blankSpendWords(rest)
 labels.filterKeys{it in asked}.values.forEach{label->label.split(Regex("[^\\p{L}\\p{N}]+")).filter{it.length>=3}.forEach{w->rest=Regex("(?i)\\b${Regex.escape(w)}s?\\b").replace(rest," ")}}
 if(Regex("(?i)\\b(?:on|at|to|from|for|with|in)\\s+(?:(?:my|the|a|an|all|of)\\s+)*(\\p{L}{2,})").findAll(rest).any{it.groupValues[1].lowercase(Locale.ROOT) !in askWords&&!has("^(?:on|at|to|from|for|with|in)$",it.groupValues[1])})return null
 val left=has("\\b(?:left|remaining|can\\s+i\\s+(?:still\\s+)?spend|budget)\\b",t)
 val biggest=has(BIGGEST,t);val count=has("\\bhow\\s+(?:many|often)\\b|\\b(?:number\\s+of|count)\\b",t)
 val spends=has("\\b(?:spen[dt]|spending|paid|pay|expenses?|payments?|bought|cost)\\b",t)
 if(!(left||biggest||count||spends||merchant!=null||asked.isNotEmpty()||has("\\b(?:how\\s+much|total|income|earn(?:ed)?|received?)\\b",t)))return null
 val moneyIn=!left&&(asked.isNotEmpty()&&asked.all{it in moneyInCategories}||asked.none{it !in moneyInCategories&&it!="people"}&&has("\\b(?:income|earn(?:ed|ings)?|receiv(?:e|ed)|credited|came\\s+in|come\\s+in|(?:did\\s+i|i)\\s+(?:get|got|make))\\b",t))
 return JSONObject().put("kind","ask").put("metric",if(left)"left" else if(biggest)"biggest" else if(count)"count" else "sum").put("period",if(left)"month" else periods.firstOrNull()?:"month")
  .put("categories",JSONArray(asked)).put("merchant",merchant?.first.orEmpty()).put("direction",if(moneyIn)"in" else "out")
}
/** A payee named in full, or by one distinctive word. Several payees sharing that word are answered together by the word itself. */
private fun askedPayee(text:String,labels:Map<String,String>,payees:List<String>):Pair<String,Regex>?{
 val names=payees.map(String::trim).filter{n->n.length>=3&&!everyday(n)&&nameTokens(n).any{it !in askWords}&&labels.values.none{it.equals(n,true)}}.distinctBy{it.lowercase(Locale.ROOT)}
 names.filter{phrase(it).containsMatchIn(text)}.maxWithOrNull(compareBy<String>{it.length}.thenByDescending{it})?.let{return it to phrase(it)}
 val words=nameTokens(blankSpendWords(text)).filter{it.length>=4&&it !in askWords}.toSet()
 val hit=names.flatMap{n->nameTokens(n).filter{it in words}.map{it to n}}.groupBy({it.first},{it.second}).entries.maxWithOrNull(compareBy<Map.Entry<String,List<String>>>{it.key.length}.thenByDescending{it.key})?:return null
 val owner=hit.value.distinct();val spelled=phrase(hit.key).find(owner.first())?.value?:hit.key
 return (if(owner.size==1)owner.single() else spelled) to phrase(hit.key)
}
