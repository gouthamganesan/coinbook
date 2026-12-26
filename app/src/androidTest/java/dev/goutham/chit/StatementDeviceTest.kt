package dev.goutham.chit

import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.After
import org.junit.runner.RunWith

/** Real Android PDF, image OCR and spreadsheet readers; no model substitute. */
@RunWith(AndroidJUnit4::class)
class StatementDeviceTest {
 private val sandbox=StatementTestSandbox()
 private val context get()=sandbox.context
 @After fun cleanup(){sandbox.close()}
 private fun uri(name:String)=sandbox.uri(name)
 private fun checkStatement(name:String,password:String="")=runBlocking {
  val doc=readStatement(context,uri(name),password)
  assertTrue("Missing merchant in $name",doc.text.contains("Codex",true))
  assertTrue("Missing amount in $name",doc.text.replace(",", "").contains("1000"))
  assertTrue("Missing date in $name",doc.text.contains("2026"))
  assertTrue("Missing table rows in $name",doc.text.lines().size>=4)
  assertFalse("Source file leaked into cache",context.cacheDir.listFiles().orEmpty().any{it.name.startsWith("chit-statement-")})
  doc
 }
 @Test fun imageUsesRealBundledOcr(){val doc=checkStatement("chit-test.png");assertTrue(doc.warnings.isNotEmpty());assertTrue(doc.text.contains("Coffee",true));assertTrue(doc.text.contains("Grocer",true))}
 @Test fun nativePdfPreservesRows(){val doc=checkStatement("chit-test.pdf");assertTrue(doc.text.lines().any{it.contains("Coffee",true)&&it.contains("100")})}
 @Test fun encryptedPdfUnlocksLocally(){checkStatement("chit-test-password.pdf","chit-test-password")}
 @Test fun wrongPdfPasswordLeavesNoSourceFile()=runBlocking {
  try{readStatement(context,uri("chit-test-password.pdf"),"wrong");fail("Should reject wrong password")}catch(_:StatementPasswordException){}
  assertFalse(context.cacheDir.listFiles().orEmpty().any{it.name.startsWith("chit-statement-")})
 }
 @Test fun xlsxKeepsDatesAndValues(){val doc=checkStatement("chit-test.xlsx");assertTrue(doc.text.contains("2026-11-03"))}
 @Test fun legacyXlsReadsOnAndroid(){checkStatement("chit-test.xls")}
 @Test fun csvReadsOnAndroid(){checkStatement("chit-test.csv")}
 @Test fun pastedTextFileReadsOnAndroid(){checkStatement("chit-test.txt")}

 /** HDFC-style fields, invented values: large reference IDs must never become money. */
 private fun drawBankTable(canvas:android.graphics.Canvas){
  canvas.drawColor(android.graphics.Color.WHITE)
  val paint=android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply{color=android.graphics.Color.BLACK;textSize=22f;typeface=android.graphics.Typeface.create("sans-serif",android.graphics.Typeface.NORMAL)}
  val x=floatArrayOf(24f,220f,690f,920f,1120f,1350f,1570f)
  fun row(y:Float,cells:List<String>){cells.forEachIndexed{index,value->if(value.isNotEmpty())canvas.drawText(value,x[index],y,paint)}}
  canvas.drawText("Synthetic HDFC-style statement for automated testing",24f,40f,paint)
  row(100f,listOf("Date","Narration","Chq./Ref.No.","Value Dt","Withdrawal Amt.","Deposit Amt.","Closing Balance"))
  row(160f,listOf("10/11/26","UPI-987654321-Cafe","876543210123","10/11/26","250.50","","749.50"))
  row(196f,listOf("","Lunch payment","","","","",""))
  row(250f,listOf("11/11/26","NEFT-Salary-123456789","765432101234","11/11/26","","1000.00","1749.50"))
  canvas.drawText("This is a computer generated synthetic statement and does not require a signature.",24f,360f,paint)
 }
 private fun checkBankTable(uri:android.net.Uri)=runBlocking {
  val doc=readStatement(context,uri)
  val parsed=structuredStatementEntries(doc.text,emptyMap())
  assertTrue("Bank table was not recognized: ${doc.text}",parsed.recognized)
  val diagnostics=if(parsed.entries.size!=2&&uri.lastPathSegment?.endsWith(".pdf")==true)diagnoseSyntheticPdf(uri) else ""
  assertEquals("Incorrect rows: ${doc.text} / ${parsed.warnings} $diagnostics",2,parsed.entries.size)
  assertEquals(listOf(25050L,100000L),parsed.entries.map{it.entry.amount})
  assertEquals(listOf("out","in"),parsed.entries.map{it.entry.direction})
  assertEquals(listOf("2026-11-10","2026-11-11"),parsed.entries.map{it.entry.date})
  assertEquals("876543210123",parsed.entries.first().entry.transactionRef)
  assertTrue(parsed.entries.first().entry.details.contains("Lunch payment"))
  assertFalse(context.cacheDir.listFiles().orEmpty().any{it.name.startsWith("chit-statement-")})
 }
 @Test fun hdfcStyleNativePdfPreservesBlankAmountColumns(){
  val uri=sandbox.generatedUri("hdfc-synthetic.pdf"){file->
   val pdf=android.graphics.pdf.PdfDocument()
   try{val page=pdf.startPage(android.graphics.pdf.PdfDocument.PageInfo.Builder(1800,420,1).create());drawBankTable(page.canvas);pdf.finishPage(page);file.outputStream().use{pdf.writeTo(it)}}finally{pdf.close()}
  }
  checkBankTable(uri)
 }
 @Test fun hdfcStyleScreenshotPreservesBlankAmountColumns(){
  val uri=sandbox.generatedUri("hdfc-synthetic.png"){file->
   val bitmap=android.graphics.Bitmap.createBitmap(1800,420,android.graphics.Bitmap.Config.ARGB_8888)
   try{drawBankTable(android.graphics.Canvas(bitmap));file.outputStream().use{bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG,100,it)}}finally{bitmap.recycle()}
  }
  checkBankTable(uri)
 }

 private suspend fun diagnoseSyntheticPdf(uri:android.net.Uri):String {
  val descriptor=context.contentResolver.openFileDescriptor(uri,"r")!!
  return android.graphics.pdf.PdfRenderer(descriptor).use{pdf->pdf.openPage(0).use{page->
   buildString{for(width in listOf(page.width,2400)){
    val bitmap=android.graphics.Bitmap.createBitmap(width,(page.height.toDouble()*width/page.width).toInt(),android.graphics.Bitmap.Config.ARGB_8888)
    bitmap.eraseColor(android.graphics.Color.WHITE);page.render(bitmap,null,null,android.graphics.pdf.PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
    var bounds="";val text=recognizeStatementBitmap(bitmap){words->bounds=words.joinToString("\n"){it.toString()}}
    append("\nSYNTHETIC OCR WIDTH=$width\n$text\nBOUNDS\n$bounds\n")
   }}
  }}
 }
}
