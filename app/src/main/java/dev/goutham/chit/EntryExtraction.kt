package dev.goutham.chit

import org.json.JSONObject
import java.time.LocalDate

/** Shared source-grounding boundary for typed entries and statement batches. */
internal fun groundedEntries(text:String,result:JSONObject,labels:Map<String,String>,referenceDate:LocalDate=LocalDate.now()):List<Entry>{
 val evidence=moneyEvidence(text,true);val used=mutableSetOf<Int>();val rows=result.optJSONArray("entries")?:return emptyList()
 return buildList{
  for(i in 0 until rows.length()){
   val o=rows.optJSONObject(i)?:continue
   val index=o.optInt("amountIndex",-1)
   val money=evidence.firstOrNull{it.index==index}?:continue
   if(index in used||balanceEvidence(text,money))continue
   if(o.optString("direction") !in listOf("in","out"))continue
   used.add(index)
   val lineStart=text.lastIndexOf('\n',money.offset).let{if(it<0)0 else it+1}
   val lineEnd=text.indexOf('\n',money.offset).let{if(it<0)text.length else it}
   val row=text.substring(lineStart,lineEnd)
   val rowHasDate=dateEvidence(row,referenceDate).isNotEmpty()
   val scope=if(rowHasDate&&text.contains('\n'))row else text
   val optionalScope=if(text.contains('\n'))row else text
   val dateText=o.optString("dateText").ifBlank{dateEvidence(text,referenceDate).firstOrNull{it.index==o.optInt("dateIndex",-1)}?.text.orEmpty()}
   val title=o.optString("title").take(100).takeUnless{it.equals("null",true)}.orEmpty().ifBlank{"Transaction"}
   val day=resolveEntryDate(scope,o.optString("date"),dateText,if(scope==text)o.optInt("dateIndex",-1)else -1,referenceDate)
   add(Entry(amount=money.paise,title=title,category=categoryForMerchant(o.optString("category"),title,labels),direction=o.optString("direction"),date=day.date,source=text,
    note=listOf("Amount from source text",day.note).joinToString(" · "),
    transactionTime=validatedTransactionTime(optionalScope,o.optString("time"),o.optString("timeText")),
    paymentMethod=validatedPaymentMethod(optionalScope,o.optString("paymentMethod")),transactionRef=validatedTransactionReference(optionalScope,o.optString("transactionRef")),details=validatedDetails(optionalScope,o.optString("details"))))
  }
 }
}
