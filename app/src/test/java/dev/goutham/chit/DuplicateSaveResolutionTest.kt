package dev.goutham.chit

import org.junit.Assert.*
import org.junit.Test

class DuplicateSaveResolutionTest {
 private fun entry(title:String,amount:Long=10000,id:Long=0,source:String?=null)=Entry(id=id,amount=amount,title=title,date="2026-11-10",sourceId=source)
 @Test fun useExistingKeepsFirstInBatchAndEveryDistinctPayment(){
  val first=entry("Coffee");val repeated=entry("Coffee");val different=entry("Groceries",20000)
  val result=remainingAfterUsingExisting(listOf(first,repeated,different),listOf(repeated to EntryDuplicate(EntryDuplicateKind.LIKELY,first)),emptyList())
  assertEquals(2,result.size);assertTrue(result[0]===first);assertTrue(result[1]===different)
 }
 @Test fun diskAndInBatchConflictsRetainOneActualPaymentAndUnrelatedRows(){
  val disk=entry("Santosh",id=7,source="sms:a");val manual=entry("Transport");val repeated=entry("Transport");val distinct=entry("Groceries",20000)
  val conflicts=listOf(manual to EntryDuplicate(EntryDuplicateKind.LIKELY,disk),repeated to EntryDuplicate(EntryDuplicateKind.LIKELY,manual))
  val result=remainingAfterUsingExisting(listOf(manual,repeated,distinct),conflicts,listOf(disk))
  assertEquals(1,result.size);assertTrue(result.single()===distinct)
 }
 @Test fun equalValueRowsAreFilteredByIdentityRatherThanDataEquality(){
  val first=entry("Coffee");val second=first.copy()
  val result=remainingAfterUsingExisting(listOf(first,second),listOf(second to EntryDuplicate(EntryDuplicateKind.LIKELY,first)),emptyList())
  assertEquals(1,result.size);assertTrue(result.single()===first)
 }
 @Test fun missingOrChangedDiskMatchDoesNotSilentlyDiscardCandidate(){
  val disk=entry("Santosh",id=7,source="sms:a");val candidate=entry("Transport");val conflicts=listOf(candidate to EntryDuplicate(EntryDuplicateKind.LIKELY,disk))
  assertThrows(IllegalStateException::class.java){remainingAfterUsingExisting(listOf(candidate),conflicts,emptyList())}
  assertThrows(IllegalStateException::class.java){remainingAfterUsingExisting(listOf(candidate),conflicts,listOf(disk.copy(amount=20000)))}
 }
 @Test fun promptForAnotherBatchCannotDiscardAnEqualNewObject(){
  val disk=entry("Coffee",id=7);val candidate=entry("Coffee");val conflicts=listOf(candidate to EntryDuplicate(EntryDuplicateKind.LIKELY,disk))
  assertThrows(IllegalStateException::class.java){remainingAfterUsingExisting(listOf(candidate.copy()),conflicts,listOf(disk))}
 }
}
