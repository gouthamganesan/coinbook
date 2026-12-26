package dev.goutham.chit

import java.math.BigDecimal
import org.json.JSONObject
import org.json.JSONArray

internal data class StructuredStatementResult(val recognized:Boolean,val entries:List<GroundedStatementEntry>,val warnings:List<String>,val mapping:String="")
private data class TableRecord(val cells:List<String>,val raw:String,val offset:Int)
private data class TableColumns(val headers:List<String>,val date:Int,val narration:Int,val debit:Int,val credit:Int,val balance:Int,val reference:Int,val valueDate:Int)
private data class TableTransaction(val entry:Entry,val offset:Int,val balance:Long?,val section:Int)

/** Parse quoted CSV/TSV records without losing empty cells, embedded newlines or reference zeros. */
private fun tableRecords(text:String):List<TableRecord> {
 val delimiter=if(text.lineSequence().any{'\t' in it})'\t' else ','
 val records=mutableListOf<TableRecord>();val cells=mutableListOf<String>();val cell=StringBuilder()
 var quoted=false;var start=0;var i=0
 fun finish(end:Int){cells.add(cell.toString().trim());records.add(TableRecord(cells.toList(),text.substring(start,end),start));cells.clear();cell.clear()}
 while(i<text.length){val ch=text[i]
  when{
   ch=='"'&&quoted&&text.getOrNull(i+1)=='"'->{cell.append('"');i++}
   ch=='"'&&(quoted||cell.isBlank())->quoted=!quoted
   ch==delimiter&&!quoted->{cells.add(cell.toString().trim());cell.clear()}
   (ch=='\n'||ch=='\r')&&!quoted->{finish(i);if(ch=='\r'&&text.getOrNull(i+1)=='\n')i++;start=i+1}
   else->cell.append(ch)
  };i++
 }
 if(start<text.length)finish(text.length)
 return records
}
private fun headerName(value:String)=value.lowercase().replace(Regex("[^a-z]"),"")
private fun tableColumns(cells:List<String>):TableColumns? {
 val names=cells.map(::headerName)
 fun find(vararg values:String)=names.indexOfFirst{it in values}
 val date=find("date","transactiondate","txndate","trandate","postingdate")
 val narration=find("narration","narrarion","description","transactiondescription","particulars","remarks")
 val debit=names.indexOfFirst{it.matches(Regex("(?:withdrawal|withdrawals|debit)(?:amt|amount)?(?:inr|rs)?"))}
 val credit=names.indexOfFirst{it.matches(Regex("(?:deposit|deposits|credit)(?:amt|amount)?(?:inr|rs)?"))}
 if(date<0||narration<0||debit<0||credit<0)return null
 // Duplicate amount headings do not establish an unambiguous mapping.
 if(names.count{it==names[debit]}>1||names.count{it==names[credit]}>1)return null
 return TableColumns(cells,date,narration,debit,credit,names.indexOfFirst{it in listOf("balance","closingbalance","runningbalance","balanceinr","closingbal")},
 names.indexOfFirst{it in listOf("chqrefno","chequerefno","chequereferenceno","referenceno","reference","refno","transactionid","utr","chqno")},find("valuedt","valuedate"))
}
private fun looksLikeStatementHeader(value:String):Boolean = Regex("(?i)\\bdate\\b").containsMatchIn(value)&&
 Regex("(?i)\\b(?:withdrawal|debit)\\b").containsMatchIn(value)&&Regex("(?i)\\b(?:deposit|credit)\\b").containsMatchIn(value)
/** Whole-cell monetary parsing. Never search narration or reference columns for numbers. */
private fun tableMoney(value:String, signed:Boolean=false):Long? {
 var raw=value.trim().replace("\u00a0","")
 if(raw.isEmpty()||raw in listOf("-","--","—"))return 0L
 raw=raw.replace(Regex("(?i)^(?:INR|Rs\\.?|₹)\\s*"),"").trim()
 var negative=false
 if(signed){if(raw.endsWith(" Dr",true)){negative=true;raw=raw.dropLast(3).trim()};raw=raw.removeSuffix(" Cr").removeSuffix(" CR").trim();if(raw.startsWith('-')){negative=true;raw=raw.drop(1)}}
 if(!Regex("(?:\\d+|\\d{1,3}(?:,\\d{3})+|\\d{1,2}(?:,\\d{2})*,\\d{3})(?:\\.\\d{1,2})?").matches(raw))return null
 val paise=runCatching{BigDecimal(raw.replace(",","")).movePointRight(2).longValueExact()}.getOrNull()?:return null
 return if(negative)-paise else paise
}
private fun tableDate(value:String):String?=dateEvidence(value).singleOrNull()?.takeIf{!it.assumedYear && it.offset==0 &&
 value.substring(it.text.length).trim().let{rest->rest.isEmpty()||Regex("\\d{1,2}:\\d{2}(?::\\d{2})?(?:\\s*[APap][Mm])?").matches(rest)}}?.date

internal fun structuredStatementEntries(text:String,labels:Map<String,String>,schema:JSONObject?=null):StructuredStatementResult {
 val records=tableRecords(text)
 val inferred=schema?.let{validatedTableSchema(records,it)}
 if(schema!=null&&inferred==null)return StructuredStatementResult(false,emptyList(),emptyList())
 var mapping=""
 val warnings=mutableListOf<String>();val transactions=mutableListOf<TableTransaction>()
 var columns:TableColumns?=null;var recognized=false;var section=0;var summary=false
 var summaryHeaders:List<String>?=null
 val summaries=mutableMapOf<Int,MutableMap<String,Long>>()
 val opening=mutableMapOf<Int,Long>();var lastWasTransaction=false
 fun warn(row:Int,reason:String){warnings.add("Row $row: $reason")}
 val foreign=Regex("(?i)\\bcurrency\\s*[:=]?\\s*(USD|EUR|GBP|AUD|CAD|SGD|AED|JPY)\\b").containsMatchIn(text)
 for((ordinal,record) in records.withIndex()){
  val raw=record.raw;val cells=record.cells
  if(raw.isBlank()||cells.all{it.isBlank()||it.matches(Regex("[*.=_—-]+"))})continue
  if(Regex("(?i)^---.*(?:sheet|worksheet).*(?:---)$").matches(raw.trim())){columns=null;section++;summary=false;lastWasTransaction=false;continue}
  val detected=tableColumns(cells)?:inferred?.second?.takeIf{cells==it.headers}
  if(detected!=null){if(columns!=null&&columns!=detected){section++;lastWasTransaction=false};columns=detected;recognized=true;summary=false;mapping="${detected.headers[detected.debit]} → Expense · ${detected.headers[detected.credit]} → Income · ${detected.headers[detected.date]} → Date";continue}
  if(looksLikeStatementHeader(raw)&&cells.size<4){recognized=true;columns=null;lastWasTransaction=false;warn(ordinal+1,"The amount columns could not be aligned. Use the original Excel or CSV export.");continue}
  if(Regex("(?i)^\\s*statement\\s+summary").containsMatchIn(raw)){summary=true;lastWasTransaction=false;continue}
  if(summary){
   val roles=cells.map(::headerName)
   val summaryRoles=setOf("openingbalance","debits","credits","closingbal","closingbalance","drcount","crcount")
   if(roles.count{it in summaryRoles}>=2)summaryHeaders=roles
   else summaryHeaders?.let{headers->
    if(cells.size==headers.size){
     headers.forEachIndexed{i,role->if(role in summaryRoles&&cells[i].isNotBlank()){
      val value=if(role.endsWith("count"))cells[i].replace(",","").toLongOrNull() else tableMoney(cells[i],true)
      if(value!=null){summaries.getOrPut(section){mutableMapOf()}[role]=value;if(role=="openingbalance")opening[section]=value}
     }}
     summaryHeaders=null
    }
   }
   continue
  }
  val c=columns?:continue
  if(raw.trim().startsWith("---")||Regex("(?i)^\\s*page\\s*(?:no[.:]*)?\\s*\\d+").containsMatchIn(raw))continue
  if(foreign){continue}
  if(cells.size!=c.headers.size){
   if(dateEvidence(raw).isNotEmpty())warn(ordinal+1,"Columns are incomplete; this row was left out. Use the original Excel or CSV export.")
   lastWasTransaction=false;continue
  }
  fun cell(index:Int)=cells.getOrNull(index).orEmpty()
  val narration=cell(c.narration)
  val debit=tableMoney(cell(c.debit));val credit=tableMoney(cell(c.credit))
  val balance=if(c.balance>=0&&cell(c.balance).isNotBlank())tableMoney(cell(c.balance),true) else null
  val dateText=cell(c.date)
  if(Regex("(?i)^(?:opening\\s*(?:balance|bal)|brought\\s+forward|b/f)").containsMatchIn(narration)){
   if(balance!=null)opening[section]=balance;lastWasTransaction=false;continue
  }
  if(Regex("(?i)^(?:closing\\s*(?:balance|bal)|total(?:s)?|carried\\s+forward|c/f)\\b").containsMatchIn(narration)){lastWasTransaction=false;continue}
  if(dateText.isBlank()&&debit==0L&&credit==0L){
   // A physically wrapped narration belongs to the preceding row only when all other fields are blank.
   val continuation=cells.withIndex().all{(i,v)->i==c.narration||v.isBlank()}
   if(continuation&&narration.isNotBlank()&&lastWasTransaction&&transactions.lastOrNull()?.section==section){
    val previous=transactions.removeAt(transactions.lastIndex);val details=previous.entry.details+"\n"+narration
    transactions.add(previous.copy(entry=previous.entry.copy(title=details.replace('\n',' ').take(100),details=details,source=previous.entry.source+"\n"+raw,category=categoryForMerchant("other",details,labels))))
   }else if(narration.isNotBlank())warn(ordinal+1,"An incomplete narration row could not be attached to a transaction.")
   continue
  }
  val date=tableDate(dateText)
  if(date==null){warn(ordinal+1,"Transaction date is missing or invalid; this row was left out.");lastWasTransaction=false;continue}
  if(listOf(cell(c.debit),cell(c.credit)).any{it.matches(Regex("[xX*]+"))}){
   warn(ordinal+1,"Amount cells are redacted; this row was left out. Choose the original statement to import it.");lastWasTransaction=false;continue
  }
  if(debit==null||credit==null||(debit>0&&credit>0)){
   warn(ordinal+1,"Withdrawal/deposit amounts are ambiguous; this row was left out.");lastWasTransaction=false;continue
  }
  if(debit==0L&&credit==0L){lastWasTransaction=false;continue}
  if(c.balance>=0&&cell(c.balance).isNotBlank()&&balance==null)warn(ordinal+1,"The running balance could not be read; check this row against the statement.")
  val direction=if(debit>0)"out" else "in";val amount=if(debit>0)debit else credit
  val valueDate=cell(c.valueDate);val reference=cell(c.reference).takeUnless{it.matches(Regex("0+|[-—]+"))}.orEmpty()
  val source=c.headers.zip(cells).joinToString("\n"){(h,v)->"$h: $v"}
  val time=Regex("\\b\\d{1,2}:\\d{2}(?::\\d{2})?(?:\\s*[APap][Mm])?\\b").find(dateText)?.value?.let{validatedTransactionTime(dateText,it)}
  val method=listOf("UPI","NEFT","IMPS","RTGS","Card","Cash","Bank transfer","Wallet").firstNotNullOfOrNull{validatedPaymentMethod(narration,it).takeIf(String::isNotBlank)}.orEmpty()
  val note="Amount and ${if(direction=="out")"expense" else "income"} from ${c.headers[if(direction=="out")c.debit else c.credit]} column · Date from ${c.headers[c.date]} column"+
   if(valueDate.isNotBlank())" · Value date: $valueDate" else ""
  val entry=Entry(amount=amount,title=narration.replace('\n',' ').take(100).ifBlank{"Bank transaction"},category=categoryForMerchant("other",narration,labels),direction=direction,date=date,status="review",source=source,note=note+(if(inferred!=null)" · Check column mapping" else ""),transactionTime=time,paymentMethod=method,transactionRef=reference,details=narration)
  transactions.add(TableTransaction(entry,record.offset,balance,section));lastWasTransaction=true
 }
 if(recognized&&foreign)return StructuredStatementResult(true,emptyList(),listOf("This statement declares a foreign currency. Only INR statements can be imported."))
 // Check using statement order, including reverse-chronological exports. No balance becomes an amount.
 val suspect=mutableSetOf<Int>()
 for(group in transactions.indices.groupBy{transactions[it].section}.values){
  val first=transactions[group.first()];val last=transactions[group.last()]
  val descending=first.entry.date>last.entry.date
  val ordered=if(descending)group.reversed()else group
  var previous=opening[first.section]
  for(index in ordered){val row=transactions[index];val signed=if(row.entry.direction=="in")row.entry.amount else -row.entry.amount
   if(previous!=null&&row.balance!=null&&runCatching{Math.addExact(previous,signed)}.getOrNull()!=row.balance){suspect.add(index)}
   previous=row.balance
  }
 }
 if(suspect.isNotEmpty())warnings.add("${suspect.size} ${if(suspect.size==1)"entry does" else "entries do"} not match the running balance. These start unselected; compare them with the statement.")
 val summaryMismatch=mutableSetOf<Int>()
 for((group,values) in summaries){
  val rows=transactions.filter{it.section==group}
  val out=rows.filter{it.entry.direction=="out"};val incoming=rows.filter{it.entry.direction=="in"}
  fun total(list:List<TableTransaction>)=list.fold(BigDecimal.ZERO){sum,row->sum+BigDecimal.valueOf(row.entry.amount)}
  val mismatch=values["debits"]?.let{total(out)!=BigDecimal.valueOf(it)}==true ||
   values["credits"]?.let{total(incoming)!=BigDecimal.valueOf(it)}==true ||
   values["drcount"]?.let{it!=out.size.toLong()}==true || values["crcount"]?.let{it!=incoming.size.toLong()}==true
  if(mismatch){summaryMismatch.add(group);warnings.add("Statement totals or transaction counts do not match the detected entries. Check for missing rows before selecting entries.")}
 }
 val entries=transactions.mapIndexed{index,row->
  val note=row.entry.note+(if(index in suspect)" · Balance check failed"else "")+(if(row.section in summaryMismatch)" · Statement totals differ"else "")
  GroundedStatementEntry(row.entry.copy(note=note),row.offset)
 }
 val compactWarnings=warnings.distinct().groupBy{it.replace(Regex("^Row \\d+: "),"")}.map{(reason,instances)->if(instances.size>1)"${instances.size} rows: $reason" else instances.single()}
 return StructuredStatementResult(recognized,entries,compactWarnings,mapping)
}

/** Only propose a schema for actual delimited tables. Free-form messages retain their separate path. */
internal fun statementSchemaSample(text:String):String? {
 val records=tableRecords(text)
 val header=records.take(60).indexOfFirst{record->record.cells.size>=4&&record.cells.count{it.any(Char::isLetter)}>=3}
 if(header<0)return null
 val rows=records.drop(header+1).take(8).filter{it.cells.size==records[header].cells.size}
 if(rows.isEmpty())return null
 return JSONObject().put("headerRow",header).put("columns",JSONArray(records[header].cells.map{it.take(100)}))
  .put("sampleRows",JSONArray(rows.take(4).map{JSONArray(it.cells.map{cell->cell.take(140)})})).toString().takeIf{it.length<=6500}
}
private fun validatedTableSchema(records:List<TableRecord>,schema:JSONObject):Pair<Int,TableColumns>? {
 // This is a data-only schema. No generated code, regexes, calculations or instructions are executed.
 val headerRow=schema.optInt("headerRow",-1);val header=records.getOrNull(headerRow)?.cells?:return null
 if(header.size !in 4..256)return null
 fun index(key:String,required:Boolean=false):Int? {
  val raw=schema.opt(key)
  if(raw==null||raw==JSONObject.NULL)return if(required)null else -1
  if(raw !is Number||raw.toDouble()!=raw.toInt().toDouble())return null
  return raw.toInt().takeIf{it in header.indices||(!required&&it == -1)}
 }
 val date=index("dateColumn",true)?:return null;val narration=index("narrationColumn",true)?:return null
 val debit=index("withdrawalColumn",true)?:return null;val credit=index("depositColumn",true)?:return null
 val balance=index("balanceColumn")?:return null;val ref=index("referenceColumn")?:return null;val valueDate=index("valueDateColumn")?:return null
 val chosen=listOf(date,narration,debit,credit,balance,ref,valueDate).filter{it>=0}
 if(chosen.distinct().size!=chosen.size)return null
 val moneyHeader=Regex("(?i)(amount|amt|debit|credit|withdraw|deposit|payment|receipt|paid|received|money|\\bdr\\b|\\bcr\\b|outflow|inflow)")
 val forbidden=Regex("(?i)(balance|reference|narration|description|particular|chq|cheque|ref\\b|number|identifier|date|\\bid\\b|\\bno\\b)")
 if(listOf(debit,credit).any{!moneyHeader.containsMatchIn(header[it])||forbidden.containsMatchIn(header[it])})return null
 if(Regex("(?i)(credit|deposit|receipt|received|inflow|\\bcr\\b)").containsMatchIn(header[debit])||Regex("(?i)(debit|withdraw|payment|paid|outflow|\\bdr\\b)").containsMatchIn(header[credit]))return null
 if(!Regex("(?i)(date|posted|booking|booked|txn|tran)").containsMatchIn(header[date]))return null
 val samples=records.drop(headerRow+1).take(12).filter{it.cells.size==header.size&&tableDate(it.cells[date])!=null}
 if(samples.isEmpty())return null
 if(samples.none{r->val d=tableMoney(r.cells[debit]);val c=tableMoney(r.cells[credit]);d!=null&&c!=null&&((d>0&&c==0L)||(c>0&&d==0L))})return null
 return headerRow to TableColumns(header,date,narration,debit,credit,balance,ref,valueDate)
}
