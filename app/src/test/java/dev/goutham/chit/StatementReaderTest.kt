package dev.goutham.chit

import org.junit.Assert.*
import org.junit.Test
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.*
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[35])
class StatementReaderTest {
 @get:Rule val folder=TemporaryFolder()
 private fun xlsx(parts:Map<String,String>):File {val file=folder.newFile();ZipOutputStream(file.outputStream()).use{zip->for((name,text) in parts){zip.putNextEntry(ZipEntry(name));zip.write(text.toByteArray());zip.closeEntry()}};return file}
 @Test fun readsSharedStringsInlineTextSparseColumnsAndDateStyles(){
  val file=xlsx(mapOf("xl/sharedStrings.xml" to """<sst><si><t>Debit &amp; credit</t></si><si><r><t>Blue </t></r><r><t>Tokai</t></r></si></sst>""","xl/styles.xml" to """<styleSheet><cellXfs><xf numFmtId="0"/><xf numFmtId="14"/></cellXfs></styleSheet>""","xl/worksheets/sheet1.xml" to """<worksheet><sheetData><row r="1"><c r="A1" t="s"><v>0</v></c><c r="C1" t="inlineStr"><is><t>Balance</t></is></c></row><row r="2"><c r="A2" s="1"><v>45292</v></c><c r="B2" t="s"><v>1</v></c><c r="C2"><v>250.50</v></c></row></sheetData></worksheet>"""))
  val text=readXlsx(file)
  assertTrue(text.contains("Debit & credit\t\tBalance"));assertTrue(text.contains("2024-01-01\tBlue Tokai\t250.50"))
 }
 @Test fun honors1904DateSystemAndCustomDateFormats(){
  val file=xlsx(mapOf("xl/workbook.xml" to """<workbook><workbookPr date1904="1"/></workbook>""","xl/styles.xml" to """<styleSheet><numFmts><numFmt numFmtId="165" formatCode="dd/mm/yyyy"/></numFmts><cellXfs><xf numFmtId="165"/></cellXfs></styleSheet>""","xl/worksheets/sheet1.xml" to """<worksheet><sheetData><row><c r="A1" s="0"><v>1.5</v></c></row></sheetData></worksheet>"""))
  assertTrue(readXlsx(file).contains("1904-01-02 12:00"))
 }
 @Test fun rejectsDtdInsteadOfResolvingExternalEntities(){
  val file=xlsx(mapOf("xl/worksheets/sheet1.xml" to """<!DOCTYPE worksheet [<!ENTITY secret SYSTEM "file:///etc/passwd">]><worksheet><sheetData><row><c r="A1" t="inlineStr"><is><t>&secret;</t></is></c></row></sheetData></worksheet>"""))
  assertThrows(IOException::class.java){readXlsx(file)}
 }
 @Test fun rejectsOversizedExpandedXml(){
  val file=xlsx(mapOf("xl/worksheets/sheet1.xml" to " ".repeat(8*1024*1024+1)))
  assertThrows(IOException::class.java){readXlsx(file)}
 }
 @Test fun rejectsOverlongOutputWithoutSilentTruncation(){
  val file=xlsx(mapOf("xl/worksheets/sheet1.xml" to "<worksheet><sheetData><row><c r=\"A1\" t=\"inlineStr\"><is><t>${"a".repeat(STATEMENT_MAX_CHARS+1)}</t></is></c></row></sheetData></worksheet>"))
  assertThrows(IOException::class.java){readXlsx(file)}
 }
 @Test fun rejectsTooManyColumns(){
  val file=xlsx(mapOf("xl/worksheets/sheet1.xml" to """<worksheet><sheetData><row><c r="IW1"><v>1</v></c></row></sheetData></worksheet>"""))
  assertThrows(IOException::class.java){readXlsx(file)}
 }
 @Test fun decodesCommonCsvEncodingsAndPreservesColumns(){
  val source="Date,Debit,Credit\n2026-11-10,250.50,"
  assertEquals(source,decodeStatementText(source.toByteArray()))
  assertEquals(source,decodeStatementText(byteArrayOf(0xff.toByte(),0xfe.toByte())+source.toByteArray(Charsets.UTF_16LE)))
 }
 @Test fun boundsUnknownLengthProvidersDuringCopy(){
  val input=object:InputStream(){var remaining=STATEMENT_MAX_BYTES+1;override fun read():Int=if(remaining-->0)1 else -1;override fun read(b:ByteArray,off:Int,len:Int):Int{if(remaining==0)return -1;val n=minOf(len,remaining);remaining-=n;return n}}
  val sink=object:OutputStream(){override fun write(b:Int){};override fun write(b:ByteArray,off:Int,len:Int){}}
  assertThrows(IOException::class.java){copyStatementBytes(input,sink)}
 }
 @Test fun readsRealLegacyXlsRows(){
  val file=folder.newFile("statement.xls");val workbook=jxl.Workbook.createWorkbook(file)
  try{val sheet=workbook.createSheet("Transactions",0);sheet.addCell(jxl.write.Label(0,0,"Date"));sheet.addCell(jxl.write.Label(1,0,"Debit"));sheet.addCell(jxl.write.Label(0,1,"2026-11-10"));sheet.addCell(jxl.write.Number(1,1,250.5));workbook.write()}finally{workbook.close()}
  val text=readXls(file);assertTrue(text.contains("Date\tDebit"));assertTrue(text.contains("2026-11-10\t250.5"))
 }
 @Test fun excelEpochAndTimeRemainDeterministic(){
  assertEquals("1900-01-01",statementExcelDate(1.0));assertEquals("1900-03-01",statementExcelDate(61.0));assertEquals("1904-01-01",statementExcelDate(0.0,true));assertTrue(isStatementDateFormat("dd/mm/yyyy"));assertFalse(isStatementDateFormat("#,##0.00 \"rupees\""));assertEquals(255,statementColumn("IV20"))
 }

 @Test fun quotesSpreadsheetNarrationAndPreservesEmptyWithdrawalOrDeposit(){
  val file=xlsx(mapOf("xl/worksheets/sheet1.xml" to """<worksheet><sheetData>
   <row><c r="A1" t="inlineStr"><is><t>Date</t></is></c><c r="B1" t="inlineStr"><is><t>Narration</t></is></c><c r="C1" t="inlineStr"><is><t>Withdrawal Amount</t></is></c><c r="D1" t="inlineStr"><is><t>Deposit Amount</t></is></c><c r="E1" t="inlineStr"><is><t>Balance</t></is></c></row>
   <row><c r="A2" t="inlineStr"><is><t>2026-11-10</t></is></c><c r="B2" t="inlineStr"><is><t>UPI 987654321&#9;Cafe&#10;"Lunch"</t></is></c><c r="C2"><v>250.50</v></c><c r="E2"><v>749.50</v></c></row>
   <row><c r="A3" t="inlineStr"><is><t>2026-11-11</t></is></c><c r="B3" t="inlineStr"><is><t>Salary 7654321</t></is></c><c r="D3"><v>1000</v></c><c r="E3"><v>1749.50</v></c></row>
  </sheetData></worksheet>"""))
  val text=readXlsx(file)
  assertTrue(text.contains("2026-11-10\t\"UPI 987654321\tCafe\n\"\"Lunch\"\"\"\t250.50\t\t749.50"))
  assertTrue(text.contains("2026-11-11\tSalary 7654321\t\t1000\t1749.50"))
  val parsed=structuredStatementEntries(text,emptyMap())
  assertTrue(parsed.recognized);assertEquals(listOf(25050L,100000L),parsed.entries.map{it.entry.amount})
  assertEquals(listOf("out","in"),parsed.entries.map{it.entry.direction})
  assertEquals("UPI 987654321\tCafe\n\"Lunch\"",parsed.entries.first().entry.details)

 }
 @Test fun legacyXlsQuotesNarrationAndRetainsBlankAmountCells(){
  val file=folder.newFile("columns.xls");val workbook=jxl.Workbook.createWorkbook(file)
  try{val sheet=workbook.createSheet("Transactions",0);listOf("Date","Narration","Withdrawal Amount","Deposit Amount","Balance").forEachIndexed{c,value->sheet.addCell(jxl.write.Label(c,0,value))};sheet.addCell(jxl.write.Label(0,1,"2026-11-10"));sheet.addCell(jxl.write.Label(1,1,"Salary\t7654321\nEmployer"));sheet.addCell(jxl.write.Number(3,1,1000.0));sheet.addCell(jxl.write.Number(4,1,1749.5));workbook.write()}finally{workbook.close()}
  assertTrue(readXls(file).contains("2026-11-10\t\"Salary\t7654321\nEmployer\"\t\t1000\t1749.5"))
 }
 private fun word(text:String,x:Float,y:Float,width:Float=30f)=StatementWord(text,x,y,x+width,y+10)
 private fun bankHeaders()=listOf(word("Date",0f,0f),word("Narration",80f,0f,55f),word("Chq./Ref.No.",240f,0f,70f),word("Value Dt",330f,0f,50f),word("Withdrawal Amt.",400f,0f,80f),word("Deposit Amt.",500f,0f,70f),word("Closing Balance",600f,0f,85f))
 @Test fun geometryKeepsBlankAmountColumnsAndWrappedNarration(){
  val words=bankHeaders()+listOf(word("10/11/26",0f,20f,50f),word("UPI-987654321-Cafe",80f,20f,130f),word("87654321",240f,20f,60f),word("10/11/26",330f,20f,50f),word("250.00",435f,20f,45f),word("750.00",640f,20f,45f),word("Lunch payment",80f,32f,100f),word("11/11/26",0f,44f,50f),word("Salary-123456789",80f,44f,120f),word("1000.00",525f,44f,45f),word("1750.00",640f,44f,45f))
  val text=renderStatementWords(words)
  assertTrue(text.startsWith("Date\tNarration\tReference\tValue Date\tWithdrawal Amount\tDeposit Amount\tBalance"))
  assertTrue(text.contains("10/11/26\tUPI-987654321-Cafe\t87654321\t10/11/26\t250.00\t\t750.00"))
  assertTrue(text.contains("\tLunch payment\t\t\t\t\t"))
  assertTrue(text.contains("11/11/26\tSalary-123456789\t\t\t\t1000.00\t1750.00"))
  val parsed=structuredStatementEntries(text,emptyMap())
  assertTrue(parsed.recognized);assertEquals(listOf(25000L,100000L),parsed.entries.map{it.entry.amount})
  assertEquals(listOf("out","in"),parsed.entries.map{it.entry.direction})
  assertEquals("87654321",parsed.entries.first().entry.transactionRef)
  assertTrue(parsed.entries.first().entry.details.contains("Lunch payment"))

 }
 @Test fun unrecognizedGeometryNeverPretendsCompressedColumnsAreReliable(){
  val text=renderStatementWords(listOf(word("10/11/26",0f,0f),word("UPI-987654321",80f,0f),word("250.00",500f,0f)))
  assertEquals("10/11/26 UPI-987654321 250.00",text)
  assertFalse(text.contains('\t'))
 }
 @Test fun ambiguousParagraphSpanningColumnsIsNeverAssignedAnAmount(){
  val text=renderStatementWords(bankHeaders()+word("10/11/26 UPI 987654321 250.00",0f,20f,570f))
  assertEquals("10/11/26 UPI 987654321 250.00",text.lines()[1])
  val parsed=structuredStatementEntries(text,emptyMap())
  assertTrue(parsed.recognized);assertTrue(parsed.entries.isEmpty());assertTrue(parsed.warnings.isNotEmpty())
 }
 @Test fun wideFooterDoesNotInvalidateAlignedTransactionRows(){
  val text=renderStatementWords(bankHeaders()+listOf(word("10/11/26",0f,20f,50f),word("Cafe",80f,20f),word("250.00",435f,20f,45f),word("750.00",640f,20f,45f),word("This is a computer generated statement and does not need a signature.",0f,40f,680f)))
  val parsed=structuredStatementEntries(text,emptyMap())
  assertEquals(listOf(25000L),parsed.entries.map{it.entry.amount})
 }


 @Test fun sparseXlsxRowsRetainTrailingAmountColumns(){
  val file=xlsx(mapOf("xl/worksheets/sheet1.xml" to """<worksheet><sheetData><row><c r="A1" t="inlineStr"><is><t>Date</t></is></c><c r="B1" t="inlineStr"><is><t>Narration</t></is></c><c r="C1" t="inlineStr"><is><t>Withdrawal Amount</t></is></c><c r="D1" t="inlineStr"><is><t>Deposit Amount</t></is></c><c r="E1" t="inlineStr"><is><t>Balance</t></is></c></row><row><c r="A2" t="inlineStr"><is><t>2026-11-10</t></is></c><c r="B2" t="inlineStr"><is><t>Cafe</t></is></c><c r="C2"><v>250</v></c></row></sheetData></worksheet>"""))
  assertTrue(readXlsx(file).contains("2026-11-10\tCafe\t250\t\t\n"))
 }
 @Test fun geometryRecognizesTwoLineAmountHeadersAndSeparateValueDateWords(){
  val headers=listOf(word("Date",0f,0f),word("Narration",80f,0f,55f),word("Chq./Ref.No.",240f,0f,70f),word("Value",330f,0f,25f),word("Date",357f,0f,23f),word("Withdrawal",400f,0f,65f),word("Deposit",500f,0f,40f),word("Closing",600f,0f,40f),word("Amt.",400f,12f),word("Amt.",500f,12f),word("Balance",600f,12f,45f))
  val text=renderStatementWords(headers+listOf(word("10/11/26",0f,24f,50f),word("Cafe",80f,24f),word("250.00",435f,24f,45f),word("750.00",640f,24f,45f)))
  assertTrue(text.startsWith("Date\tNarration\tReference\tValue Date\tWithdrawal Amount\tDeposit Amount\tBalance"))
  assertTrue(text.contains("10/11/26\tCafe\t\t\t250.00\t\t750.00"))
 }

 @Test fun brokenHeaderGeometryStillBlocksFreeTextAmountGuessing(){
  val text=renderStatementWords(listOf(word("Date",0f,0f),word("Narration",0f,20f),word("Withdrawal",0f,40f),word("Deposit",0f,60f),word("10/11/26 UPI 987654321 250.00",0f,80f,570f)))
  assertTrue(text.startsWith("Date Withdrawal Deposit\n"))
  val parsed=structuredStatementEntries(text,emptyMap())
  assertTrue(parsed.recognized);assertTrue(parsed.entries.isEmpty());assertTrue(parsed.warnings.isNotEmpty())
 }

 @Test fun oneAlignedPdfRowDoesNotHideAnotherUnalignedTransaction(){
  val header="Date\tNarration\tWithdrawal Amount\tDeposit Amount\tBalance\n"
  val good="11/11/26\tSalary\t\t1000.00\t1749.50\n"
  assertTrue(hasAlignedBankTableRows(header+good))
  assertFalse(hasAlignedBankTableRows(header+"10/11/26 UPI 987654321 250.50 749.50\n"+good))
 }

 @Test fun canonicalGeometryHeadersNeverEraseCurrency(){
  val words=bankHeaders().map{if(it.text=="Withdrawal Amt.")it.copy(text="Withdrawal (USD)")else it}+listOf(word("10/11/26",0f,20f,50f),word("Cafe",80f,20f),word("250.00",435f,20f,45f),word("750.00",640f,20f,45f))
  val text=renderStatementWords(words)
  assertTrue(text.contains("Currency: USD"))
  val parsed=structuredStatementEntries(text,emptyMap())
  assertTrue(parsed.recognized);assertTrue(parsed.entries.isEmpty());assertTrue(parsed.warnings.isNotEmpty())
 }

 @Test fun pdfRasterScaleUsesIntegerUpsamplingAndBoundsMemory(){
  assertEquals(1.0,statementPdfScale(1800,420),0.0)
  assertEquals(2.0,statementPdfScale(595,842),0.0)
  assertEquals(3.0,statementPdfScale(600,700),0.0)
  assertEquals(0.6,statementPdfScale(4000,2000),0.0)
 }
}
