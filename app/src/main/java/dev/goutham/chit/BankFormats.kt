package dev.goutham.chit

import java.time.*
import java.time.format.*
import java.util.Locale

/** Why a card bill never counts: it settles purchases that were counted when they were made. */
internal const val CARD_BILL="Card bill. Purchases on the card are already counted."
private val billPayment=Regex("(?is)\\bpayment\\b.{0,80}\\b(?:received|credited)\\b.{0,60}\\bcard\\b|\\breceived\\s+(?:a\\s+|your\\s+)?payment\\b.{0,80}\\bcard\\b|\\bcredit\\s+card\\s+(?:bill\\s+)?payment\\b.{0,80}\\b(?:received|credited|successful)\\b")
private val cardPurchase=Regex("(?i)\\b(?:spent|purchase|refund\\w*|revers\\w*|cashback|failed|declined|debit\\s+card)\\b|\\bat\\s+[A-Z]")
/** The model may call something a card bill, but the wording has to allow it. */
internal fun couldBeCardBill(body:String)=Regex("(?i)\\bcard").containsMatchIn(body)&&Regex("(?i)\\b(?:payment|paid|bill)\\b").containsMatchIn(body)&&!cardPurchase.containsMatchIn(body)
internal fun isCardBill(body:String)=billPayment.containsMatchIn(body)&&couldBeCardBill(body)

/** What a known bank wording states outright. [hold] marks money that moved without being ordinary spending, [leaveOut] says why it never counts. */
internal data class BankFacts(val amount:Long,val direction:String,val title:String,val date:LocalDate?=null,val time:String?=null,val method:String="",val ref:String="",val category:String="other",val hold:Boolean=false,val leaveOut:String="")

private const val AMT="(?:Rs\\.?|INR|₹)\\s*([0-9][0-9,]*(?:\\.[0-9]{1,2})?)"
private const val HDFC_AC="HDFC\\s+Bank\\s+A/c\\s+[*xX]*[0-9]+"
private fun shape(p:String)=Regex("(?i)^\\s*$p")
private val upiSent=shape("(?:UPI\\s+Mandate:\\s*)?(?:Amt\\s+)?Sent\\s+$AMT\\s+From\\s+$HDFC_AC\\s+To\\s+([^\\n]+?)\\s*(?:\\n\\s*(?:On\\s+)?|\\s+On\\s+)([0-9]{1,2}/[0-9]{1,2}/[0-9]{2,4})\\s+Ref\\s+([0-9]{8,22})\\b")
private val upiReceived=shape("Credit\\s+Alert!\\s*$AMT\\s+credited\\s+to\\s+$HDFC_AC\\s+on\\s+([0-9-]{8,10})\\s+from\\s+(?:VPA\\s+)?(\\S+@\\w+)(?:\\s*\\(UPI\\s+([0-9]{8,22})\\))?")
private val cardSpent=shape("Spent\\s+$AMT\\s+On\\s+HDFC\\s+Bank\\s+(?:Credit\\s+|Debit\\s+)?Card\\s+[xX*]*[0-9]{4}\\s+At\\s+(.+?)\\s+On\\s+([0-9]{4}-[0-9]{2}-[0-9]{2}):([0-9]{2}:[0-9]{2})")
private val cardBill=shape("HDFC\\s+Bank\\s+Cardmember,\\s*Payment\\s+of\\s+$AMT\\s+was\\s+credited\\s+to\\s+your\\s+card\\s+ending\\s+[0-9]{4}\\s+on\\s+([0-9]{1,2}/[A-Z]{3}/[0-9]{4})")
private val cardBillPaid=shape("DEAR\\s+HDFC\\s*BANK\\s+CARDMEMBER,\\s*PAYMENT\\s+OF\\s+$AMT\\s+RECEIVED\\s+TOWARDS\\s+YOUR\\s+CREDIT\\s+CARD\\s+ENDING\\s+WITH\\s+[0-9]{4}\\s+ON\\s+([0-9]{1,2}-[0-9]{1,2}-[0-9]{4})")
private val cardRefund=shape("Alert!\\s*$AMT\\s+refunded\\s+by\\s+(.+?)\\s+on\\s+([0-9]{1,2}/[A-Z]{3}/[0-9]{4})\\s*&\\s*adjusted\\s+against\\s+HDFC\\s+Bank")
private val transferStarted=shape("(RTGS|NEFT|IMPS)\\s+transaction\\s+initiated:?\\s*Of\\s+$AMT\\s+from\\s+your\\s+$HDFC_AC")
private val transferSent=shape("(?:(IMPS|NEFT|RTGS)\\s+)?$AMT\\s+sent\\s+from\\s+$HDFC_AC\\s+on\\s+([0-9-]{8,10})\\s+To\\s+A/c\\s+[xX*]*([0-9]{3,6})\\b(?:\\s+Ref-?\\s*([0-9]{8,22}))?")
private val tollPass=shape("Hi,\\s*annual\\s+pass\\s+issued\\s+on\\s+FASTag\\s+against\\b.*?Amt\\.\\s*paid:\\s*$AMT\\.?\\s*-\\s*IDFC\\s+FIRST\\s+Bank")

private val dayMonthYear=listOf("d/M/uu","d/M/uuuu","d-M-uu","d-M-uuuu","d/MMM/uuuu","uuuu-M-d").map{DateTimeFormatterBuilder().parseCaseInsensitive().appendPattern(it).toFormatter(Locale.ENGLISH).withResolverStyle(ResolverStyle.STRICT)}
private fun statedDate(s:String)=dayMonthYear.firstNotNullOfOrNull{runCatching{LocalDate.parse(s,it)}.getOrNull()}
/** Card networks pad shop names: "..SOME SHOP_". */
private fun shopName(s:String)=s.trim().trim('.','_',' ').replace(Regex("\\s+")," ").take(100)
/** Only registered bank headers. A phone number copying the wording is left to the careful path. */
private fun fromBank(sender:String,code:String)=Regex("(?i)^(?:[A-Z]{2}-)?$code(?:-[STPG])?$").matches(sender.trim())

/** Null unless the whole wording is one we know. Never guesses. */
internal fun readBankMessage(body:String,sender:String):BankFacts?{
 if(isOtp(body)||rejectedTransaction(body))return null
 fun Regex.on(read:(List<String>,Long)->BankFacts?,amountAt:Int=1)=find(body)?.groupValues?.let{g->amountPaise(g[amountAt])?.let{read(g,it)}}
 val facts=when{
  fromBank(sender,"HDFCBK")->
   upiSent.on({g,a->BankFacts(a,"out",g[2].trim(),statedDate(g[3]),method="UPI",ref=g[4])})
   ?:cardSpent.on({g,a->BankFacts(a,"out",shopName(g[2]),statedDate(g[3]),g[4],"Card")})
   ?:upiReceived.on({g,a->BankFacts(a,"in",g[3],statedDate(g[2]),method="UPI",ref=g[4])})
   ?:cardRefund.on({g,a->BankFacts(a,"in",shopName(g[2]),statedDate(g[3]),method="Card",category="refund")})
   ?:cardBillPaid.on({g,a->BankFacts(a,"out","Card bill payment",statedDate(g[2]),category="bill",hold=true,leaveOut=CARD_BILL)})
   ?:cardBill.on({g,a->BankFacts(a,"out","Card bill payment",statedDate(g[2]),category="bill",hold=true,leaveOut=CARD_BILL)})
   ?:transferStarted.on({g,a->BankFacts(a,"out","${g[1].uppercase()} transfer",method=g[1].uppercase(),hold=true)},2)
   ?:transferSent.on({g,a->BankFacts(a,"out","Transfer to account ending ${g[4]}",statedDate(g[3]),method=g[1].uppercase(),ref=g[5],hold=true)},2)
  fromBank(sender,"IDFCFB")->tollPass.on({_,a->BankFacts(a,"out","FASTag annual pass",category="ride",hold=true)})
  else->null
 }
 return facts?.takeIf{it.title.isNotBlank()&&(it.time==null||runCatching{LocalTime.parse(it.time)}.isSuccess)}
}
private fun received(stamp:Long)=Instant.ofEpochMilli(stamp).atZone(ZoneId.systemDefault()).toLocalDate()
/** A stated date must be close to when the message came, or a person confirms it. */
internal fun BankFacts.dateUnclear(stamp:Long)=date!=null&&(date.isAfter(received(stamp).plusDays(1))||date.isBefore(received(stamp).minusDays(10)))
/** Money moved, but a person has to say what it was or when, whatever the payee. */
internal fun BankFacts.needsOwner(s:Sms)=hold||dateUnclear(s.timestamp)||movesOwnMoney(s.body)
internal fun BankFacts.entry(s:Sms)=Entry(amount=amount,title=title,category=category,direction=direction,date=(date?.takeUnless{dateUnclear(s.timestamp)}?:received(s.timestamp)).toString(),status=if(leaveOut.isEmpty())"review" else "excluded",sourceId=s.id,source=s.body,sender=s.sender,note=(if(leaveOut.isEmpty())"" else "$leaveOut ")+"Read from the bank’s message"+if(dateUnclear(s.timestamp))"; confirm date." else "",occurredAt=s.timestamp,transactionTime=time,paymentMethod=method,transactionRef=ref)

/** How the owner last filed this payee, or null when they never did, left it out, or split it. */
internal fun rememberedCategory(e:Entry,history:List<Entry>,labels:Map<String,String>):String?{
 val key=nameTokens(e.title).joinToString("");if(key.length<3)return null
 val last=history.filter{it.id!=e.id&&FILED_TOGETHER !in it.note&&it.direction==e.direction&&(it.status=="posted"||it.status=="excluded"&&!it.note.startsWith("Duplicate of"))&&nameTokens(it.splitTitle?:it.title).joinToString("")==key}
  .maxWithOrNull(compareBy<Entry>{it.date}.thenBy{it.occurredAt?:0L}.thenBy{it.id})?:return null
 return last.category.takeIf{last.status=="posted"&&last.splitId==null&&it in labels}
}
/** A category the shop's own name settles. Ordinary words and people's names are not enough. */
internal fun settledCategory(e:Entry,labels:Map<String,String>):String?=when{
 e.category!="other"->e.category
 e.direction!="out"->null
 else->merchantCategoryHint(e.title)?:spendCategories(e.title).singleOrNull()?.takeIf{mentionsBrand(e.title)}
}?.takeIf{it in labels}
private val notOrdinarySpending=Regex("(?i)withdraw|self.transfer|credit.card.*payment|payment.*credit.card|NEFT|IMPS|RTGS")
internal fun movesOwnMoney(body:String)=notOrdinarySpending.containsMatchIn(body)
