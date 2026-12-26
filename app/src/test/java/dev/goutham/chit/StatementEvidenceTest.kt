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
class StatementEvidenceTest {
 private val collapsed="Date\tDescription\tDebit INR\tCredit INR\tBalance INR\n2026-11-03\tCodex Test Employer salary\t1000.00\t1000.00\n2026-11-04\tCodex Test Store coffee\t100.00\t900.00\n2026-11-05\tCodex Test Store groceries\t200.00\t700.00"
 private val reference=LocalDate.of(2026,11,11)
 @Test fun collapsedPdfCellsExcludeBalancesByPositionNotAmountValue(){
  val rows=statementRows(collapsed,reference)
  assertEquals(3,rows.size);assertEquals(listOf(100000L,10000L,20000L),rows.map{it.amounts.single().paise})
  assertEquals(0,rows.first().amounts.single().index)
 }
 @Test fun intactSpreadsheetCellsGroundDirectionAndRetainSameValueCredit(){
  val text="Date\tDescription\tDebit INR\tCredit INR\tBalance INR\n2026-11-03\tSalary\t\t1000.00\t1000.00\n2026-11-04\tCoffee\t100.00\t\t900.00"
  val rows=statementRows(text,reference);assertEquals(listOf("in","out"),rows.map{it.direction});assertEquals(listOf(100000L,10000L),rows.map{it.amounts.single().paise})
 }
 @Test fun csvBlankColumnsAndQuotedBalancesRemainPositionGrounded(){
  val text="Date,Description,Debit INR,Credit INR,Balance INR\n2026-11-03,Salary,,1000.00,1000.00\n2026-11-04,Coffee,100.00,,900.00"
  val rows=statementRows(text,reference)
  assertEquals(listOf(100000L,10000L),rows.map{it.amounts.single().paise});assertEquals(listOf("in","out"),rows.map{it.direction})
 }
 @Test fun nanoTransactionOrdinalAmountIndicesCannotSelectNeighborOrBalance(){
  val json=JSONObject("""{"entries":[{"rowIndex":0,"amountIndex":0,"title":"Salary","direction":"in"},{"rowIndex":1,"amountIndex":1,"title":"Coffee","direction":"out"},{"rowIndex":2,"amountIndex":2,"title":"Groceries","direction":"out"}]}""")
  val rows=groundedStatementEntries(collapsed,json,categories,reference)
  assertEquals(listOf(100000L,10000L,20000L),rows.map{it.entry.amount});assertEquals(listOf("2026-11-03","2026-11-04","2026-11-05"),rows.map{it.entry.date})
  assertEquals(30000L,rows.filter{it.entry.direction=="out"}.sumOf{it.entry.amount})
 }
 @Test fun uniqueSourceTitleOverridesInconsistentNanoRowOrdinal(){
  val json=JSONObject("""{"entries":[{"rowIndex":0,"amountIndex":0,"title":"Coffee","direction":"out"},{"rowIndex":1,"amountIndex":1,"title":"Groceries","direction":"out"}]}""")
  val rows=groundedStatementEntries(collapsed,json,categories,reference)
  assertEquals(listOf(10000L,20000L),rows.map{it.entry.amount});assertEquals(listOf("2026-11-04","2026-11-05"),rows.map{it.entry.date})
 }
 @Test fun knownDebitColumnOverridesWrongModelDirection(){
  val text="Date\tDescription\tDebit INR\tCredit INR\tBalance INR\n2026-11-04\tCoffee\t100.00\t\t900.00"
  val json=JSONObject("""{"entries":[{"rowIndex":0,"amountIndex":1,"title":"Coffee","direction":"in"}]}""")
  assertEquals("out",groundedStatementEntries(text,json,categories,reference).single().entry.direction)
 }
 @Test fun rowBindingKeepsOptionalFieldsInsideThatSourceRow(){
  val text="2026-11-03\tCoffee INR250 at 18:45 UPI Ref ABC12345\n2026-11-04\tMedicine INR500 at 09:30 Card Txn ID XYZ98765"
  val json=JSONObject("""{"entries":[{"rowIndex":0,"amountIndex":1,"title":"Coffee","direction":"out","time":"09:30","paymentMethod":"Card","transactionRef":"XYZ98765"}]}""")
  val row=groundedStatementEntries(text,json,categories,reference).single().entry
  assertEquals(25000L,row.amount);assertNull(row.transactionTime);assertEquals("",row.paymentMethod);assertEquals("",row.transactionRef);assertEquals(text.substringBefore('\n'),row.source)
 }
 @Test fun multiAmountRowUsesOnlyItsDeclaredLocalCandidateId(){
  val text="2026-11-03 Salary INR1000\n2026-11-04 Coffee INR100 fee INR10"
  val json=JSONObject("""{"entries":[{"rowIndex":1,"amountIndex":1,"title":"Coffee","direction":"out"}]}""")
  assertEquals(1000L,groundedStatementEntries(text,json,categories,reference).single().entry.amount)
 }
 @Test fun invalidLocalAmountIdCannotFallBackToCoincidingGlobalId(){
  val text="2026-11-03 Salary INR1000\n2026-11-04 Coffee INR100 fee INR10"
  val json=JSONObject("""{"entries":[{"rowIndex":1,"amountIndex":2,"title":"Coffee","direction":"out"}]}""")
  assertTrue(groundedStatementEntries(text,json,categories,reference).isEmpty())
 }
 @Test fun conflictingUniqueTitleAndDateAreRejectedInsteadOfGuessed(){
  val json=JSONObject("""{"entries":[{"rowIndex":1,"amountIndex":0,"title":"Coffee","direction":"out","dateText":"2026-11-03"}]}""")
  assertTrue(groundedStatementEntries(collapsed,json,categories,reference).isEmpty())
 }
 @Test fun genericStoreWordCannotOverrideExplicitSourceRow(){
  val text="2026-11-03\tStore\tINR100\n2026-11-04\tRent\tINR15000"
  val json=JSONObject("""{"entries":[{"rowIndex":1,"amountIndex":0,"title":"Store","direction":"out"}]}""")
  val entry=groundedStatementEntries(text,json,categories,reference).single().entry
  assertEquals(1500000L,entry.amount);assertEquals("Rent",entry.title)
 }
 @Test fun noClearBalanceHeaderMeansNoSilentLastAmountExclusion(){
  val rows=statementRows("2026-11-03\tCoffee INR250 and fee INR10",reference)
  assertEquals(2,rows.single().amounts.size)
 }
 @Test fun unboundInvalidIndexCannotInventATransaction(){
  assertTrue(groundedStatementEntries("Coffee INR250",JSONObject("""{"entries":[{"amountIndex":999,"direction":"out"}]}"""),categories,reference).isEmpty())
 }
}
