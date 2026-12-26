package dev.goutham.chit

import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[34],manifest=Config.NONE)
class TransactionFieldsStoreTest {
 @Before fun setup(){RuntimeEnvironment.getApplication().deleteDatabase("chit.db")}
 @After fun clean(){RuntimeEnvironment.getApplication().deleteDatabase("chit.db")}
 @Test fun versionThreeUpgradePreservesLedgerSettingsAndCategories(){
  val app=RuntimeEnvironment.getApplication();var custom=""
  custom="custom:legacy"
  legacyLedgerDatabase(app,3).use{db->
   db.execSQL("INSERT INTO categories VALUES (?,'Team lunches','team lunches',1)",arrayOf(custom))
   db.execSQL("INSERT INTO settings VALUES ('budget','750000')")
   db.execSQL("INSERT INTO entries (amount,title,category,direction,day,status,source_id,source,sender,note,occurred_at) VALUES (25000,'Coffee',?,'out','2026-11-03','posted','sms:known','','','',1234)",arrayOf(custom))
  }
  LedgerStore(app).use{store->
   val entry=store.entries().single();assertEquals(25000L,entry.amount);assertEquals(custom,entry.category);assertEquals(1234L,entry.occurredAt)
   assertNull(entry.transactionTime);assertEquals("",entry.paymentMethod);assertEquals("",entry.transactionRef);assertEquals("",entry.details)
   assertEquals("Team lunches",store.categoryMap()[custom]);assertEquals("750000",store.readSetting("budget"))
  }
 }
 @Test fun exactImportsAreIdempotentAndNewRowsCommitAtomically(){
  LedgerStore(RuntimeEnvironment.getApplication()).use{store->
   val first=Entry(amount=25050,title="Coffee",sourceId="import:one")
   assertEquals(1,store.saveNewImports(listOf(first)));assertEquals(0,store.saveNewImports(listOf(first.copy(title="Changed model wording"))))
   assertThrows(android.database.sqlite.SQLiteConstraintException::class.java){store.saveNewImports(listOf(Entry(amount=50000,title="Valid",sourceId="import:two"),Entry(amount=0,title="Invalid",sourceId="import:three")))}
   assertEquals(1,store.entries().size);assertEquals("Coffee",store.entries().single().title)
   assertEquals(1,store.saveNewImports(listOf(first,Entry(amount=50000,title="New",sourceId="import:two"))));assertEquals(2,store.entries().size)
  }
 }
 @Test fun csvPreservesPaiseAndShowsImportAndLegacySources(){
  LedgerStore(RuntimeEnvironment.getApplication()).use{store->
   store.save(Entry(amount=25050,title="Coffee",sourceId="import:test",transactionTime="18:45",paymentMethod="UPI",transactionRef="ABC12345",details="office lunch"))
   store.save(Entry(amount=15025,title="Old coffee",sourceId="legacy:test"))
   val exported=store.csv()
   assertTrue(exported.contains("\"250.50\""));assertTrue(exported.contains("\"150.25\""))
   assertTrue(exported.contains("\"import\""));assertTrue(exported.contains("\"legacy\""))
   assertTrue(exported.contains("\"18:45\""));assertTrue(exported.contains("\"office lunch\""))
  }
 }
 @Test fun extractedFieldsPersistThroughSaveReopenAndEdits(){
  val app=RuntimeEnvironment.getApplication()
  LedgerStore(app).use{it.save(Entry(amount=1500000,title="Rent",date="2026-11-03",transactionTime="18:45",paymentMethod="UPI",transactionRef="ABC12345",details="November rent"))}
  LedgerStore(app).use{store->val entry=store.entries().single();assertEquals("2026-11-03",entry.date);assertEquals("18:45",entry.transactionTime);assertEquals("UPI",entry.paymentMethod);assertEquals("ABC12345",entry.transactionRef);assertEquals("November rent",entry.details);store.save(entry.copy(details="Office rent"))}
  LedgerStore(app).use{assertEquals("Office rent",it.entries().single().details)}
 }
}
