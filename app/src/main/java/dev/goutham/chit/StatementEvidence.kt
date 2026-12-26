package dev.goutham.chit

import org.json.JSONObject
import org.json.JSONArray
import java.time.LocalDate

/** A row identity is a source location, never a Nano amount or output-array ordinal. */
internal data class StatementRow(val index:Int,val text:String,val offset:Int,val amounts:List<MoneyEvidence>,val direction:String?=null)
internal data class GroundedStatementEntry(val entry:Entry,val sourceOffset:Int)
private fun statementCells(line:String):List<String> {
 if('\t' in line)return line.split('\t')
 if(',' !in line)return line.trim().split(Regex(" {2,}"))
 val cells=mutableListOf<String>();val cell=StringBuilder();var quoted=false;var index=0
 while(index<line.length){val char=line[index]
  when{char=='"'&&quoted&&line.getOrNull(index+1)=='"'->{cell.append('"');index++};char=='"'->quoted=!quoted;char==','&&!quoted->{cells.add(cell.toString().trim());cell.clear()};else->cell.append(char)}
  index++
 }
 cells.add(cell.toString().trim());return cells
}
private fun statementHeader(line:String):Boolean = Regex("(?i)\\b(?:date|description|particulars)\\b").containsMatchIn(line)&&Regex("(?i)\\b(?:debit|credit|withdrawal|deposit|amount)\\b").containsMatchIn(line)
private fun columnRole(cell:String):String?=when{
 Regex("(?i)\\b(?:balance|bal)\\b").containsMatchIn(cell)->"balance"
 Regex("(?i)\\b(?:debit|withdrawal)\\b").containsMatchIn(cell)->"out"
 Regex("(?i)\\b(?:credit|deposit)\\b").containsMatchIn(cell)->"in"
 else->null
}
internal fun statementRows(text:String,referenceDate:LocalDate=LocalDate.now()):List<StatementRow>{
 val rows=mutableListOf<StatementRow>();var header:List<String>?=null;var offset=0
 for(raw in text.split('\n')){
  val line=raw.trimEnd();val cells=statementCells(line)
  if(statementHeader(line)){header=cells;offset+=raw.length+1;continue}
  if(line.isBlank()||statementMetadataLine(line)){offset+=raw.length+1;continue}
  val all=moneyEvidence(line,true).filterNot{balanceEvidence(line,it)}
  var eligible=all;var direction:String?=null
  val columns=header
  if(columns!=null){
   val aligned=cells.size==columns.size&&cells.size>=3&&('\t' in line||',' in line||Regex(" {2,}").containsMatchIn(line))
   if(aligned){
    fun columnAt(position:Int):Int {
     var start=0
     for((index,cell) in cells.withIndex()){
      val at=line.indexOf(cell,start);if(at>=0&&position>=at&&position<at+cell.length)return index
      if(at>=0)start=at+cell.length
     }
     return -1
    }
    eligible=all.filterNot{columnRole(columns.getOrNull(columnAt(it.offset)).orEmpty())=="balance"}
    if(eligible.size==1)direction=columnRole(columns.getOrNull(columnAt(eligible.single().offset)).orEmpty()).takeIf{it in listOf("in","out")}
   }
   // Native PDF text omits empty cells. A rightmost Balance header still identifies the
   // rightmost numeric token, even when credit and balance happen to have equal values.
   val rightmostBalance=if(columns.size>=3)columnRole(columns.last())=="balance" else Regex("(?i)\\b(?:balance|bal)(?:\\s+(?:INR|Rs\\.?))?\\s*$").containsMatchIn(columns.joinToString(" "))
   val last=all.lastOrNull()
   if(rightmostBalance&&all.size>=2&&last!=null&&dateEvidence(line,referenceDate).isNotEmpty()&&
    line.substring(last.offset+last.text.length).trim().trim('"').matches(Regex("(?i)(?:CR|DR)?"))){eligible=eligible.filterNot{it.offset==last.offset}}
  }
  if(eligible.isNotEmpty())rows.add(StatementRow(rows.size,line,offset,eligible,direction))
  offset+=raw.length+1
 }
 return rows
}
/** Bind semantic output to a source row; a global/ordinal amountIndex can never cross that row. */
internal fun groundedStatementEntries(text:String,result:JSONObject,labels:Map<String,String>,referenceDate:LocalDate=LocalDate.now()):List<GroundedStatementEntry>{
 val sourceRows=statementRows(text,referenceDate)
 if(sourceRows.isEmpty())return emptyList()
 val output=result.optJSONArray("entries")?:return emptyList()
 val globalMoney=moneyEvidence(text,true)
 val globalDates=dateEvidence(text,referenceDate)
 val commonWords=if(sourceRows.size==1)emptySet() else sourceRows.map{Regex("[a-z]{3,}").findAll(it.text.lowercase()).map{m->m.value}.toSet()}.reduce{a,b->a.intersect(b)}
 val used=mutableSetOf<Int>()
 return buildList{for(index in 0 until output.length()){
  val model=output.optJSONObject(index)?:continue
  val title=model.optString("title").takeUnless{it.equals("null",true)}.orEmpty()
  val boilerplate=setOf("merchant","description","transaction","payment","paid","store","employer","bank","test")
  val titleWords=Regex("[a-z]{3,}").findAll(title.lowercase()).map{it.value}.toSet()-commonWords-boilerplate
  val scores=sourceRows.map{row->row to titleWords.sumOf{word->
   val pattern=Regex("\\b"+Regex.escape(word)+"\\b")
   if(pattern.containsMatchIn(row.text.lowercase()))1.0/sourceRows.count{pattern.containsMatchIn(it.text.lowercase())} else 0.0
  }}
  val best=scores.maxOfOrNull{it.second}?:0.0
  val titleRow=scores.filter{it.second==best&&best>0}.singleOrNull()?.first
  val quotedDate=model.optString("dateText").takeUnless{it.isBlank()||it.equals("null",true)}
   ?:globalDates.firstOrNull{it.index==model.optInt("dateIndex",-1)}?.text
  val datedRow=sourceRows.filter{row->quotedDate!=null&&dateEvidence(row.text,referenceDate).any{it.text.equals(quotedDate,true)}}.singleOrNull()
  val indexedRow=sourceRows.getOrNull(model.optInt("rowIndex",-1))
  val selectedGlobal=globalMoney.firstOrNull{it.index==model.optInt("amountIndex",-1)}
  val amountRow=sourceRows.singleOrNull{row->selectedGlobal!=null&&row.amounts.any{row.offset+it.offset==selectedGlobal.offset}}
  // Two distinct source-grounded semantic anchors disagree: retain no guessed pairing.
  if(titleRow!=null&&datedRow!=null&&titleRow.index!=datedRow.index)continue
  val row=titleRow?:datedRow?:indexedRow?:amountRow?:continue
  if(row.index in used)continue
  val money=if(row.amounts.size==1)row.amounts.single()else{
   // The statement schema declares this ID row-local. Never reinterpret it globally,
   // even if that global ID happens to point at a different amount in the same row.
   row.amounts.firstOrNull{it.index==model.optInt("amountIndex",-1)}?:continue
  }
  val titleIsInRow=titleWords.any{Regex("\\b"+Regex.escape(it)+"\\b").containsMatchIn(row.text.lowercase())}
  val sourceTitle=statementCells(row.text).getOrNull(1)?.takeIf{it.any(Char::isLetter)}
   ?:row.text.replace(Regex("[0-9][0-9,./:-]*")," ").replace(Regex("\\s+")," ").trim()
  val bound=JSONObject(model.toString()).put("amountIndex",money.index)
  if(!titleIsInRow)bound.put("title",sourceTitle.take(100).ifBlank{"Transaction"})
  row.direction?.let{bound.put("direction",it)}
  val rowDate=dateEvidence(row.text,referenceDate).singleOrNull()
  if(rowDate!=null){bound.put("date",rowDate.date).put("dateText",rowDate.text).put("dateIndex",rowDate.index)}
  val converted=groundedEntries(row.text,JSONObject().put("entries",JSONArray().put(bound)),labels,referenceDate).singleOrNull()?:continue
  used.add(row.index)
  add(GroundedStatementEntry(converted.copy(source=row.text),row.offset+money.offset))
 }}
}
