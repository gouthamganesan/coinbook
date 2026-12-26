package dev.goutham.chit

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[34],manifest=Config.NONE)
class StructuredStatementTest {
 private val header="Date\tNarration\tChq./Ref.No.\tValue Dt\tWithdrawal Amt.\tDeposit Amt.\tClosing Balance"
 private fun parse(vararg rows:String)=structuredStatementEntries(header+"\n"+rows.joinToString("\n"),categories)
 @Test fun referencesAndNarrationNumbersCannotBecomeMoney(){
  val r=parse("03/11/26\tUPI-ADYAR ANANDA BHAVAN SWEETS-987654321012-2000\t0000987654321012\t04/11/26\t230.00\t\t9,770.00",
   "04/11/26\tNEFT-EMPLOYER-1234567890\t00001234567890\t04/11/26\t0.00\t50,000.00\t59,770.00")
  assertTrue(r.recognized);assertTrue(r.warnings.toString(),r.warnings.isEmpty());assertEquals(listOf(23000L,5000000L),r.entries.map{it.entry.amount})
  assertEquals(listOf("out","in"),r.entries.map{it.entry.direction});assertEquals("2026-11-03",r.entries[0].entry.date)
  assertEquals("0000987654321012",r.entries[0].entry.transactionRef);assertEquals("eat",r.entries[0].entry.category)
  assertTrue(r.entries[0].entry.details.contains("987654321012"));assertTrue(r.entries[0].entry.note.contains("04/11/26"))
 }
 @Test fun quotedCsvSupportsIndianGroupingAndMultilineNarration(){
  val text="Date,Narration,Withdrawal Amt.,Deposit Amt.,Closing Balance\r\n03/11/26,\"A shop, ref 4567\nsecond line\",\"1,23,456.78\",,\"2,00,000.00\""
  val e=structuredStatementEntries(text,categories).entries.single().entry
  assertEquals(12345678L,e.amount);assertEquals("A shop, ref 4567\nsecond line",e.details)
 }
 @Test fun onlyDesignatedMoneyCellsAreParsedEvenForSmallReferenceNumbers(){
  val e=parse("03/11/26\tUPI SHOP 42\t123.45\t03/11/26\t20\t\t500").entries.single().entry
  assertEquals(2000L,e.amount);assertEquals("123.45",e.transactionRef)
 }
 @Test fun equalDepositAndBalanceStillProducesOneIncome(){
  val r=parse("03/11/26\tSalary\t00000001234\t03/11/26\t\t1000\t1000")
  assertEquals(1,r.entries.size);assertEquals("in",r.entries.single().entry.direction)
 }
 @Test fun ambiguousMalformedAndInvalidDateRowsAreExplicitlyRejected(){
  val r=parse("03/11/26\tBoth sides\tREF1234\t03/11/26\t100\t200\t1000",
   "31/02/26\tBad date\tREF1235\t03/11/26\t100\t\t900",
   "03/11/26\tBad amount\tREF1236\t03/11/26\t1O0.00\t\t800")
  assertTrue(r.entries.isEmpty());assertEquals(2,r.warnings.size);assertTrue(r.warnings.any{it.startsWith("2 rows:")})
 }
 @Test fun incompleteCollapsedCellsNeverGuessDirection(){
  val r=parse("03/11/26\tSalary\tREF1234\t03/11/26\t1000\t1000")
  assertTrue(r.recognized);assertTrue(r.entries.isEmpty());assertTrue(r.warnings.any{it.contains("Columns are incomplete")})
 }
 @Test fun wrappedNarrationAttachesOnlyToItsTransaction(){
  val r=parse("03/11/26\tUPI-ADYAR ANANDA\tREF1234\t03/11/26\t200\t\t800","\tBHAVAN SWEETS-987654321012\t\t\t\t\t")
  val e=r.entries.single().entry;assertTrue(e.details.contains("BHAVAN SWEETS"));assertEquals("eat",e.category);assertEquals(20000L,e.amount)
 }
 @Test fun repeatedHeadersAndSummaryNeverProduceEntries(){
  val r=parse("03/11/26\tCoffee\tREF1234\t03/11/26\t100\t\t900",header,"04/11/26\tLunch\tREF1235\t04/11/26\t200\t\t700","STATEMENT SUMMARY :-","Opening Balance 1000 Debits 300 Credits 0 Closing Bal 700")
  assertEquals(2,r.entries.size);assertTrue(r.warnings.isEmpty())
 }
 @Test fun mismatchedBalanceIsKeptForExplicitReview(){
  val r=parse("03/11/26\tCoffee\tREF1234\t03/11/26\t100\t\t900","04/11/26\tLunch\tREF1235\t04/11/26\t200\t\t750")
  assertEquals(2,r.entries.size);assertTrue(r.entries[1].entry.note.contains("Balance check failed"));assertTrue(r.warnings.isNotEmpty())
 }
 @Test fun reverseChronologicalBalanceIsValidatedInCorrectOrder(){
  val r=parse("04/11/26\tLunch\tREF1235\t04/11/26\t200\t\t700","03/11/26\tCoffee\tREF1234\t03/11/26\t100\t\t900")
  assertTrue(r.warnings.toString(),r.warnings.isEmpty())
 }
 @Test fun foreignCurrencyAndOverflowDoNotBecomeRupeeEntries(){
  assertTrue(structuredStatementEntries("Currency: USD\n"+header+"\n03/11/26\tCoffee\tREF1234\t03/11/26\t100\t\t900",categories).entries.isEmpty())
  assertTrue(parse("03/11/26\tCoffee\tREF1234\t03/11/26\t9223372036854775807\t\t900").entries.isEmpty())
 }
 private val unknown="Posted On\tParticulars\tPaid Amount\tReceived Amount\tRunning Balance\tReference\n03/11/26\tShop 999999999\t250\t\t750\t00012345"
 private fun schema()=JSONObject("""{"headerRow":0,"dateColumn":0,"narrationColumn":1,"withdrawalColumn":2,"depositColumn":3,"balanceColumn":4,"referenceColumn":5,"valueDateColumn":-1}""")
 @Test fun modelOnlyMapsColumnsAndProgramReadsFacts(){
  assertFalse(structuredStatementEntries(unknown,categories).recognized)
  assertNotNull(statementSchemaSample(unknown));val r=structuredStatementEntries(unknown,categories,schema())
  assertTrue(r.recognized);assertEquals(25000L,r.entries.single().entry.amount);assertEquals("00012345",r.entries.single().entry.transactionRef)
  assertTrue(r.entries.single().entry.note.contains("Check column mapping"));assertTrue(r.mapping.contains("Paid Amount"))
 }
 @Test fun unsafeModelSchemasCannotMapReferencesNarrationBalancesOrSwappedDirections(){
  for(index in listOf(1,3,4,5,999))assertFalse(structuredStatementEntries(unknown,categories,schema().put("withdrawalColumn",index)).recognized)
  assertFalse(structuredStatementEntries(unknown,categories,schema().put("dateColumn",2)).recognized)
  assertFalse(structuredStatementEntries(unknown,categories,schema().put("withdrawalColumn",2.5)).recognized)
 }
 @Test fun freeformTextDoesNotRequestColumnSchema(){assertNull(statementSchemaSample("Pay rent INR15000 on 3rd November"))}
 @Test fun officialHdfcExampleColumnOrderIsSupported(){
  val r=structuredStatementEntries("Sr. No.,Date,Narrarion,Withdrawal,Deposit,Closing balance\n1,01-Jan-12,Credit interest capitalized,,50,4000\n2,10-Jan-12,ECS Credit-PKT,,10000,14000\n3,16-Jan-12,Cash Withdrawal,2000,,12000",categories)
  assertEquals(listOf("in","in","out"),r.entries.map{it.entry.direction});assertTrue(r.warnings.isEmpty())
 }
 @Test fun hdfcPreambleSeparatorsRedactedRowsAndFooterAreHandled(){
  val preamble=(1..20).joinToString("\n"){"Report metadata $it"}
  val redacted=(1..125).joinToString("\n"){"03/11/26\txxx\txxx\t03/11/26\txxx\txxx\txxx"}
  val text=preamble+"\n"+header+"\n"+List(7){"********"}.joinToString("\t")+"\n"+redacted+"\nSTATEMENT SUMMARY  :-\nOpening Balance\t\t\t\tDebits\tCredits\tClosing Bal"
  val r=structuredStatementEntries(text,categories)
  assertTrue(r.recognized);assertTrue(r.entries.isEmpty());assertEquals(1,r.warnings.size);assertTrue(r.warnings.single().startsWith("125 rows:"))
 }
 @Test fun variableLengthStatementsHaveNoModelChunkRowLimit(){
  for(count in listOf(1,125,2500)){
   val rows=(1..count).map{i->"03/11/26\tUPI-MERCHANT-$i\tREF$i\t03/11/26\t10.25\t\t${100000-(i*10.25)}"}
   val r=structuredStatementEntries(header+"\n"+rows.joinToString("\n"),categories)
   assertEquals(count,r.entries.size);assertEquals(count*1025L,r.entries.sumOf{it.entry.amount});assertTrue(r.warnings.toString(),r.warnings.isEmpty())
  }
 }

 @Test fun summaryAmountsAndCountsDetectMissingRows(){
  val base="03/11/26\tCoffee\tREF1234\t03/11/26\t100\t\t900"
  val good=parse(base,"STATEMENT SUMMARY :-","Opening Balance\t\t\t\tDebits\tCredits\tClosing Bal","1000\t\t\t\t100\t0\t900","\t\t\t\tDr Count\tCr Count\t","\t\t\t\t1\t0\t")
  assertTrue(good.warnings.toString(),good.warnings.isEmpty())
  val bad=parse(base,"STATEMENT SUMMARY :-","Opening Balance\t\t\t\tDebits\tCredits\tClosing Bal","1000\t\t\t\t300\t0\t700","\t\t\t\tDr Count\tCr Count\t","\t\t\t\t2\t0\t")
  assertTrue(bad.entries.single().entry.note.contains("Statement totals differ"));assertTrue(bad.warnings.any{it.contains("transaction counts")})
 }

}
