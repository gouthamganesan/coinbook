package dev.goutham.chit

import java.math.BigDecimal
import java.time.*
import java.time.format.DateTimeFormatter
import java.util.Locale

data class MoneyEvidence(val index:Int,val paise:Long,val text:String,val offset:Int)
data class Entry(val id:Long=0,val amount:Long,val title:String,val category:String="other",val direction:String="out",val date:String=LocalDate.now().toString(),val status:String="posted",val sourceId:String?=null,val source:String="",val sender:String="",val note:String="",val occurredAt:Long?=null,val transactionTime:String?=null,val paymentMethod:String="",val transactionRef:String="",val details:String="",val splitId:String?=null,val splitTotal:Long?=null,val splitTitle:String?=null,val splitCategory:String?=null)
/** What left the account. A split part's own amount is only its share of this payment. */
val Entry.paid:Long get()=splitTotal?:amount
/** A waiting payment once the owner has said what it was for. */
internal fun Entry.counted(category:String)=copy(status="posted",category=category)
data class SplitPart(val amount:Long,val title:String,val category:String)
data class Sms(val id:String,val body:String,val sender:String,val timestamp:Long)
val categories=linkedMapOf("eat" to "Food & dining", "groc" to "Groceries", "ride" to "Transport", "fuel" to "Fuel", "park" to "Parking", "rent" to "Rent", "bill" to "Bills", "fun" to "Fun", "shop" to "Shopping", "health" to "Health", "people" to "People", "salary" to "Salary", "refund" to "Refund", "income" to "Income", "other" to "Other")
internal fun amountPaise(s:String):Long?=try { s.replace(",", "").trim().toBigDecimal().multiply(BigDecimal(100)).longValueExact().takeIf{it>0 && it<=100_000_000_000L} } catch(_:Exception){null}
internal fun moneyEvidence(text:String, typed:Boolean=false):List<MoneyEvidence> {
 val regex=if(typed) Regex("(?i)(?:₹|\\bINR\\s*|\\bRs\\.?\\s*)?([0-9][0-9,]*(?:\\.[0-9]{1,2})?)(?![0-9]|\\.[0-9])(?:\\s*(k|lakhs?|lacs?)\\b)?") else Regex("(?i)(?:₹|\\bINR\\.?|\\bRs\\.?)\\s*([0-9][0-9,]*(?:\\.[0-9]{1,2})?)(?![0-9]|\\.[0-9])")
 return regex.findAll(text).mapNotNull { m ->
  val scale=if(typed)when(m.groups[2]?.value?.lowercase()){ "k"->1000;"lakh","lakhs","lac","lacs"->100000;else->1 } else 1
  if(typed && nonMoneyRanges(text).any{m.range.first<=it.last && m.range.last>=it.first})return@mapNotNull null
  val p=amountPaise(m.groupValues[1])?.let{runCatching{Math.multiplyExact(it,scale.toLong())}.getOrNull()} ?: return@mapNotNull null
  MoneyEvidence(0,p,m.value,m.range.first)
 }.mapIndexed{i,m->m.copy(index=i)}.toList()
}
internal fun isOtp(t:String)=Regex("(?i)\\botp\\b|one.time.password|verification code|one.time.pin").containsMatchIn(t)
internal fun rejectedTransaction(t:String)=Regex("(?i)\\b(failed|declined|unsuccessful|rejected)\\b|not debited|will be debited|scheduled (?:on|for)|payment due|minimum due|pay now|pre.approved|apply now|when you apply|win cashback|\\boffer[: ]").containsMatchIn(t)
internal fun balanceEvidence(body:String,e:MoneyEvidence):Boolean {
 val before=body.substring(maxOf(0,e.offset-80),e.offset).lowercase()
 return Regex("(?:avl\\.?|avail(?:able)?|closing|current|total)?\\s*(?:bal(?:ance)?|limit|outstanding|total spend)(?:\\s+in\\s+a/c\\s+[x*0-9]+)?(?:\\s+is)?\\s*[:.=]?\\s*$").containsMatchIn(before)
}
internal fun reference(text:String):String?=Regex("(?i)(?:UPI(?:\\s+Ref)?|UTR|Ref(?:erence)?(?:\\s+No)?)[\\s:#.-]*([0-9]{8,22})").find(text)?.groupValues?.get(1)
internal fun smsKey(body:String,date:Long):String = "sms:"+java.security.MessageDigest.getInstance("SHA-256").digest((body.trim()+":"+(date/60000)).toByteArray()).joinToString(""){"%02x".format(it)}
internal fun isFinancialSms(text:String)=!isOtp(text) && !rejectedTransaction(text) && moneyEvidence(text).isNotEmpty() && Regex("(?i)\\b(debited|credited|spent|paid|received|withdrawn|withdrawal|refunded|transferred|sent|purchase|txn|transaction)\\b").containsMatchIn(text)
internal fun deterministicDate(text:String, fallback:LocalDate):String=resolveEntryDate(text,referenceDate=fallback).date
internal fun inr(paise:Long):String=java.text.NumberFormat.getCurrencyInstance(Locale.forLanguageTag("en-IN")).apply{maximumFractionDigits=if(paise%100==0L)0 else 2}.format(paise/100.0)
internal fun periodStart(period:String,today:LocalDate=LocalDate.now()):LocalDate=when(period){"today"->today;"yesterday"->today.minusDays(1);"week"->today.minusDays(today.dayOfWeek.value-1L);"all"->LocalDate.of(1970,1,1);else->today.withDayOfMonth(1)}

internal fun smsResponseKind(kind:String):String=when(kind.lowercase().replace("-","_")){"entry","transaction"->"entry";"card_bill","card_payment","credit_card_payment"->"card_bill";"in","out","debit","credit","income","expense"->"review";"ignore","hint","none","non_transaction","nonfinancial","non_financial","not_transaction","other"->"ignore";else->"unknown"}
internal fun safeSmsDirection(kind:String,direction:String):String? {if(direction !in listOf("in","out"))return null;val implied=when(kind){"out","debit","expense"->"out";"in","credit","income"->"in";else->null};return direction.takeIf{implied==null||implied==it}}

/** Category IDs are stable; model output may use a display label or common synonym. */
internal fun resolveCategory(value:String, available:Map<String,String> = categories):String {
 val key=value.trim()
 available.keys.firstOrNull{it.equals(key,true)}?.let{return it}
 available.entries.firstOrNull{it.value.equals(key,true)}?.let{return it.key}
 val alias=when(key.lowercase(Locale.ROOT)){"food","dining","coffee","tea","cafe","food & dining","food_and_dining","snacks","snack","restaurant","restaurants","eating_out","eating out"->"eat";"grocery","groceries"->"groc";"transport","transportation","travel"->"ride";"medical","healthcare","pharmacy"->"health";else->"other"}
 return alias.takeIf{it in available}?:"other"
}
/** Use only unambiguous merchant words, never infer a business from a person's name. */
internal fun merchantCategoryHint(title:String):String?=when {
 Regex("(?i)\\b(?:adyar\\s+ananda\\s+bhavan|a2b|sweets?)\\b").containsMatchIn(title)->"eat"
 Regex("(?i)\\b(?:hospitals?|clinics?|pharmac(?:y|ies)|medical\\s+(?:centre|center))\\b").containsMatchIn(title)->"health"
 else->null
}
internal fun categoryForMerchant(value:String,title:String,available:Map<String,String> = categories):String {
 val resolved=resolveCategory(value,available)
 return if(resolved=="other")merchantCategoryHint(title)?.takeIf{it in available}?:resolved else resolved
}
internal fun cleanCategoryName(raw:String):String {
 val name=raw.trim().replace(Regex("\\s+")," ")
 require(name.isNotEmpty()){ "Enter a category name" }
 require(name.length<=40){ "Category names can have up to 40 characters" }
 require(name.none{it.isISOControl()}){ "Category name contains unsupported characters" }
 return name
}
