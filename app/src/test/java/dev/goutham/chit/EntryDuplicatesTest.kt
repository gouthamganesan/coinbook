package dev.goutham.chit

import org.junit.Assert.*
import org.junit.Test

class EntryDuplicatesTest {
 private fun entry(title:String="Blue Tokai",source:String?=null,ref:String="",time:String?=null,status:String="posted")=Entry(amount=25000,title=title,date="2026-11-10",sourceId=source,transactionRef=ref,transactionTime=time,status=status)
 @Test fun normalizedReferencesMatchAcrossSources(){assertEquals(EntryDuplicateKind.SAME_REFERENCE,entryDuplicate(entry(source="sms:a",ref="UPI Ref: 1234-5678-9012"),entry(source="import:b",ref="123456789012"))?.kind)}
 @Test fun differentReferencesOrKnownTimesAreDistinct(){assertNull(entryDuplicate(entry(ref="123456789012"),entry(ref="123456789013")));assertNull(entryDuplicate(entry(source="sms:a",time="09:30"),entry(time="10:30")))}
 @Test fun strongReferenceWinsOverBadDateOrTime(){assertEquals(EntryDuplicateKind.SAME_REFERENCE,entryDuplicate(entry(ref="AB1234567890",time="10:30"),entry(ref="AB1234567890",time="09:00").copy(date="2026-11-09"))?.kind)}
 @Test fun manualDescriptionCanMatchNamedBankPayeeWithoutMerging(){val match=entryDuplicate(entry("Transport"),entry("Santosh Kumar",source="sms:a"));assertEquals(EntryDuplicateKind.LIKELY,match?.kind);assertFalse(match!!.blocking);assertEquals(EntryDuplicateKind.LIKELY,entryDuplicate(entry("Transport",source="legacy:L:1"),entry("Santosh Kumar",source="sms:a"))?.kind)}
 @Test fun merchantVariantsArePossibleNotHardDuplicates(){assertEquals(EntryDuplicateKind.LIKELY,entryDuplicate(entry("Coffee at Blue Tokai",source="import:a"),entry("BLUE TOKAI PVT LTD",source="sms:b"))?.kind)}
 @Test fun unrelatedBankPayeesAreDistinctEvenWithSameAmount(){assertNull(entryDuplicate(entry("Blue Tokai",source="sms:a"),entry("Amazon India",source="import:b")))}
 @Test fun likelyExclusionIsRespectedButExactExclusionRemainsAcknowledged(){assertNull(entryDuplicate(entry(),entry(status="excluded")));assertEquals(EntryDuplicateKind.SAME_SOURCE,entryDuplicate(entry(source="sms:a"),entry(source="sms:a",status="excluded"))?.kind)}
 @Test fun ownRecordNeverMatchesItselfAndHardMatchBeatsEarlierLikely(){val self=entry().copy(id=1);assertNull(entryDuplicate(self,self));val candidate=entry(ref="123456789012");assertEquals(EntryDuplicateKind.SAME_REFERENCE,findEntryDuplicate(candidate,listOf(entry(),entry(ref="123456789012")))?.kind)}
 @Test fun shortMaskedAndGenericReferencesDoNotHardMatch(){assertNull(normalizedEntryReference("1234"));assertNull(normalizedEntryReference("XXXX12345678"));assertNull(normalizedEntryReference("000000000000"));assertNull(normalizedEntryReference("paymentreference"))}
}
