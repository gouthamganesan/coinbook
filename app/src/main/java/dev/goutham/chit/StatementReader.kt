package dev.goutham.chit

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.graphics.pdf.LoadParams
import android.os.Build
import android.os.ParcelFileDescriptor
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.*
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.*
import java.time.LocalDate
import java.util.zip.ZipFile
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.*

data class StatementDocument(val name:String,val text:String,val warnings:List<String> = emptyList())
class StatementPasswordException(message:String="This PDF needs its correct password."):IOException(message)
internal const val STATEMENT_MAX_BYTES=20*1024*1024
internal const val STATEMENT_MAX_CHARS=2_000_000
private const val MAX_PAGES=30
private const val MAX_ROWS=10_000
private const val MAX_COLUMNS=256

/** All source files remain private and are deleted, including on failure or cancellation. */
suspend fun readStatement(context:Context,uri:Uri,password:String="",onProgress:(String)->Unit={}):StatementDocument=withContext(Dispatchers.IO){
 val name=context.contentResolver.query(uri,arrayOf(OpenableColumns.DISPLAY_NAME,OpenableColumns.SIZE),null,null,null)?.use{c->if(c.moveToFirst()){val size=c.getColumnIndex(OpenableColumns.SIZE);if(size>=0&&!c.isNull(size)&&c.getLong(size)>STATEMENT_MAX_BYTES)throw IOException("Choose a file under 20 MB.");c.getString(c.getColumnIndexOrThrow(OpenableColumns.DISPLAY_NAME))}else null}?:"Statement"
 val file=File.createTempFile("chit-statement-",".source",context.cacheDir)
 try{
  onProgress("Opening statement…")
  context.contentResolver.openInputStream(uri)?.use{input->file.outputStream().use{output->copyStatementBytes(input,output)}}?:throw IOException("This file could not be opened. Choose it again.")
  ensureActive()
  val header=file.inputStream().use{input->val bytes=ByteArray(8);val n=input.read(bytes);bytes.copyOf(maxOf(0,n))}
  val ext=name.substringAfterLast('.',"").lowercase()
  val mime=context.contentResolver.getType(uri).orEmpty()
  val warnings=mutableListOf<String>()
  val text=when{
   header.take(4).toByteArray().contentEquals("%PDF".toByteArray())->readPdf(file,password,onProgress,warnings)
   ext=="xlsx"||(header.size>=2&&header[0]==0x50.toByte()&&header[1]==0x4b.toByte())->readXlsx(file)
   ext=="xls"||(header.size>=4&&header.take(4).toByteArray().contentEquals(byteArrayOf(0xd0.toByte(),0xcf.toByte(),0x11,0xe0.toByte())))->readXls(file)
   mime.startsWith("image/")||ext in listOf("png","jpg","jpeg","webp","heic","heif","bmp")->readImage(file,onProgress).also{warnings.add("Read from an image. Check amounts, dates and debit/credit columns before saving.")}
   ext in listOf("csv","txt","tsv")||mime.startsWith("text/")->decodeStatementText(file.readBytes())
   else->throw IOException("Choose a PDF, screenshot, Excel (.xlsx or .xls), CSV or text statement.")
  }
  if(text.isBlank())throw IOException("No readable statement text was found. Try a clearer screenshot or a text-based statement.")
  if(text.length>STATEMENT_MAX_CHARS)throw IOException("This statement is too long. Choose a smaller date range (up to 2 million characters).")
  StatementDocument(name,text,warnings)
 }finally{file.delete()}
}
internal fun copyStatementBytes(input:InputStream,output:OutputStream){val buffer=ByteArray(8192);var total=0;while(true){val n=input.read(buffer);if(n<0)break;total+=n;if(total>STATEMENT_MAX_BYTES)throw IOException("Choose a file under 20 MB.");output.write(buffer,0,n)}}
internal fun decodeStatementText(bytes:ByteArray):String{
 val text=when{bytes.size>=2&&bytes[0]==0xff.toByte()&&bytes[1]==0xfe.toByte()->String(bytes,2,bytes.size-2,Charsets.UTF_16LE);bytes.size>=2&&bytes[0]==0xfe.toByte()&&bytes[1]==0xff.toByte()->String(bytes,2,bytes.size-2,Charsets.UTF_16BE);else->String(bytes,Charsets.UTF_8).removePrefix("\uFEFF")}
 if(text.length>STATEMENT_MAX_CHARS)throw IOException("This statement is too long. Choose a smaller date range (up to 2 million characters).")
 if('\u0000' in text)throw IOException("This text encoding could not be read. Export the statement as UTF-8 CSV or PDF.")
 return text
}
private class StatementText {
 private val out=StringBuilder()
 fun append(text:String){if(out.length+text.length>STATEMENT_MAX_CHARS)throw IOException("This statement is too long. Choose a smaller date range (up to 2 million characters).");out.append(text)}
 override fun toString()=out.toString()
}
internal suspend fun recognizeStatementBitmap(bitmap:Bitmap,onWords:((List<StatementWord>)->Unit)?=null):String {
 val recognizer=TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
 var handedOff=false
 try{
  val result=suspendCancellableCoroutine<com.google.mlkit.vision.text.Text>{continuation->
   val task=recognizer.process(InputImage.fromBitmap(bitmap,0));handedOff=true
   task.addOnSuccessListener{if(continuation.isActive)continuation.resume(it)}.addOnFailureListener{if(continuation.isActive)continuation.resumeWithException(IOException("Text recognition failed. Try a clearer screenshot.",it))}.addOnCompleteListener{recognizer.close();bitmap.recycle()}
  }
  // Word bounds retain empty debit/credit cells; text-block order does not.
  val words=result.textBlocks.flatMap{it.lines}.flatMap{it.elements}.mapNotNull{word->word.boundingBox?.let{box->StatementWord(word.text,box.left.toFloat(),box.top.toFloat(),box.right.toFloat(),box.bottom.toFloat())}}
  onWords?.invoke(words)
  return renderStatementWords(words)
 }finally{if(!handedOff){recognizer.close();bitmap.recycle()}}
}
private suspend fun readImage(file:File,onProgress:(String)->Unit):String {
 onProgress("Reading screenshot on this phone…")
 val info=BitmapFactory.Options().apply{inJustDecodeBounds=true};BitmapFactory.decodeFile(file.path,info)
 if(info.outWidth<=0||info.outHeight<=0)throw IOException("This image could not be decoded. Try PNG or JPEG.")
 val sample=maxOf(1,ceil(maxOf(info.outWidth,info.outHeight)/3000.0).toInt())
 val bitmap=BitmapFactory.decodeFile(file.path,BitmapFactory.Options().apply{inSampleSize=sample})?:throw IOException("This image could not be opened.")
 return recognizeStatementBitmap(bitmap)
}
private suspend fun readPdf(file:File,password:String,onProgress:(String)->Unit,warnings:MutableList<String>):String {
 if(password.isNotEmpty()&&Build.VERSION.SDK_INT<35)throw IOException("Password-protected PDFs need Android 15 or later. Unlock a copy of the PDF and try again.")
 val descriptor=ParcelFileDescriptor.open(file,ParcelFileDescriptor.MODE_READ_ONLY)
 val renderer=try{if(Build.VERSION.SDK_INT>=35)PdfRenderer(descriptor,LoadParams.Builder().setPassword(password).build())else PdfRenderer(descriptor)}catch(e:SecurityException){descriptor.close();throw StatementPasswordException()}catch(e:Exception){descriptor.close();throw IOException("This PDF could not be opened. It may be damaged or password-protected.",e)}
 renderer.use{pdf->
  if(pdf.pageCount>MAX_PAGES)throw IOException("Choose a statement with at most 30 pages.")
  val out=StatementText();var ocr=false
  for(index in 0 until pdf.pageCount){currentCoroutineContext().ensureActive();onProgress("Reading page ${index+1} of ${pdf.pageCount}…")
   pdf.openPage(index).use{page->
    val direct=if(Build.VERSION.SDK_INT>=35)runCatching{
     val pieces=page.textContents
     // Android can return whole paragraphs with multiple bounds. Never claim those
     // are individual cells: use ordinary text unless every piece has usable bounds.
     val bounded=pieces.all{it.bounds.size==1&&!it.text.contains('\n')}
     if(bounded)renderStatementWords(pieces.mapNotNull{piece->piece.bounds.firstOrNull()?.let{box->StatementWord(piece.text,box.left,box.top,box.right,box.bottom)}})
     else unalignedStatementText(pieces.joinToString("\n"){it.text.replace('\t',' ')})
    }.getOrDefault("")else ""
    val tableNeedsGeometry=looksLikeBankTable(direct)&&!hasAlignedBankTableRows(direct)
    val text=if(direct.count{it.isLetterOrDigit()}>=20&&!tableNeedsGeometry)direct else{
     ocr=true;val scale=statementPdfScale(page.width,page.height);val bitmap=Bitmap.createBitmap(maxOf(1,(page.width*scale).toInt()),maxOf(1,(page.height*scale).toInt()),Bitmap.Config.ARGB_8888)
     try{bitmap.eraseColor(Color.WHITE);page.render(bitmap,null,null,PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)}catch(error:Throwable){bitmap.recycle();throw error}
     val recognized=recognizeStatementBitmap(bitmap)
     if(tableNeedsGeometry&&!hasAlignedBankTableRows(recognized)){
      warnings.add("The statement's amount columns could not be aligned. Use the original Excel or CSV export.")
      unalignedStatementText(direct)
     }else recognized
    }
    out.append("\n--- Page ${index+1} ---\n");out.append(text);out.append("\n")
   }
  }
  if(ocr)warnings.add("Some pages were read from images. Check amounts, dates and debit/credit columns before saving.")
  return out.toString()
 }
}

/** No zip entries are extracted. Every XML read is bounded; DTDs and entity declarations are rejected. */
internal fun readXlsx(file:File):String=ZipFile(file).use{zip->
 val entries=mutableListOf<java.util.zip.ZipEntry>();val enumeration=zip.entries();while(enumeration.hasMoreElements()){if(entries.size>=2000)throw IOException("This workbook has too many parts. Export a smaller CSV.");entries.add(enumeration.nextElement())}
 var expanded=0L
 fun xml(path:String,visit:(XmlPullParser)->Unit){val entry=zip.getEntry(path)?:return;if(entry.size>8*1024*1024)throw IOException("This workbook is too large when opened. Export a smaller CSV.")
  val bytes=zip.getInputStream(entry).use{input->val output=ByteArrayOutputStream();val buffer=ByteArray(8192);var size=0;while(true){val n=input.read(buffer);if(n<0)break;size+=n;expanded+=n;if(size>8*1024*1024||expanded>32*1024*1024)throw IOException("This workbook is too large when opened. Export a smaller CSV.");output.write(buffer,0,n)};output.toByteArray()}
  statementXml(bytes,visit)
 }
 val strings=mutableListOf<String>();var shared=StringBuilder();var inString=false;var sharedText=false
 xml("xl/sharedStrings.xml"){p->when{p.eventType==XmlPullParser.START_TAG&&p.name=="si"->{shared=StringBuilder();inString=true};p.eventType==XmlPullParser.END_TAG&&p.name=="si"->{strings.add(shared.toString());inString=false};p.eventType==XmlPullParser.START_TAG&&p.name=="t"->sharedText=true;p.eventType==XmlPullParser.END_TAG&&p.name=="t"->sharedText=false;inString&&sharedText&&(p.eventType==XmlPullParser.TEXT||p.eventType==XmlPullParser.ENTITY_REF)->{shared.append(p.text);if(shared.length>STATEMENT_MAX_CHARS||strings.size>100_000)throw IOException("This workbook has too much text. Export a smaller CSV.")}}}
 val formats=mutableMapOf<Int,String>();val dateStyles=mutableSetOf<Int>();var cellXfs=false;var style=0
 xml("xl/styles.xml"){p->if(p.eventType==XmlPullParser.START_TAG){when(p.name){"numFmt"->formats[p.getAttributeValue(null,"numFmtId")?.toIntOrNull()?:-1]=p.getAttributeValue(null,"formatCode").orEmpty();"cellXfs"->{cellXfs=true;style=0};"xf"->if(cellXfs){val id=p.getAttributeValue(null,"numFmtId")?.toIntOrNull()?:0;if(id in 14..22||id in 45..47||id in 50..58||isStatementDateFormat(formats[id].orEmpty()))dateStyles.add(style);style++}}}else if(p.eventType==XmlPullParser.END_TAG&&p.name=="cellXfs")cellXfs=false}
 var date1904=false;xml("xl/workbook.xml"){p->if(p.eventType==XmlPullParser.START_TAG&&p.name=="workbookPr")date1904=p.getAttributeValue(null,"date1904") in listOf("1","true")}
 val sheets=entries.filter{it.name.matches(Regex("xl/worksheets/[^/]+\\.xml"))}.sortedBy{it.name.substringAfter("sheet").substringBefore('.').toIntOrNull()?:0}
 if(sheets.isEmpty())throw IOException("No readable worksheets were found.")
 if(sheets.size>MAX_PAGES)throw IOException("Choose a workbook with at most 30 sheets.")
 val out=StatementText();var rows=0
 for((index,sheet) in sheets.withIndex()){
  out.append("\n--- Sheet ${index+1} ---\n");val sheetRows=mutableListOf<List<String>>();var sheetChars=0;var sheetWidth=0;var cells=sortedMapOf<Int,String>();var column=0;var nextColumn=0;var type="";var styleIndex=0;var value=StringBuilder();var capture=false
  xml(sheet.name){p->when(p.eventType){XmlPullParser.START_TAG->when(p.name){"row"->{cells=sortedMapOf();nextColumn=0;rows++;if(rows>MAX_ROWS)throw IOException("Choose a workbook with at most 10,000 rows.")};"c"->{column=p.getAttributeValue(null,"r")?.takeIf{it.isNotBlank()}?.let{statementColumn(it)}?:nextColumn;nextColumn=column+1;if(column>=MAX_COLUMNS)throw IOException("Choose a workbook with at most 256 columns.");type=p.getAttributeValue(null,"t").orEmpty();styleIndex=p.getAttributeValue(null,"s")?.toIntOrNull()?:0;value=StringBuilder()};"v","t"->capture=true};XmlPullParser.TEXT,XmlPullParser.ENTITY_REF->if(capture)value.append(p.text);XmlPullParser.END_TAG->when(p.name){"v","t"->capture=false;"c"->{val raw=value.toString();cells[column]=when{type=="s"->strings.getOrNull(raw.toIntOrNull()?:-1)?:throw IOException("This workbook contains a broken text reference.");type=="b"->if(raw=="1")"TRUE" else "FALSE";type=="e"->"[Cell error: $raw]";styleIndex in dateStyles&&raw.toDoubleOrNull()!=null->statementExcelDate(raw.toDouble(),date1904);else->raw}};"row"->{if(cells.isNotEmpty()){val row=(0..cells.lastKey()).map{cells[it].orEmpty()};sheetWidth=maxOf(sheetWidth,row.size);sheetChars+=row.sumOf{it.length}+row.size;if(sheetChars>STATEMENT_MAX_CHARS)throw IOException("This statement is too long. Choose a smaller date range (up to 2 million characters).");sheetRows.add(row)}}}}}
  for(row in sheetRows){out.append((0 until sheetWidth).joinToString("\t"){statementTsvCell(row.getOrNull(it).orEmpty())});out.append("\n")}
 }
 out.toString()
}
internal fun statementXml(bytes:ByteArray,visit:(XmlPullParser)->Unit){
 val parser=XmlPullParserFactory.newInstance().newPullParser();parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES,true);parser.setInput(ByteArrayInputStream(bytes),null)
 while(true){val token=parser.nextToken();if(token==XmlPullParser.END_DOCUMENT)break;if(token==XmlPullParser.DOCDECL)throw IOException("Workbooks containing document declarations are not supported.");if(token==XmlPullParser.ENTITY_REF&&parser.text==null)throw IOException("This workbook contains unsupported XML entities.");visit(parser)}
}
internal fun statementColumn(reference:String):Int {var column=0;for(c in reference.takeWhile{it.isLetter()}){column=column*26+(c.uppercaseChar()-'A'+1);if(column>MAX_COLUMNS)break};return (column-1).coerceAtLeast(0)}
internal fun isStatementDateFormat(format:String)=Regex("[ymdhs]",RegexOption.IGNORE_CASE).containsMatchIn(format.replace(Regex("\"[^\"]*\"|\\\\.|\\[[^]]*]"),""))
internal fun statementExcelDate(serial:Double,date1904:Boolean=false):String{
 if(!serial.isFinite()||serial<0||serial>2_958_465)throw IOException("This workbook contains an invalid date.")
 val whole=floor(serial).toLong();val base=if(date1904)LocalDate.of(1904,1,1)else if(whole<60)LocalDate.of(1899,12,31)else LocalDate.of(1899,12,30)
 val date=base.plusDays(whole);val seconds=((serial-whole)*86400).roundToInt().coerceIn(0,86399)
 return if(seconds==0)date.toString()else "$date ${java.time.LocalTime.ofSecondOfDay(seconds.toLong())}"
}
internal fun readXls(file:File):String{
 val settings=jxl.WorkbookSettings().apply{setSuppressWarnings(true);setEncoding("UTF-8")}
 val workbook=try{jxl.Workbook.getWorkbook(file,settings)}catch(e:Exception){throw IOException("This Excel file could not be read. If protected, unlock it or export CSV.",e)}
 try{if(workbook.numberOfSheets>MAX_PAGES)throw IOException("Choose a workbook with at most 30 sheets.");val out=StatementText();var rows=0
  for(sheet in workbook.sheets){if(sheet.columns>MAX_COLUMNS)throw IOException("Choose a workbook with at most 256 columns.");rows+=sheet.rows;if(rows>MAX_ROWS)throw IOException("Choose a workbook with at most 10,000 rows.");out.append("\n--- ${sheet.name} ---\n");for(r in 0 until sheet.rows){out.append((0 until sheet.columns).joinToString("\t"){c->val cell=sheet.getCell(c,r);statementTsvCell(if(cell is jxl.DateCell)java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss",java.util.Locale.ROOT).apply{timeZone=java.util.TimeZone.getTimeZone("UTC")}.format(cell.date)else cell.contents)});out.append("\n")}}
  return out.toString()
 }finally{workbook.close()}
}

/** RFC-style quoting also applies to TSV: a cell may itself contain tabs or newlines. */
internal fun statementTsvCell(value:String):String = if(value.any{it=='\t'||it=='\n'||it=='\r'||it=='"'}) "\""+value.replace("\"","\"\"")+"\"" else value

internal data class StatementWord(val text:String,val left:Float,val top:Float,val right:Float,val bottom:Float){
 val centerY get()=(top+bottom)/2f
 val centerX get()=(left+right)/2f
 val height get()=bottom-top
}
private data class StatementHeader(val role:String,val left:Float,val right:Float)
private fun statementHeaderRole(text:String):String? {
 val normalized=text.lowercase().replace(Regex("[^a-z]"),"")
 return when {
  normalized.startsWith("withdrawal")||normalized in setOf("debit","debitamount","debitamt")->"Withdrawal Amount"
  normalized.startsWith("deposit")||normalized in setOf("credit","creditamount","creditamt")->"Deposit Amount"
  normalized.contains("balance")||normalized in setOf("closing","opening")->"Balance"
  normalized.startsWith("narration")||normalized in setOf("description","particulars")->"Narration"
  normalized.contains("ref")||normalized.startsWith("chq")||normalized.startsWith("cheque")->"Reference"
  normalized.startsWith("value")->"Value Date"
  normalized in setOf("date","transactiondate","txndate")->"Date"
  else->null
 }
}

/** Only create delimited columns when a full bank-table header establishes them.
 * Unstructured text uses spaces, never compressed tabs that imply missing cells exist.
 */
internal fun renderStatementWords(words:List<StatementWord>):String {
 val rows=mutableListOf<MutableList<StatementWord>>()
 for(word in words.filter{it.text.isNotBlank()}.sortedWith(compareBy<StatementWord>{it.centerY}.thenBy{it.left})){
  val last=rows.lastOrNull();val anchor=last?.firstOrNull()
  if(last!=null&&anchor!=null&&abs(word.centerY-anchor.centerY)<=maxOf(2f,minOf(word.height,anchor.height)*0.5f))last.add(word)else rows.add(mutableListOf(word))
 }
 rows.forEach{it.sortBy{word->word.left}}
 fun plain(row:List<StatementWord>)=row.joinToString(" "){it.text.replace('\t',' ').replace('\n',' ')}
 val pivot=rows.indexOfFirst{row->val roles=row.mapNotNull{statementHeaderRole(it.text)};"Withdrawal Amount" in roles&&"Deposit Amount" in roles}
 if(pivot<0)return unalignedStatementText(rows.joinToString("\n",transform=::plain))
 // Headers sometimes occupy two physical lines; do not absorb a transaction row.
 fun headerOnly(row:List<StatementWord>)=row.all{word->statementHeaderRole(word.text)!=null||word.text.lowercase().replace(Regex("[^a-z]"),"") in setOf("amt","amount","no","number","dt","closing","opening","inr","usd","eur","gbp","aud","cad","sgd","aed","jpy","chf")}
 var first=pivot;while(first>0&&pivot-first<2&&headerOnly(rows[first-1]))first--
 var last=pivot;while(last+1<rows.size&&last-pivot<2&&headerOnly(rows[last+1]))last++
 val headerWords=rows.subList(first,last+1).flatten()
 val raw=headerWords.mapNotNull{word->statementHeaderRole(word.text)?.let{StatementHeader(it,word.left,word.right)}}.sortedBy{it.left}
 // "Value Date" may be two words. Date belongs to that header, not a new column.
 val headers=raw.filterIndexed{index,h->!(h.role=="Date"&&index>0&&raw[index-1].role=="Value Date"&&h.left-raw[index-1].right<maxOf(20f,(h.right-h.left)*1.5f))}.groupBy{it.role}.values.map{group->StatementHeader(group.first().role,group.minOf{it.left},group.maxOf{it.right})}.sortedBy{it.left}
 if(headers.none{it.role=="Date"}||headers.none{it.role=="Narration"}||headers.size<4||headers.zipWithNext().any{(a,b)->a.right>=b.left})return unalignedStatementText(rows.joinToString("\n",transform=::plain))
 val edges=headers.zipWithNext().map{(a,b)->b.left-minOf(5f,(b.left-a.right)/2f)}
 val body=rows.drop(last+1)
 // A paragraph crossing cells is not a reliable table row. Keep its raw text
 // for review without allowing an unrelated footer to invalidate valid rows.
 fun ambiguous(row:List<StatementWord>)=row.any{word->edges.any{edge->word.left<edge-2f&&word.right>edge+2f}}
 return buildString{
  rows.take(first).forEach{append(plain(it));append('\n')}
  // Canonical column names must not erase a currency printed in the source header.
  Regex("(?i)\\b(?:INR|USD|EUR|GBP|AUD|CAD|SGD|AED|JPY|CHF)\\b").findAll(headerWords.joinToString(" "){it.text}).map{it.value.uppercase()}.distinct().forEach{append("Currency: ");append(it);append('\n')}
  append(headers.joinToString("\t"){it.role});append('\n')
  body.forEach{row->
   if(ambiguous(row)){append(plain(row));append('\n');return@forEach}
   val cells=Array(headers.size){mutableListOf<String>()}
   row.forEach{word->val column=edges.indexOfFirst{word.centerX<it}.let{if(it<0)headers.lastIndex else it};cells[column].add(word.text)}
   append(cells.joinToString("\t"){statementTsvCell(it.joinToString(" "))});append('\n')
  }
 }
}

/** Preserve the fact that this is a bank table even when OCR loses column geometry.
 * The importer must stop, not reinterpret a reference number through free-text inference.
 */
private fun looksLikeBankTable(text:String):Boolean =
 Regex("(?i)\\b(?:withdrawals?|debit)\\b").containsMatchIn(text)&&Regex("(?i)\\b(?:deposits?|credit)\\b").containsMatchIn(text)&&
 Regex("(?i)\\b(?:date|narration|description|particulars)\\b").containsMatchIn(text)
private fun unalignedStatementText(text:String):String = if(looksLikeBankTable(text)&&!text.startsWith("Date Withdrawal Deposit\n"))"Date Withdrawal Deposit\n"+text else text
internal fun hasAlignedBankTableRows(text:String):Boolean {
 val lines=text.lineSequence().toList()
 val header=lines.indexOfFirst{line->'\t' in line&&looksLikeBankTable(line)}
 if(header<0)return false
 val width=lines[header].split('\t').size
 val dateStart=Regex("^\\d{1,4}[-/]\\d{1,2}[-/]\\d{1,4}(?:\\s|$)")
 val datedRows=lines.drop(header+1).filter{dateStart.containsMatchIn(it.trim())}
 // One good row must not conceal another paragraph-sized native PDF row.
 // Re-run OCR if any dated row failed alignment, preserving all rows safely.
 return datedRows.isNotEmpty()&&datedRows.all{line->val cells=line.split('\t');cells.size==width&&cells.first().trim().matches(Regex("\\d{1,4}[-/]\\d{1,2}[-/]\\d{1,4}(?:[ T].*)?"))}
}

/** Avoid fractional upsampling of already-large pages: it can distort OCR glyph bounds. */
internal fun statementPdfScale(width:Int,height:Int):Double {
 val edge=maxOf(width,height).coerceAtLeast(1)
 val maximum=2400.0/edge
 return if(maximum<1.0)maximum else minOf(3.0,floor(maximum))
}
