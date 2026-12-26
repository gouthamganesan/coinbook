package dev.goutham.chit

import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[34],manifest=Config.NONE)
class LedgerSplitTest {
 private lateinit var store:LedgerStore
 @Before fun setup(){val app=RuntimeEnvironment.getApplication();app.deleteDatabase("chit.db");store=LedgerStore(app)}
 @After fun close(){store.close()}
 private val bank=Entry(amount=100001,title="Star Bazaar",category="groc",date="2026-11-10",status="review",sourceId="sms:a",source="Rs1000.01 paid UPI Ref 123456789012",sender="HDFCBK",note="From SMS",occurredAt=1234,transactionTime="18:45",paymentMethod="UPI",transactionRef="123456789012",details="weekly shop")
 private val food=SplitPart(66667,"Vegetables","groc")
 private val soap=SplitPart(33334,"Soap","shop")
 private fun add(e:Entry):Entry{val known=store.entries().map{it.id}.toSet();store.save(e,true);return store.entries().single{it.id !in known}}
 private fun parts()=store.splitParts(store.entries().first{it.splitId!=null}.splitId!!)
 private fun assertUndoes(change:()->LedgerUndo){
  val before=store.entries();val undo=change();val after=store.entries()
  assertNotEquals(before,after);assertTrue(store.undo(undo));assertEquals(before,store.entries())
  assertFalse("Undo must not apply twice",store.undo(undo));assertEquals(before,store.entries())
 }

 @Test fun splitKeepsTheOriginalRowAndCopiesPaymentFacts(){
  val original=add(bank);store.split(original.id,food,soap)
  val (a,b)=parts();assertEquals(2,store.entries().size)
  assertEquals(original.copy(amount=66667,title="Vegetables",status="posted",splitId=a.splitId,splitTotal=100001,splitTitle="Star Bazaar",splitCategory="groc"),a)
  assertEquals(a.copy(id=b.id,amount=33334,title="Soap",category="shop",sourceId="sms:a#2",note=""),b)
  assertTrue(b.id>a.id);assertEquals(100001L,a.amount+b.amount);assertEquals(100001L,a.paid);assertEquals(100001L,b.paid)
 }
 @Test fun typedPartsHaveNoSourceIdAndExcludedOriginalsArePosted(){
  val original=add(bank.copy(sourceId=null,status="excluded"));store.split(original.id,food,soap)
  assertEquals(listOf(null,null),parts().map{it.sourceId});assertEquals(listOf("posted","posted"),parts().map{it.status})
 }
 @Test fun invalidAmountsWriteNothing(){
  val original=add(bank);val before=store.entries()
  for((a,b) in listOf(66667L to 33333L,66667L to 33335L,100001L to 0L,100002L to -1L,Long.MAX_VALUE to Long.MAX_VALUE))assertThrows(IllegalArgumentException::class.java){store.split(original.id,food.copy(amount=a),soap.copy(amount=b))}
  assertThrows(IllegalStateException::class.java){store.split(999,food,soap)}
  assertEquals(before,store.entries())
 }
 @Test fun failureOnTheSecondRowRollsBackTheFirst(){
  val original=add(bank);add(Entry(amount=500,title="Taken",date="2026-10-01",sourceId="sms:a#2"));val before=store.entries()
  assertThrows(android.database.sqlite.SQLiteConstraintException::class.java){store.split(original.id,food,soap)};assertEquals(before,store.entries())
 }
 @Test fun splittingReviewRunsTheConfirmationDuplicateCheck(){
  add(Entry(amount=100001,title="Groceries",date="2026-11-10"));val review=add(bank);val before=store.entries()
  assertFalse(assertThrows(EntryDuplicateException::class.java){store.split(review.id,food,soap)}.duplicate.blocking);assertEquals(before,store.entries())
  store.split(review.id,food,soap,true);assertEquals(3,store.entries().size)
 }
 @Test fun strongMatchBlocksSplittingReviewButPostedOriginalNeedsNoCheck(){
  val posted=add(bank.copy(status="posted"))
  store.writableDatabase.execSQL("INSERT INTO entries(amount,title,category,direction,day,status,source_id,source,sender,note,transaction_ref) VALUES(100001,'Star Bazaar','groc','out','2026-11-10','review','sms:b','','','','123456789012')")
  val review=store.entries().first{it.sourceId=="sms:b"}
  assertTrue(assertThrows(EntryDuplicateException::class.java){store.split(review.id,food,soap,true)}.duplicate.blocking)
  store.split(posted.id,food,soap);assertEquals(2,parts().size)
 }
 @Test fun resplitFromEitherPartKeepsOriginalValuesAndEachStatus(){
  val original=add(bank);store.split(original.id,food,soap);store.save(parts()[1].copy(status="excluded"));val id=parts()[0].splitId
  for(part in 0..1){
   store.split(parts()[part].id,SplitPart(1L+part,"Tea","coffee"),SplitPart(100000L-part,"Friend","people"))
   val (a,b)=parts();assertEquals(2,store.entries().size);assertEquals(original.id,a.id)
   assertEquals(listOf(1L+part,100000L-part),listOf(a.amount,b.amount));assertEquals(listOf("Tea","Friend"),listOf(a.title,b.title));assertEquals(listOf("posted","excluded"),listOf(a.status,b.status))
   for(e in listOf(a,b)){assertEquals(id,e.splitId);assertEquals(100001L,e.splitTotal);assertEquals("Star Bazaar",e.splitTitle);assertEquals("groc",e.splitCategory)}
  }
 }
 @Test fun joinRestoresTheOriginalPayment(){
  val original=add(bank);store.split(original.id,food,soap);store.save(parts()[0].copy(status="excluded"));store.join(parts()[0].splitId!!)
  assertEquals(original.copy(status="posted"),store.entries().single())
 }
 @Test fun joinStaysExcludedOnlyWhenBothPartsWere(){
  val original=add(bank);store.split(original.id,food,soap);parts().forEach{store.save(it.copy(status="excluded"))};val id=parts()[0].splitId!!;store.join(id)
  assertEquals(original.copy(status="excluded"),store.entries().single());assertThrows(IllegalStateException::class.java){store.join(id)}
 }
 @Test fun partEditsMirrorPaymentFactsButNotTitleCategoryOrStatus(){
  store.split(add(bank).id,food,soap);val (a,b)=parts()
  store.save(b.copy(title="Shampoo",category="health",status="excluded",date="2026-11-09",direction="in",transactionTime="09:30",paymentMethod="Card",transactionRef="999912345678"))
  assertEquals(a.copy(date="2026-11-09",direction="in",transactionTime="09:30",paymentMethod="Card",transactionRef="999912345678"),parts()[0])
  assertEquals("Shampoo",parts()[1].title);assertEquals("excluded",parts()[1].status)
 }
 @Test fun partAmountDeleteAndStaleSplitEditsAreRefused(){
  val original=add(bank);store.split(original.id,food,soap);val before=store.entries();val (a,b)=parts()
  for(bad in listOf(a.copy(amount=1),b.copy(amount=1),original.copy(title="Stale"),a.copy(splitTotal=5),a.copy(id=0,sourceId=null)))assertThrows(IllegalArgumentException::class.java){store.save(bad,true)}
  for(part in listOf(a,b))assertThrows(IllegalArgumentException::class.java){store.delete(part.id)}
  assertThrows(IllegalArgumentException::class.java){store.saveAll(listOf(a.copy(date="2026-11-08"),b.copy(date="2026-11-07")))}
  assertEquals(before,store.entries())
  store.join(a.splitId!!);assertThrows(IllegalArgumentException::class.java){store.save(a)}
  store.delete(original.id);assertTrue(store.entries().isEmpty())
 }
 @Test fun fullAmountIsCaughtAgainstASplitButOnePartsAmountIsNot(){
  store.split(add(bank.copy(sourceId=null,source="",transactionRef="",transactionTime=null)).id,food,soap)
  assertNull(entryDuplicate(parts()[0],parts()[1]))
  assertEquals(EntryDuplicateKind.LIKELY,assertThrows(EntryDuplicateException::class.java){store.save(bank.copy(status="posted"))}.duplicate.kind)
  assertEquals(EntryDuplicateKind.LIKELY,assertThrows(EntryDuplicateException::class.java){store.save(Entry(amount=100001,title="Star Bazaar",date="2026-11-10"))}.duplicate.kind)
  store.save(Entry(amount=66667,title="Vegetables",date="2026-11-10"));store.save(Entry(amount=33334,title="Soap",date="2026-11-10",sourceId="sms:z"));assertEquals(4,store.entries().size)
 }
 @Test fun laterBankMessageIsCaughtAgainstASplit(){
  store.split(add(bank.copy(sourceId=null,source="",transactionTime=null)).id,food,soap)
  fun receive(id:String,ref:String){val sms=Sms(id,"Rs1000.01 paid","BANK",1);store.enqueue(sms);store.finish(sms,bank.copy(status="posted",sourceId=id,source=sms.body,transactionRef=ref),"done")}
  receive("sms:same","123456789012");assertEquals(2,store.entries().size)
  receive("sms:likely","");assertEquals("review",store.entries().single{it.sourceId=="sms:likely"}.status)
 }
 @Test fun oneExcludedPartStillGuardsAgainstARepeat(){
  store.split(add(bank.copy(transactionRef="",source="")).id,food,soap);store.save(parts()[0].copy(status="excluded"))
  assertThrows(EntryDuplicateException::class.java){store.save(Entry(amount=100001,title="Groceries",date="2026-11-10"))}
 }
 @Test fun mirroredDateChecksThePostedSiblingOnce(){
  add(Entry(amount=100001,title="Groceries",date="2026-11-09"));store.split(add(bank).id,food,soap);store.save(parts()[0].copy(status="excluded"))
  val before=store.entries()
  assertEquals(1,assertThrows(EntryDuplicateException::class.java){store.save(parts()[0].copy(date="2026-11-09"))}.conflicts.size)
  assertEquals(1,assertThrows(EntryDuplicateException::class.java){store.save(parts()[1].copy(date="2026-11-09"))}.conflicts.size);assertEquals(before,store.entries())
 }
 @Test fun dismissingASplitCandidateExcludesTheWholePayment(){
  val kept=add(Entry(amount=100001,title="Groceries",date="2026-11-10"));store.split(add(bank).id,food,soap,true)
  assertUndoes{store.dismissDuplicate(parts()[1].id,kept.id)}
  store.dismissDuplicate(parts()[1].id,kept.id);assertEquals(listOf("excluded","excluded"),parts().map{it.status})
 }
 @Test fun everyChangeCanBeUndoneExactly(){
  val typed=add(Entry(amount=5000,title="Tea",date="2026-11-01"));val original=add(bank)
  assertUndoes{store.save(Entry(amount=700,title="New",date="2026-11-02"))}
  assertUndoes{store.save(typed.copy(amount=6000,note="edited"))}
  assertUndoes{store.saveAll(listOf(typed.copy(title="Chai"),Entry(amount=1,title="One"),Entry(amount=2,title="Two")))}
  assertUndoes{store.delete(original.id)}
  assertUndoes{store.split(original.id,food,soap)}
  store.split(original.id,food,soap)
  assertUndoes{store.split(original.id,soap,food)}
  assertUndoes{store.save(parts()[1].copy(date="2026-11-05"))}
  assertUndoes{store.join(parts()[0].splitId!!)}
  assertEquals(100001L,parts().sumOf{it.amount})
 }
 @Test fun dismissCanBeUndone(){
  val kept=add(Entry(amount=100001,title="Groceries",date="2026-11-10"));val review=add(bank);assertUndoes{store.dismissDuplicate(review.id,kept.id)}
 }
 @Test fun undoBypassesDuplicateChecks(){
  val first=add(bank.copy(status="posted",transactionRef="",source=""));val undo=store.delete(first.id);add(Entry(amount=100001,title="Groceries",date="2026-11-10"))
  assertTrue(store.undo(undo));assertEquals(2,store.entries().size)
 }
 @Test fun staleUndoWritesNothing(){
  val original=add(bank);val split=store.split(original.id,food,soap);store.save(parts()[1].copy(title="Changed"));var before=store.entries()
  assertFalse(store.undo(split));assertEquals(before,store.entries())
  store.join(parts()[0].splitId!!);val deleted=store.delete(original.id);add(bank.copy(title="Same source again"));before=store.entries()
  assertFalse(store.undo(deleted));assertEquals(before,store.entries())
  val created=store.save(Entry(amount=9,title="Nine"));store.delete(store.entries().single{it.title=="Nine"}.id);before=store.entries()
  assertFalse(store.undo(created));assertEquals(before,store.entries())
 }
 @Test fun undoIgnoresUnrelatedChanges(){
  val original=add(bank);val split=store.split(original.id,food,soap);val other=add(Entry(amount=9,title="Nine"))
  assertTrue(store.undo(split));assertEquals(setOf(original,other),store.entries().toSet())
 }
 @Test fun csvEndsWithTheOriginalTotalForPartsOnly(){
  store.split(add(bank).id,food,soap);add(Entry(amount=500,title="Tea",date="2026-10-01"))
  val lines=store.csv().lines();assertTrue(lines[0].endsWith(",details,split_of"))
  assertEquals(2,lines.count{it.endsWith(",\"1000.01\"")});assertTrue(lines.last().endsWith(",\"\""));assertTrue(lines.any{"\"333.34\"" in it&&"\"SMS\"" in it})
 }
 @Test fun splitSurvivesReopen(){
  store.split(add(bank).id,food,soap);val before=store.entries();store.close();store=LedgerStore(RuntimeEnvironment.getApplication());assertEquals(before,store.entries())
 }

 private fun schema(db:android.database.sqlite.SQLiteDatabase)=db.rawQuery("PRAGMA table_info(entries)",null).use{c->buildList{while(c.moveToNext())add(listOf(c.getString(1),c.getString(2),c.getString(3),c.getString(4)))}}.toSet()
 @Test fun everyOldVersionUpgradesWithAllRowsIntact(){
  val app=RuntimeEnvironment.getApplication();val fresh=schema(store.readableDatabase)
  for(version in 1..4){
   store.close();app.deleteDatabase("chit.db")
   legacyLedgerDatabase(app,version).use{db->
    db.execSQL("INSERT INTO settings VALUES ('budget','750000')")
    db.execSQL("INSERT INTO messages(id,body,sender,stamp) VALUES ('sms:b','Rs1 spent','BANK',777)")
    val rows=listOf(listOf(3,100001,"Star Bazaar","groc","out","2026-11-03","posted","sms:b"),listOf(5,1,"Paisa","other","in","2026-11-04","review",null),listOf(8,25050,"Import","eat","out","2026-10-01","posted","import:x"),listOf(9,33333,"Old","rent","out","2025-01-31","excluded","legacy:L:1"))
    for(r in rows)db.execSQL("INSERT INTO entries(id,amount,title,category,direction,day,status,source_id,source,sender,note) VALUES (?,?,?,?,?,?,?,?,'text','from','n')",r.toTypedArray<Any?>())
    if(version>=2)db.execSQL("UPDATE entries SET occurred_at=777 WHERE id=3")
    if(version>=4)db.execSQL("UPDATE entries SET transaction_time='18:45',payment_method='UPI',transaction_ref='REF12345',details='d' WHERE id=3")
   }
   store=LedgerStore(app);val upgraded=store.entries().sortedBy{it.id}
   fun old(id:Long,amount:Long,title:String,category:String,direction:String,day:String,status:String,source:String?)=Entry(id,amount,title,category,direction,day,status,source,"text","from","n")
   val star=old(3,100001,"Star Bazaar","groc","out","2026-11-03","posted","sms:b").copy(occurredAt=777)
   assertEquals("v$version",listOf(if(version>=4)star.copy(transactionTime="18:45",paymentMethod="UPI",transactionRef="REF12345",details="d")else star,old(5,1,"Paisa","other","in","2026-11-04","review",null),old(8,25050,"Import","eat","out","2026-10-01","posted","import:x"),old(9,33333,"Old","rent","out","2025-01-31","excluded","legacy:L:1")),upgraded)
   assertEquals(5,store.readableDatabase.version);assertEquals("750000",store.readSetting("budget"));assertEquals("sms:b",store.next()?.id);assertEquals(fresh,schema(store.readableDatabase))
   store.split(3,food,soap);store.join(parts()[0].splitId!!);assertEquals(upgraded,store.entries().sortedBy{it.id})
  }
 }
}
