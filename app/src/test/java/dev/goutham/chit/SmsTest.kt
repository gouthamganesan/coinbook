package dev.goutham.chit
import org.junit.Assert.*
import org.junit.Test
class SmsTest {
 @Test fun completedDebit(){assertTrue(isFinancialSms("Rs.250.00 debited from a/c **4821 to BLUE TOKAI. Avl bal Rs.41,868.60"))}
 @Test fun income(){assertTrue(isFinancialSms("INR 85000 credited to your account"))}
 @Test fun otp(){assertFalse(isFinancialSms("OTP 123456 for INR 250 paid to merchant"))}
 @Test fun failed(){assertFalse(isFinancialSms("INR 250 payment failed, not debited"))}
 @Test fun reminder(){assertFalse(isFinancialSms("Amount due INR 250 will be debited tomorrow"))}
 @Test fun balanceOnly(){assertFalse(isFinancialSms("Available balance Rs.25000"))}
 @Test fun marketing(){assertFalse(isFinancialSms("Offer: get Rs.500 credited when you apply"))}
 @Test fun personal(){assertFalse(isFinancialSms("Meet me at 7"))}
 @Test fun stableDedup(){assertEquals(smsKey("Rs.100 debited",120000),smsKey("Rs.100 debited",120010));assertNotEquals(smsKey("Rs.100 debited",120000),smsKey("Rs.100 debited",180000))}
}

class LedgerRulesTest {
 @Test fun nanoDirectionKindRequiresReview(){assertNull(safeSmsDirection("out","in"));assertNull(safeSmsDirection("entry","banana"));assertEquals("out",safeSmsDirection("out","out"));assertEquals("review",smsResponseKind("out"));assertEquals("review",smsResponseKind("in"));assertEquals("entry",smsResponseKind("entry"));assertEquals("unknown",smsResponseKind("made_up"));assertEquals("ignore",smsResponseKind("non_transaction"))}
 @Test fun centsStayExact(){assertEquals(27550L,amountPaise("275.50"));assertNull(amountPaise("1.001"));assertNull(amountPaise("-20"))}
 @Test fun indianGrouping(){assertEquals(12500050L,amountPaise("1,25,000.50"))}
 @Test fun moneyDoesNotUseAccountOrDate(){assertTrue(moneyEvidence("Meet 10/11/2026 account 4321").isEmpty())}
 @Test fun excludesBalanceAfterAmount(){val s="INR 399.00 spent at NETFLIX. Total spend INR 7999.00. Available limit INR 90000.00.";assertEquals(listOf(39900L),moneyEvidence(s).filterNot{balanceEvidence(s,it)}.map{it.paise})}
 @Test fun balanceBeforeAmount(){val s="Avl Bal Rs.5000.00; spent Rs.250.00 at BLUE TOKAI";assertEquals(listOf(25000L),moneyEvidence(s).filterNot{balanceEvidence(s,it)}.map{it.paise})}
 @Test fun amountCanEndSentence(){assertEquals(50000L,moneyEvidence("Spent Rs500.").single().paise);assertEquals(50000L,moneyEvidence("Spent Rs500.00.").single().paise)}
 @Test fun noTruncatedFraction(){assertTrue(moneyEvidence("Rs 250.123 spent").isEmpty())}
 @Test fun datesFromEvidence(){val fallback=java.time.LocalDate.of(2026,11,10);for(s in listOf("on 09-Nov-26","09 Nov 2026","09NOV26","09/11/2026","2026-11-09","yesterday"))assertEquals(s,"2026-11-09",deterministicDate(s,fallback));assertEquals("2026-11-06",deterministicDate("last friday",fallback));assertEquals("2026-11-08",deterministicDate("2 days ago",fallback))}
 @Test fun referenceIsStable(){assertEquals("000000000001",reference("UPI Ref 000000000001"))}
 @Test fun sentRecognized(){assertTrue(isFinancialSms("Amt Sent Rs.275.50 From HDFC Bank A/C *1111"))}
 @Test fun foreignLimitIsNotAmount(){val s="USD 20 spent on card. Avl limit INR 80000";assertTrue(moneyEvidence(s).filterNot{balanceEvidence(s,it)}.isEmpty())}
}
