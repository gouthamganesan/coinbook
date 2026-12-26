package dev.goutham.chit
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.json.JSONObject

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[34],manifest=Config.NONE)
class LedgerStoreTest {
 private lateinit var store:LedgerStore
 @Before fun setup(){val app=RuntimeEnvironment.getApplication();app.deleteDatabase("chit.db");store=LedgerStore(app)}
 @After fun close(){store.close()}
 @Test fun migrateRetainsBudgetPaletteAndEntries(){
  val ledger="""{"L":[{"id":1,"amt":250,"title":"Blue Tokai","cat":"coffee","type":"out","d":"2026-11-10T06:00:00Z"}],"R":[],"budget":30000}"""
  val root=JSONObject().put("ledger",ledger).put("theme","dark").put("wall","{\"h\":278,\"cx\":0.08}")
  store.migrate(root.toString());store.migrate(root.toString())
  assertEquals("3000000",store.readSetting("budget"));assertEquals("obsidian",store.readSetting("palette"));assertEquals("dark",store.readSetting("theme"));assertEquals(1,store.entries().size);assertEquals(25000L,store.entries().single().amount)
 }
 @Test fun deletedSmsDoesNotReturnOnRescan(){
  val sms=Sms("a","Rs250 spent","bank",1);assertTrue(store.enqueue(sms));store.finish(sms,Entry(amount=25000,title="Coffee",sourceId=sms.id),"done");store.delete(store.entries().single().id)
  assertFalse(store.enqueue(sms));assertNull(store.next());assertTrue(store.entries().isEmpty());assertEquals(1,store.count("done"))
 }
 @Test fun duplicateBankReferenceIsAcknowledgedWithoutAnotherEntry(){
  val s1=Sms("a","Rs250 spent UPI Ref 123456789012","bank",1);val s2=Sms("b","Rs250 debited UPI:123456789012","bank",2)
  for(s in listOf(s1,s2)){store.enqueue(s);store.finish(s,Entry(amount=25000,title="Coffee",sourceId=s.id,source=s.body),"done")}
  assertEquals(1,store.entries().size);assertEquals(1,store.entries().count{it.status=="posted"});assertEquals(2,store.count("done"))
 }
 @Test fun otpBodyIsNeverStored(){store.enqueue(Sms("otp","123456 is OTP for Rs250","bank",1));assertNull(store.next());assertEquals(1,store.count("ignored"));store.readableDatabase.rawQuery("SELECT body FROM messages WHERE id='otp'",null).use{it.moveToFirst();assertEquals("",it.getString(0))}}
 @Test fun queueSurvivesReopen(){store.enqueue(Sms("a","Rs250 spent","bank",1));store.close();store=LedgerStore(RuntimeEnvironment.getApplication());assertEquals("a",store.next()?.id)}
 @Test fun batchSaveRollsBackIfAnyEntryFails(){
  try{store.saveAll(listOf(Entry(amount=25000,title="Coffee"),Entry(amount=0,title="Invalid")));fail("Expected invalid amount to fail")}
  catch(_:android.database.sqlite.SQLiteConstraintException){}
  assertTrue(store.entries().isEmpty())
 }
 @Test fun reviewCanBeConfirmedExcludedAndRestored(){
  store.save(Entry(amount=25000,title="Transfer",status="review"));val original=store.entries().single()
  store.save(original.copy(status="posted"));assertEquals("posted",store.entries().single().status)
  store.save(original.copy(status="excluded"));assertEquals("excluded",store.entries().single().status)
  store.save(original.copy(status="posted"));assertEquals(1,store.entries().size)
 }
}
