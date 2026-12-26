package dev.goutham.chit

import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[34],manifest=Config.NONE)
class LedgerDuplicatesTest {
 private lateinit var store:LedgerStore
 @Before fun setup(){val context=RuntimeEnvironment.getApplication();context.deleteDatabase("chit.db");store=LedgerStore(context)}
 @After fun close(){store.close()}
 private fun row(title:String="Coffee",source:String?=null,ref:String="",status:String="posted")=Entry(amount=25000,title=title,date="2026-11-10",sourceId=source,transactionRef=ref,status=status)
 @Test fun strongReferenceCannotBeOverriddenAcrossSources(){store.save(row(source="sms:a",ref="123456789012"));assertThrows(EntryDuplicateException::class.java){store.save(row(source="import:b",ref="1234-5678-9012"),true)};assertEquals(1,store.entries().size)}
 @Test fun likelyConflictHasExplicitOverrideAndPreservesReview(){store.save(row(source="sms:a",status="review"));val error=assertThrows(EntryDuplicateException::class.java){store.save(row("Transport"))};assertEquals(EntryDuplicateKind.LIKELY,error.duplicate.kind);assertEquals("review",store.entries().single().status);store.save(row("Transport"),true);assertEquals(2,store.entries().size);assertEquals(1,store.entries().count{it.status=="posted"})}
 @Test fun wholeBatchListsAllConflictsAndWritesNothing(){store.save(row(source="sms:a"));store.save(row("Shop",source="sms:b").copy(amount=50000));val exception=assertThrows(EntryDuplicateException::class.java){store.saveAll(listOf(row("Auto"),row("Groceries").copy(amount=50000)))};assertEquals(2,exception.conflicts.size);assertEquals(2,store.entries().size)}
 @Test fun duplicateInsideNewBatchRollsBackEverything(){assertThrows(EntryDuplicateException::class.java){store.saveAll(listOf(row(ref="123456789012"),row(ref="123456789012")),true)};assertTrue(store.entries().isEmpty())}
 @Test fun earlierImportsStillBlockStrongMatchesAndWarnOnLikelyOnes(){store.save(row(source="import:a",ref="123456789012"));assertThrows(EntryDuplicateException::class.java){store.save(row(source="sms:a",ref="123456789012"),true)};assertEquals(EntryDuplicateKind.LIKELY,assertThrows(EntryDuplicateException::class.java){store.save(row("Transport"))}.duplicate.kind);assertEquals(1,store.entries().size)}
 @Test fun smsAcknowledgesStrongDuplicateAndQueuesLikelyDuplicate(){store.save(row("Transport",ref="123456789012"));val same=Sms("sms:a","Rs250 paid UPI Ref 123456789012","BANK",1);store.enqueue(same);store.finish(same,row(source=same.id,ref="123456789012"),"done");assertEquals(1,store.entries().size);assertEquals(1,store.count("done"));val possible=Sms("sms:b","Rs250 paid to Santosh","BANK",2);store.enqueue(possible);store.finish(possible,row("Santosh Kumar",source=possible.id),"done");assertEquals("review",store.entries().first{it.sourceId==possible.id}.status)}
 private fun receive(id:String,sender:String,title:String,ref:String="",status:String="posted"){val s=Sms("sms:$id","Rs250 $title",sender,1);store.enqueue(s);store.finish(s,row(title,s.id,ref,status).copy(sender=sender,source=s.body),"done")}
 private fun find(id:String)=store.entries().single{it.sourceId=="sms:$id"}
 @Test fun aShopMessageAfterTheBanksIsTaggedAndLinked(){
  receive("bank","AD-HDFCBK-S","CORNER BOOKS","123456789012");receive("shop","AX-CORNER-S","Corner Books",status="review")
  assertEquals("posted",find("bank").status);assertEquals("excluded",find("shop").status);assertEquals(find("bank"),originalOf(find("shop"),store.entries()))
 }
 @Test fun theBanksMessageReplacesAWaitingShopMessage(){
  receive("shop","AX-CORNER-S","Corner Books",status="review");receive("bank","AD-HDFCBK-S","CORNER BOOKS","123456789012")
  assertEquals("posted",find("bank").status);assertEquals(find("bank").id,originalOf(find("shop"),store.entries())?.id)
 }
 @Test fun aCountedEntryStaysTheOriginal(){
  store.save(row("Corner Books"));receive("bank","AD-HDFCBK-S","CORNER BOOKS","123456789012")
  assertEquals("excluded",find("bank").status);assertEquals(1,store.entries().count{it.status=="posted"})
 }
 @Test fun doubtfulRepeatsAreStillAsked(){
  receive("a","AD-HDFCBK-S","CORNER BOOKS");receive("b","AD-HDFCBK-S","CORNER BOOKS");assertEquals("review",find("b").status)
  receive("c","AX-CORNER-S","Something Else");assertEquals("posted",find("c").status);assertNull(originalOf(find("b"),store.entries()))
 }
 @Test fun ownEditsAndExcludedIntentRemainPossible(){store.save(row(source="sms:a"));val original=store.entries().single();store.save(original.copy(title="Better description"));store.save(original.copy(status="excluded"));store.save(row("Transport"));assertEquals(2,store.entries().size);assertEquals("excluded",store.entries().first{it.id==original.id}.status)}
 @Test fun oldStrongDuplicatesCanStillBeExcluded(){val one=row(source="sms:a",ref="123456789012");store.save(one);val db=store.writableDatabase;db.execSQL("INSERT INTO entries(amount,title,category,direction,day,status,source_id,source,sender,note,transaction_ref) VALUES(25000,'Coffee','coffee','out','2026-11-10','review','sms:b','','','','123456789012')");val duplicate=store.entries().first{it.sourceId=="sms:b"};store.save(duplicate.copy(status="excluded"));assertEquals("excluded",store.entries().first{it.sourceId=="sms:b"}.status)}
 @Test fun useExistingExcludesOnlyCandidateAndKeepsSourceEvidence(){
  store.save(row("Transport"));val original=store.entries().single()
  val sms=Sms("sms:candidate","INR250 paid to Santosh","BANK",1);store.enqueue(sms);store.finish(sms,row("Santosh Kumar",source=sms.id).copy(source=sms.body),"done")
  val candidate=store.entries().first{it.sourceId==sms.id};store.dismissDuplicate(candidate.id,original.id)
  val resolved=store.entries().first{it.id==candidate.id};assertEquals("excluded",resolved.status);assertEquals(candidate.source,resolved.source);assertEquals(candidate.sourceId,resolved.sourceId);assertTrue(resolved.note.startsWith("Duplicate of an existing entry"));assertEquals(original,store.entries().first{it.id==original.id});assertEquals(1,store.count("done"))
 }
 @Test fun useExistingRefusesChangedMatchWithoutChangingEitherEntry(){
  store.save(row("Transport"));val original=store.entries().single();store.save(row("Santosh Kumar",source="sms:candidate",status="review"),true);val candidate=store.entries().first{it.sourceId=="sms:candidate"}
  store.save(original.copy(amount=30000));val before=store.entries()
  assertThrows(IllegalStateException::class.java){store.dismissDuplicate(candidate.id,original.id)};assertEquals(before,store.entries());assertThrows(IllegalArgumentException::class.java){store.dismissDuplicate(original.id,original.id)}
 }
}
