package dev.goutham.chit

import java.time.LocalDate
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[34],manifest=Config.NONE)
class StatementImportRulesTest {
 @Test fun chunksKeepRowsAndRepeatColumnContext(){
  val header="Date Description Debit Credit Balance"
  val rows=(1..16).map{"%02d/11/2026 Merchant%d 250".format(it,it)}
  val chunks=statementChunks((listOf(header)+rows).joinToString("\n"))
  assertTrue(chunks.size>=4);assertTrue(chunks.all{it.length<=2200})
  for(row in rows)assertEquals(row,1,chunks.sumOf{chunk->chunk.lineSequence().count{it==row}})
  assertTrue(chunks.all{it.startsWith(header)})
 }
 @Test fun readerSeparatorsAndAccountHeadersCannotBecomeTransactionAmounts(){
  val chunks=statementChunks("--- Page 1 ---\nAccount no 12345678\nCustomer ID 987654\nDate Description Amount\n03/11/2026 Coffee INR250\n--- Sheet 2 ---\n--- Expenses 2026 ---\nPage 2 of 3")
  assertEquals(1,chunks.size);assertFalse(chunks.single().contains("Page"));assertFalse(chunks.single().contains("Sheet"));assertFalse(chunks.single().contains("12345678"))
  assertEquals(listOf(25000L),moneyEvidence(chunks.single(),true).map{it.paise})
 }
 @Test fun oversizedRowIsRejectedRatherThanTruncated(){
  assertThrows(IllegalArgumentException::class.java){statementChunks("x".repeat(1801))}
 }
 @Test fun duplicateHintsUseReferencesOrSameDayMerchantAndAmount(){
  val base=Entry(amount=25000,title="Coffee",date="2026-11-03")
  assertTrue(possibleImportDuplicate(base,base.copy(title=" coffee ")))
  assertFalse(possibleImportDuplicate(base,base.copy(amount=26000)))
  assertFalse(possibleImportDuplicate(base,base.copy(direction="in")))
  assertFalse(possibleImportDuplicate(base,base.copy(date="2026-11-04")))
  assertTrue(possibleImportDuplicate(base.copy(transactionRef="ABC123"),base.copy(title="Other",date="2026-11-04",transactionRef="abc123")))
  assertFalse(possibleImportDuplicate(base.copy(transactionRef="ABC123"),base.copy(transactionRef="DEF456")))
 }
 @Test fun multipleRowsKeepGroundedAmountsDatesAndOptionalFields(){
  val text="03/11/2026 COFFEE INR250 at 18:45 UPI Ref ABC12345\n09/11/2026 PHARMACY INR500 at 09:30 Card Txn ID XYZ98765"
  val result=JSONObject("""{"entries":[{"amountIndex":0,"title":"COFFEE","category":"coffee","direction":"out","date":"2026-11-03","dateText":"03/11/2026","dateIndex":0,"time":"18:45","timeText":"18:45","paymentMethod":"UPI","transactionRef":"ABC12345"},{"amountIndex":1,"title":"PHARMACY","category":"health","direction":"out","date":"2026-11-09","dateText":"09/11/2026","dateIndex":1,"time":"09:30","timeText":"09:30","paymentMethod":"Card","transactionRef":"XYZ98765"}]}""")
  val rows=groundedEntries(text,result,categories,LocalDate.of(2026,11,10))
  assertEquals(listOf(25000L,50000L),rows.map{it.amount});assertEquals(listOf("2026-11-03","2026-11-09"),rows.map{it.date})
  assertEquals(listOf("18:45","09:30"),rows.map{it.transactionTime});assertEquals(listOf("UPI","Card"),rows.map{it.paymentMethod});assertEquals(listOf("ABC12345","XYZ98765"),rows.map{it.transactionRef})
 }
 @Test fun invalidAmountsAndDuplicateEvidenceCannotCreateEntries(){
  val text="Coffee INR250"
  val result=JSONObject("""{"entries":[{"amountIndex":999,"amount":999999,"title":"Wrong","direction":"out"},{"amountIndex":0,"amount":999999,"title":"Coffee","direction":"out"},{"amountIndex":0,"title":"Duplicate","direction":"out"}]}""")
  val rows=groundedEntries(text,result,categories)
  assertEquals(1,rows.size);assertEquals(25000L,rows.single().amount)
 }
 @Test fun invalidDirectionDoesNotConsumeEvidenceForValidRow(){
  val result=JSONObject("""{"entries":[{"amountIndex":0,"title":"Invalid","direction":"sideways"},{"amountIndex":0,"title":"Coffee","direction":"out"}]}""")
  assertEquals(1,groundedEntries("Coffee INR250",result,categories).size)
 }
 @Test fun labelledBalancesAndForeignAmountsAreNeverImported(){
  val text="Available balance INR5000; paid USD20"
  val result=JSONObject("""{"entries":[{"amountIndex":0,"title":"Balance","direction":"out"}]}""")
  assertTrue(groundedEntries(text,result,categories).isEmpty())
 }
}
