package dev.goutham.chit

import java.time.LocalDate

/** Added when the owner counts a waiting message. Only these entries teach a wording; the model's own guesses never do. */
internal const val CONFIRMED="Confirmed by you"
/** Marks entries filed together to clear Check. They count in totals, but say nothing about the payee or the wording. */
internal const val FILED_TOGETHER="Filed together"
private fun confirmed(e:Entry)=e.status=="posted"&&FILED_TOGETHER !in e.note&&e.splitId==null&&e.sourceId?.startsWith("sms:")==true&&(CONFIRMED in e.note||e.note.startsWith("Nano could not determine"))

private val bankCode=Regex("HDFC|ICICI|SBI|AXIS|KOTAK|IDFC|FED(?:BK|BNK)|YESB|INDUS|INDB|DBS|PNB|BARB|BOB|CNRB|CANB|UNIONB|IOB|KVB|CUB|RBL|AUBANK|IDBI|BOI|SCB|HSBC|CITI|AMEX")
/** The bank behind a registered header such as AD-HDFCBK-S; null for phone numbers, shops and anything else. */
internal fun bankSender(sender:String):String?=Regex("^(?:[A-Z]{2}-)?([A-Z][A-Z0-9]{4,8})(?:-[STPG])?$").find(sender.trim().uppercase())?.groupValues?.get(1)?.takeIf{bankCode.containsMatchIn(it)}

private const val AMOUNT="(?:Rs\\.?|INR\\.?|₹)\\s*([0-9][0-9,]*(?:\\.[0-9]{1,2})?)(?![0-9])"
/** One confirmed message turned into a pattern. Every ordinary word must match; only numbers, addresses, the amount and the payee may differ. */
internal class LearnedFormat private constructor(private val bank:String,private val pattern:Regex,private val amountAt:Int,private val titleAt:Int?,private val example:Entry){
 fun read(body:String,sender:String,referenceDate:LocalDate):BankFacts?{
  if(bankSender(sender)!=bank||!isFinancialSms(body))return null
  val m=pattern.matchEntire(body.trim())?:return null
  val amount=amountPaise(m.groupValues[amountAt])?:return null
  // The amount must also be one the usual evidence rules accept, never a balance or a limit.
  if(moneyEvidence(body).none{it.paise==amount&&!balanceEvidence(body,it)})return null
  val title=if(titleAt==null)example.title else m.groupValues[titleAt].trim().trim('.','_',' ').takeIf{t->t.length>=2&&t.any(Char::isLetter)&&moneyEvidence(t).isEmpty()}?:return null
  val dates=dateEvidence(body,referenceDate).map{it.date}.distinct()
  return BankFacts(amount,example.direction,title,dates.singleOrNull()?.let{runCatching{LocalDate.parse(it)}.getOrNull()},method=example.paymentMethod,hold=dates.size>1)
 }
 companion object{
  private val token=Regex("\\s+|[^\\s]+")
  /** Null when the example can't be generalised safely. */
  fun from(e:Entry):LearnedFormat?{
   val body=e.source.trim();val bank=bankSender(e.sender)?:return null
   if(!isFinancialSms(body)||body.length>1000)return null
   val money=moneyEvidence(body).filterNot{balanceEvidence(body,it)}.filter{it.paise==e.amount}.singleOrNull()?:return null
   val moneyRange=money.offset until money.offset+money.text.length
   // A payee seen exactly once in the message may vary. A renamed one stays part of the wording, so only the same shop matches.
   val at=Regex("(?i)(?<![\\p{L}\\p{N}])"+Regex.escape(e.title.trim())+"(?![\\p{L}\\p{N}])").takeIf{e.title.trim().length>=2}?.findAll(body)?.singleOrNull()?.range?.takeIf{it.last<moneyRange.first||it.first>moneyRange.last}
   val slots=listOfNotNull(moneyRange to AMOUNT,at?.let{it to "[ ._]*([^\\n]{2,60}?)[ ._]*"}).sortedBy{it.first.first}
   val out=StringBuilder();var words=0;var from=0
   fun fixed(part:String)=token.findAll(part).forEach{t->val v=t.value;when{
    v.isBlank()->out.append("\\s+")
    v.any(Char::isDigit)||'@' in v->out.append("\\S+")
    else->{if(v.count(Char::isLetter)>=2)words++;out.append(Regex.escape(v))}
   }}
   for((range,capture) in slots){fixed(body.substring(from,range.first));out.append(capture);from=range.last+1}
   fixed(body.substring(from))
   // Too few fixed words would match almost anything.
   if(words<4)return null
   val amountAt=if(at!=null&&at.first<moneyRange.first)2 else 1
   return LearnedFormat(bank,Regex(out.toString(),RegexOption.IGNORE_CASE),amountAt,at?.let{3-amountAt},e)
  }
 }
}
/** Reads a message the way the owner confirmed an earlier one. Two lessons that disagree teach nothing. */
internal fun readLearned(body:String,sender:String,referenceDate:LocalDate,history:List<Entry>):BankFacts?{
 val bank=bankSender(sender)?:return null
 if(isOtp(body)||rejectedTransaction(body))return null
 val seen=history.asSequence().filter{confirmed(it)&&bankSender(it.sender)==bank}.sortedByDescending{it.occurredAt?:0L}.take(200)
  .mapNotNull{LearnedFormat.from(it)?.read(body,sender,referenceDate)}.take(6).toList()
 val first=seen.firstOrNull()?:return null
 return first.takeIf{seen.all{it.amount==first.amount&&it.direction==first.direction}}
}
