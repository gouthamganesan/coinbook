package dev.goutham.chit

import java.time.*
import java.util.Locale
import kotlin.math.*

/** Long brands also match when banks glue on a suffix (SWIGGYINSTAMART); short ones and everyday words must stand alone. */
private class SpendWords(val id:String,brands:String,shortBrands:String,words:String){
 val brand=Regex("(?i)\\b(?:(?:$brands)\\w*|(?:$shortBrands)\\b)");val word=Regex("(?i)\\b(?:$words)\\b")
}
private const val COFFEE_BRANDS="blue\\s?tokai|third\\s?wave|starbucks|cafe\\s+coffee\\s+day|chaayos|chai\\s?point|costa\\s+coffee|tim\\s+hortons"
private const val COFFEE_SHORT="ccd|barista|subko|araku"
private const val COFFEE_WORDS="coffees?|latte|cappuccino|espresso|kaapi|chai|teas?|cafe"
private val coffee=Regex("(?i)\\b(?:(?:$COFFEE_BRANDS)\\w*|(?:$COFFEE_SHORT|$COFFEE_WORDS)\\b)")
/** Coffee is part of Food & dining, but people still ask about it by name. */
internal fun asksAboutCoffee(text:String)=Regex("(?i)\\bcoffees?\\b").containsMatchIn(text)
internal fun isCoffee(e:Entry)=e.category=="eat"&&(coffee.containsMatchIn(e.title)||coffee.containsMatchIn(e.details)||e.sourceId.isNullOrBlank()&&coffee.containsMatchIn(e.source)&&moneyEvidence(e.source,true).size<2)
/** Order settles overlaps: "petrol for auto" is fuel, "restaurant bill" is food, "Swiggy Instamart" is groceries. */
private val spendWords=listOf(
 SpendWords("fuel","indian\\s?oil|iocl|bpcl|hpcl|bharat\\s?petroleum|hindustan\\s?petroleum|nayara","hp(?!\\s+(?:laptop|printer|ink|store|world|india|gas)\\b)|shell","petrol|diesel|fuel|petroleum|cng|filling\\s+station"),
 SpendWords("park","park\\s?plus","parkmate","parking|valet"),
 SpendWords("groc","big\\s?basket|bbnow|zepto|blinkit|grofers|(?:swiggy\\s?)?instamart|jio\\s?mart|avenue\\s+supermart|reliance\\s+(?:fresh|smart)|nilgiris|ratnadeep|licious|country\\s+delight|milkbasket|freshtohome|amazon\\s?fresh|metro\\s+(?:cash|wholesale)|star\\s+bazaar","d\\s?mart|aavin|spencers","grocer(?:y|ies)|vegetables?|veggies|fruits?|milk|supermarket|provisions?|kirana|ration|eggs|bread"),
 SpendWords("eat","$COFFEE_BRANDS|swiggy|zomato|eatclub|eatsure|domino|mcdonald|burger\\s?king|pizza\\s?hut|sangeetha|saravana\\s+bhav|murugan\\s+idli|adyar\\s+ananda|haldiram|faasos|behrouz|uber\\s?eats|barbeque\\s+nation","$COFFEE_SHORT|a2b|kfc|subway","$COFFEE_WORDS|lunch|dinner|breakfast|brunch|food|foods|dining|eating\\s+out|snacks?|drinks|biryani|dosas?|idlis?|parotta|restaurants?|sweets?|bakery|bakers|juice|ice\\s?cream|pizza|burgers?|meals?|thali|dhaba|canteen|tiffin"),
 SpendWords("ride","uber(?!\\s?eats)|olacabs|rapido|namma\\s?yatri|irctc|redbus|makemytrip|goibibo|cleartrip|air\\s?india|blusmart|fastag|abhibus|tnstc|ksrtc","ola|ixigo|indigo|yulu|mtc|bmtc|cmrl|dmrc|bmrcl","auto(?![\\s-]?(?:pay|debit|care|parts|mobiles?|renew(?:al)?)\\b)|cabs?|taxi|bus|train|flights?|toll|rickshaw|travel|transport|metro(?!\\s+(?:cash|wholesale|shoes?|shop|brands)\\b)"),
 SpendWords("health","apollo(?!\\s?tyre)|medplus|pharmeasy|netmeds|practo|cult\\s?fit|fortis|kauvery|lenskart|thyrocare","(?:tata\\s?)?1mg","medicines?|medicals?|pharmac(?:y|ies)|chemists?|doctor|hospitals?|clinics?|dentist|dental|diagnostics?|gym"),
 SpendWords("rent","nobroker|nestaway","housing","rent|landlord"),
 SpendWords("fun","netflix|hotstar|spotify|prime\\s?video|amazon\\s?prime|bookmyshow|cinepolis|youtube|sony\\s?liv|playstation","pvr(?:inox)?|inox|zee5","movies?|cinemas?|games?|gaming|concert|theatre|bowling|entertainment"),
 SpendWords("bill","airtel|vodafone|tangedco|tata\\s?(?:power|play|sky)|hathway|act\\s?fibernet|bharat\\s?gas|hp\\s?gas|sun\\s?direct","jio|bsnl|tneb|bescom|msedcl|bses|indane|d2h|lic|vi(?=\\s+(?:recharge|prepaid|postpaid))","electricity|wi-?fi|broadband|internet|recharge|prepaid|postpaid|insurance|emi|maintenance|bills?"),
 SpendWords("shop","amazon|flipkart|myntra|meesho|nykaa|tata\\s?cliq|croma|reliance\\s+(?:digital|trends)|decathlon|shoppers\\s?stop|max\\s+fashion|pantaloons|firstcry|metro\\s+shoes","ajio|ikea|zudio|westside|zara|uniqlo|bata|h&m","shirts?|shoes?|clothes|clothing|dress|jeans|saree|shopping|textiles?|silks|fashions?|electronics|jewell?ers?|books?|laptop|furniture|gifts?"))
private val moneyInWords=listOf("salary" to "salary|payroll|stipend|wages","refund" to "refund(?:s|ed)?|reversal|reversed|cashback|returned","income" to "income|interest|dividends?|bonus|freelance|commission|reimburse(?:d|ment)").map{(id,words)->id to Regex("(?i)\\b(?:$words)\\b")}
internal val moneyInCategories=setOf("salary","refund","income")
/** Category IDs whose Indian merchant names or everyday words occur in [text]; [brands] false keeps only everyday words. */
internal fun spendCategories(text:String,brands:Boolean=true):List<String> = spendWords.filter{it.word.containsMatchIn(text)||brands&&it.brand.containsMatchIn(text)}.map{it.id}
internal fun incomeCategories(text:String):List<String> = moneyInWords.filter{it.second.containsMatchIn(text)}.map{it.first}
internal fun mentionsBrand(text:String)=spendWords.any{it.brand.containsMatchIn(text)}
internal fun blankSpendWords(text:String):String=(spendWords.map{it.word}+moneyInWords.map{it.second}).fold(text){t,r->r.replace(t," ")}

private val nameNoise=setOf("pvt","ltd","limited","private","llp","inc","upi","vpa","payment","payments","paid","purchase","transaction","transactions","uncertain","unknown","transfer","debit","credit","card","cash","from","for","the","via","and","to","at","by","on","of","www","com","in","india","mr","mrs","ms","null","merchant","description","pos","neft","imps","rtgs","bank")
/** Lower-case words without company, channel or placeholder noise. No regex: this runs across the whole ledger. */
internal fun nameTokens(value:String):List<String>{
 val words=mutableListOf<String>();val word=StringBuilder()
 fun flush(){if(word.isNotEmpty()){word.toString().takeIf{it !in nameNoise}?.let(words::add);word.setLength(0)}}
 for(c in value)if(c.isLetterOrDigit())word.append(c.lowercaseChar())else flush()
 flush();return words
}
private val business=Regex("(?i)\\b(?:stores?|traders?|trading|enterprises?|agenc(?:y|ies)|mart|shop|services?|solutions?|pvt|ltd|limited|private|llp|inc|company|industries|technologies|systems|hotels?|school|college|university|trust|foundation|studio|salon|society|association|corporation|motors|hardware|electricals?|bhavan|bhawan|residency|india|cent(?:re|er)|online|bank|club|mall|market|bazaar|outlet|works|infotech|digital|care|stationery|tailors?|opticals?)\\b")
private val personalNames=("kumar raj raja rajan ravi murugan krishna krishnan ramesh suresh ganesh ganesan mahesh dinesh rajesh lakshmi priya divya anand ananda arun vijay ajay sanjay karthik senthil saravanan prakash mohan gopal srinivasan subramanian venkatesh sharma singh gupta patel reddy nair iyer menon khan ahmed mohammed fathima mary john joseph thomas deepak rahul rohit amit anil sunil manoj kavitha meena sita geetha pooja sneha anjali neha aishwarya goutham vignesh naveen praveen ashok balaji hari shankar").split(' ').toSet()
/** 2 = a name with an initial, honorific or familiar given name; 1 = could be a name; 0 = reads as a business or is unusable. */
internal fun personLikelihood(title:String):Int{
 val words=title.trim().split(Regex("[\\s.]+")).filter(String::isNotEmpty)
 if(words.size !in 1..4||words.any{w->w.any{!it.isLetter()&&it!='\''}}||nameTokens(title).isEmpty()||business.containsMatchIn(title)||spendCategories(title).isNotEmpty()||incomeCategories(title).isNotEmpty())return 0
 return if(words.size>1&&words.any{it.length==1}||words.first().lowercase(Locale.ROOT) in setOf("mr","mrs","ms","shri","smt")||words.any{it.lowercase(Locale.ROOT) in personalNames})2 else 1
}

private val vpaPattern=Regex("(?i)(?<![\\w.@-])([a-z0-9][a-z0-9._-]+@[a-z][a-z0-9]+)(?![\\w@-]|\\.[a-z])")
/** UPI addresses of the other party; the owner's own address sits after "from" on a debit and "to" on a credit. */
private fun payeeVpas(entry:Entry):List<String>{
 if('@' !in entry.source)return emptyList()
 val own=Regex("(?i)\\b${if(entry.direction=="in")"to" else "from"}\\s+(?:your\\s+)?(?:(?:upi|vpa)(?:\\s+id)?[\\s:]*)?$")
 return vpaPattern.findAll(entry.source).filterNot{own.containsMatchIn(entry.source.substring(maxOf(0,it.range.first-40),it.range.first))}.map{it.value.lowercase(Locale.ROOT)}.distinct().toList()
}
private val safetyText=Regex("(?is)\\b(?:not\\s+(?:you|u|done|authori[sz]ed|initiated)|if\\s+not|(?:pls|please)?\\s*call\\s+(?:your|us|\\d|1800)|to\\s+(?:report|dispute|block)|sms\\s+block|for\\s+(?:dispute|queries|help)|t&c).*")
private val bankText=Regex("(?i)https?://\\S+|\\bwww\\.\\S+|@\\w+|\\b(?:credit|debit|prepaid|forex|gift)\\s+card(?:\\s+(?:bill|payment))?|\\b(?:avl|avail|available|closing|current|total)\\.?\\s+(?:bal|balance|limit|lmt|outstanding)\\w*|\\bfuel\\s+surcharge(?:\\s+waiver)?|\\bauto[\\s-]?(?:pay|debit)|\\be-?mandate|\\breward\\s+points?|\\b(?:hdfc|icici|axis|sbi|kotak|idfc|yes|indusind|canara|union|indian|federal|rbl|iob|pnb|airtel\\s+payments|jio\\s+payments|state|your|the)\\s+(?:first\\s+)?bank(?:\\s+of\\s+\\w+)?|\\bbank\\s+of\\s+\\w+")
/** The part of a bank message that can say something about the purchase. */
internal fun messageWithoutBoilerplate(body:String):String=body.replace(safetyText," ").replace(bankText," ")

internal class PastEntry(val id:Long,val amount:Double,val category:String,val moneyIn:Boolean,val day:Long,val minute:Int)
private fun epochDay(date:String)=runCatching{LocalDate.parse(date).toEpochDay()}.getOrNull()
private fun minuteOfDay(e:Entry):Int{
 e.transactionTime?.split(':')?.let{p->val h=p[0].toIntOrNull();val m=p.getOrNull(1)?.toIntOrNull();if(h!=null&&m!=null)return h*60+m}
 return e.occurredAt?.let{Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()).toLocalTime().let{t->t.hour*60+t.minute}}?:-1
}
/** Read the ledger once, then ask for chips for every message waiting for review. */
internal class CategoryHistory(history:List<Entry>){
 private class Name(val tokens:List<String>,val title:String){val rows=mutableListOf<PastEntry>()}
 private val rows=mutableListOf<PastEntry>();private val names=HashMap<String,Name>();private val byToken=HashMap<String,MutableSet<Name>>()
 private val vpas=HashMap<String,MutableList<PastEntry>>();private val vpaNames=HashMap<String,MutableSet<String>>()
 init{
  val days=HashMap<String,Long?>();val tokens=HashMap<String,List<String>>()
  for(e in history){
   if(e.status!="posted"||e.category=="other")continue
   val day=days.getOrPut(e.date){epochDay(e.date)}?:continue
   val row=PastEntry(e.id,e.amount.toDouble(),e.category,e.direction=="in",day,minuteOfDay(e));rows.add(row)
   val words=tokens.getOrPut(e.title){nameTokens(e.title)};val key=words.joinToString("")
   if(key.isNotEmpty())names.getOrPut(key){Name(words,e.title).also{n->words.forEach{byToken.getOrPut(it){LinkedHashSet()}.add(n)}}}.rows.add(row)
   for(v in payeeVpas(e)){vpas.getOrPut(v){mutableListOf()}.add(row);vpaNames.getOrPut(v){HashSet()}.add(key)}
  }
 }
 fun samePayee(title:String):List<PastEntry> = names[nameTokens(title).joinToString("")]?.rows.orEmpty()
 /** An address seen with many different names is the owner's or a gateway's, so it identifies nobody. */
 fun sameVpa(entry:Entry):List<PastEntry> = payeeVpas(entry).filter{(vpaNames[it]?.size?:0) in 1..3}.flatMap{vpas[it].orEmpty()}
 fun similarPayee(entry:Entry):List<PastEntry>{
  val title=nameTokens(entry.title)
  // Without a usable title, a payee already in the ledger may still be named in the message.
  if(title.isEmpty()){
   val body=nameTokens(messageWithoutBoilerplate(entry.source)).toSet()
   return body.flatMap{byToken[it].orEmpty()}.distinct().filter{n->n.tokens.any{it.length>=5}&&body.containsAll(n.tokens)}.flatMap{it.rows}
  }
  return title.flatMap{byToken[it].orEmpty()}.distinct().filter{similar(title,entry.title,it)}.flatMap{it.rows}
 }
 /** One name must contain the other: "Sri Krishna Traders" is not "Sri Krishna Sweets". Banks also cut long names short. */
 private fun similar(tokens:List<String>,title:String,other:Name):Boolean{
  val titleShorter=tokens.size<=other.tokens.size;val small=if(titleShorter)tokens else other.tokens;val large=if(titleShorter)other.tokens else tokens
  fun matches(a:String,b:String)=a==b||minOf(a.length,b.length)>=5&&(a.startsWith(b)||b.startsWith(a))
  if(!small.all{s->large.any{matches(s,it)}})return false
  if(small.size>1)return small.any{it.length>=4}
  val only=small.single();if(only.length<4||!matches(only,large.first()))return false
  // "Murugan" may be "Murugan K", never "Murugan Idli Shop".
  return only !in personalNames||personLikelihood(if(titleShorter)other.title else title)>0
 }
 fun habits():List<PastEntry> = rows
}
/** Weak starting guesses for a new ledger: usual rupee amount, then the hours it usually happens. */
private class Usual(val rupees:Double,vararg val hours:Int)
private val usualSpend=linkedMapOf("eat" to Usual(300.0,8,9,12,13,14,19,20,21,22),"ride" to Usual(170.0,8,9,10,17,18,19),"park" to Usual(40.0,11,12,17,18,19),"groc" to Usual(700.0,9,10,18,19,20),"fuel" to Usual(900.0,8,9,18,19),"health" to Usual(500.0,10,11,18,19),"fun" to Usual(650.0,18,19,20,21,22),"bill" to Usual(1000.0,10,11,12),"shop" to Usual(2000.0,14,15,16,17,21),"people" to Usual(1500.0),"rent" to Usual(18000.0,9,10,11))
private val usualIncome=linkedMapOf("refund" to Usual(600.0),"people" to Usual(1200.0),"income" to Usual(6000.0),"salary" to Usual(60000.0))
private fun closeness(a:Double,b:Double)=exp(-abs(ln(maxOf(a,1.0)/maxOf(b,1.0))))
private val labelNoise=setOf("and","the","for","with","other","misc","new","all")
private fun wordForm(w:String)=if(w.length>4&&w.endsWith("ies"))w.dropLast(3)+"y" else if(w.length>3&&w.endsWith("s")&&!w.endsWith("ss"))w.dropLast(1)else w
/** Share of a category label's meaningful words found in [words]. */
internal fun labelMatch(label:String,words:Set<String>):Double{
 val wanted=label.lowercase(Locale.ROOT).split(Regex("[^\\p{L}\\p{N}]+")).filter{it.length>=3&&it !in labelNoise}
 return if(wanted.isEmpty())0.0 else wanted.count{wordForm(it) in words}.toDouble()/wanted.size
}
internal fun labelWords(text:String):Set<String> = text.lowercase(Locale.ROOT).split(Regex("[^\\p{L}\\p{N}]+")).filter(String::isNotEmpty).map(::wordForm).toSet()

/** Most likely category IDs, best first. Each kind of evidence outweighs all weaker kinds together. */
internal fun suggestCategories(entry:Entry,history:List<Entry>,labels:Map<String,String>,limit:Int=4):List<String> = suggestCategories(entry,CategoryHistory(history),labels,limit)
internal fun suggestCategories(entry:Entry,history:CategoryHistory,labels:Map<String,String>,limit:Int=4):List<String>{
 if(labels.isEmpty())return emptyList()
 val moneyIn=entry.direction=="in";val score=HashMap<String,Double>()
 fun fits(id:String)=if(moneyIn)id in moneyInCategories||id=="people" else id !in moneyInCategories
 fun add(id:String,points:Double){if(id!="other"&&id in labels)score[id]=(score[id]?:0.0)+points}
 val today=epochDay(entry.date)?:0L
 fun recency(p:PastEntry)=0.5.pow(maxOf(0L,today-p.day)/90.0)
 fun mine(p:PastEntry)=entry.id>0&&p.id==entry.id
 // (a) Past choices for this payee. A payment never teaches a refund its category, except for people.
 fun learn(past:List<PastEntry>,base:Double){
  val votes=HashMap<String,Double>()
  for(p in past)if(!mine(p)&&p.category in labels&&(p.moneyIn==moneyIn||p.category=="people"))votes[p.category]=(votes[p.category]?:0.0)+recency(p)*(if(p.moneyIn==moneyIn)1.0 else .3)
  val total=votes.values.sum();if(total>0)votes.toSortedMap().forEach{(id,v)->add(id,base*(1+v/total))}
 }
 val exact=history.samePayee(entry.title)
 learn(exact,100000.0);learn(history.sameVpa(entry),20000.0)
 if(exact.none{!mine(it)&&it.moneyIn==moneyIn})learn(history.similarPayee(entry),6000.0)
 // (b) and (c) What the model said and what the words say.
 val title=entry.title.replace(bankText," ");val body=messageWithoutBoilerplate(entry.source)
 val inTitle=if(moneyIn)incomeCategories(title)else spendCategories(title);val inBody=if(moneyIn)incomeCategories(body)else spendCategories(body)
 val person=personLikelihood(entry.title)
 if(entry.category!="other"&&fits(entry.category))add(entry.category,2400.0)
 inTitle.forEachIndexed{i,id->add(id,900.0/(i+1))}
 inBody.forEachIndexed{i,id->add(id,300.0/(i+1))}
 if(moneyIn&&spendCategories(title).isNotEmpty())add("refund",700.0)
 // A bare personal name outranks a model guess that nothing in the message supports.
 if(person==2)add("people",if(entry.category in inBody)1000.0 else 2700.0) else if(person==1)add("people",60.0)
 if(!moneyIn&&person==0&&inTitle.isEmpty()&&Regex("(?i)\\b(?:stores?|traders?|mart|shop|market|bazaar)\\b").containsMatchIn(title)){add("groc",60.0);add("shop",45.0)}
 // (d) Categories the user made.
 val titleWords=labelWords(title);val bodyWords=labelWords(body)
 for((id,label) in labels)if(id !in categories){val t=labelMatch(label,titleWords);val b=labelMatch(label,bodyWords);if(t>0)add(id,600*t)else if(b>0)add(id,250*b)}
 // (e) Similar amounts and hours in this ledger, then plain frequency, then common sense.
 val amount=entry.amount.toDouble();val minute=minuteOfDay(entry);val habits=HashMap<String,Double>();var seen=0
 for(p in history.habits())if(p.moneyIn==moneyIn&&fits(p.category)&&(!moneyIn||p.category in categories)&&!mine(p)){
  seen++;val gap=if(minute<0||p.minute<0)-1 else abs(minute-p.minute).let{minOf(it,1440-it)}
  habits[p.category]=(habits[p.category]?:0.0)+recency(p)*(.05+closeness(amount,p.amount).pow(2)*(if(gap<0).5 else exp(-gap/120.0)))
 }
 val busiest=habits.values.maxOrNull()?:0.0;if(busiest>0)habits.forEach{(id,v)->add(id,100*v/busiest*seen/(seen+8))} // A few rows are not a habit yet.
 for((id,usual) in if(moneyIn)usualIncome else usualSpend)add(id,15*closeness(amount/100,usual.rupees)*(if(minute>=0&&minute/60 in usual.hours)1.6 else 1.0))
 val order=labels.keys.withIndex().associate{it.value to it.index}
 return score.keys.sortedWith(compareByDescending<String>{score.getValue(it)}.thenBy{order.getValue(it)}).take(maxOf(1,limit)).ifEmpty{listOf(if("other" in labels)"other" else labels.keys.first())}
}
