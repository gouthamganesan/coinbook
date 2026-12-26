package dev.goutham.chit

import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class TransactionEvidenceTest {
 private val today=LocalDate.of(2026,11,10)
 @Test fun ordinalFullMonthBeatsToday(){
  val text="paid rent 15000 on 3rd November"
  val result=resolveEntryDate(text,"2026-11-03","3rd November",0,today)
  assertEquals("2026-11-03",result.date);assertEquals("3rd November",result.evidenceText);assertTrue(result.needsReview)
  assertEquals(listOf(1500000L),moneyEvidence(text,true).map{it.paise})
 }
 @Test fun explicitIndianDatesAndLongMonthNames(){
  for(text in listOf("03/11/2026","03-11-26","3 November 2026","3rd November, 2026","November 3, 2026","03NOV26","2026-11-03"))assertEquals(text,"2026-11-03",resolveEntryDate(text,referenceDate=today).date)
 }
 @Test fun yearlessDateDoesNotConsumeClockOrAmountAsYear(){
  val clock=resolveEntryDate("03 Nov 18:45 paid 250",referenceDate=today)
  assertEquals("2026-11-03",clock.date);assertTrue(clock.needsReview)
  assertEquals("2026-11-03",resolveEntryDate("3rdNovember 15,000 rent",referenceDate=today).date)
 }
 @Test fun foreignCurrencyCannotBecomeAnInrAmount(){
  assertTrue(moneyEvidence("paid USD20 and 30EUR",true).isEmpty())
  assertEquals(listOf(25000L),moneyEvidence("paid USD20 plus Rs250",true).map{it.paise})
 }
 @Test fun relativeDatesUseProvidedReferenceIncludingReceiptDay(){
  assertEquals("2026-11-09",resolveEntryDate("yesterday",referenceDate=today).date)
  assertEquals("2026-11-08",resolveEntryDate("day before yesterday",referenceDate=today).date)
  assertEquals("2026-11-07",resolveEntryDate("3 days ago",referenceDate=today).date)
  assertEquals("2026-11-06",resolveEntryDate("last friday",referenceDate=today).date)
  assertEquals("2026-10-31",resolveEntryDate("yesterday",referenceDate=LocalDate.of(2026,11,1)).date)
 }
 @Test fun fabricatedAndInvalidDatesAreNotAccepted(){
  val fabricated=resolveEntryDate("rent 15000","2020-01-01","3rd November",0,today)
  assertEquals(today.toString(),fabricated.date);assertTrue(fabricated.needsReview);assertNull(fabricated.evidenceText)
  val invalid=resolveEntryDate("rent paid on 31/02/2026",referenceDate=today)
  assertEquals(today.toString(),invalid.date);assertTrue(invalid.needsReview)
  assertEquals(today.toString(),resolveEntryDate("rent 15000","null",referenceDate=today).date)
  assertFalse(resolveEntryDate("rent 15000","null",referenceDate=today).needsReview)
 }
 @Test fun wrongModelDateCannotOverrideExplicitSourceDate(){
  assertEquals("2026-11-03",resolveEntryDate("rent 15000 on 3rd November","2026-11-10",referenceDate=today).date)
 }
 @Test fun multipleRowsKeepTheirOwnDateEvidence(){
  val text="03/11/2026 Rent 15000\n09/11/2026 Coffee 250"
  val dates=dateEvidence(text,today);assertEquals(2,dates.size)
  assertEquals("2026-11-03",resolveEntryDate(text,"2026-11-03",dates[0].text,0,today).date)
  assertEquals("2026-11-09",resolveEntryDate(text,"2026-11-09",dates[1].text,1,today).date)
  assertTrue(resolveEntryDate(text,referenceDate=today).needsReview)
 }
 @Test fun statementMetadataDatesDoNotOverrideTransactionDates(){
  val text="Statement date: 10/11/2026\nStatement period: 01/11/2026 to 30/11/2026\n03/11/2026 Coffee INR250"
  val dates=dateEvidence(text,today)
  assertEquals(1,dates.size);assertEquals("03/11/2026",dates.single().text)
  assertEquals("2026-11-03",resolveEntryDate(text,referenceDate=today).date)
 }
 @Test fun datesClockAccountsAndReferencesDoNotBecomeMoney(){
  val text="Paid Rs15000 on 03/11/2026 at 6:45pm from account **1234 Ref 123456789012"
  assertEquals(listOf(1500000L),moneyEvidence(text,true).map{it.paise})
  assertEquals(listOf(25000L),moneyEvidence("3rd November 2026 18:45 card 1234 Coffee 250",true).map{it.paise})
 }
 @Test fun transactionTimeMustBeGroundedAndRemainsDistinctFromReceiptTime(){
  assertEquals("18:45",validatedTransactionTime("Paid at 6:45pm","18:45","6:45pm"))
  assertEquals("00:05",validatedTransactionTime("at 12:05am","00:05"))
  assertNull(validatedTransactionTime("Paid yesterday","18:45"))
  assertNull(validatedTransactionTime("Paid 18:45","19:45"))
 }
 @Test fun optionalFieldsRequireSourceEvidence(){
  assertEquals("UPI",validatedPaymentMethod("Paid via UPI","upi"));assertEquals("",validatedPaymentMethod("Paid in cash","Card"))
  assertEquals("ABC12345",validatedTransactionReference("Txn ID ABC12345","abc12345"));assertEquals("",validatedTransactionReference("acct ABC12345","ABC12345"))
  assertEquals("office lunch",validatedDetails("Paid for office lunch","office lunch"));assertEquals("",validatedDetails("Lunch","team event"))
 }
}
