package dev.goutham.chit

import android.database.sqlite.SQLiteDatabase
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[34],manifest=Config.NONE)
class IncomingSmsTest {
 @After fun clean(){RuntimeEnvironment.getApplication().deleteDatabase("chit.db")}
 @Test fun incomingGateRejectsOtpPromotionsBalanceAndFailedPayments(){
  assertTrue(incomingFinanceCandidate("Acct xx12 debited INR 250 at COFFEE. Avl Bal INR 12000"))
  assertTrue(incomingFinanceCandidate("Amt Sent Rs275 from HDFC to VPA shop@upi"))
  for(body in listOf("123456 is OTP for INR 250 payment","Offer: spend INR 250 and win cashback","INR 250 payment failed","Available balance INR 250","INR 250 will be debited tomorrow","Transaction alert: available balance INR 250"))assertFalse(body,incomingFinanceCandidate(body))
 }
 @Test fun versionOneUpgradePreservesLedgerAndBackfillsOnlyKnownSmsReceipt(){
  val app=RuntimeEnvironment.getApplication();app.deleteDatabase("chit.db")
  val db=app.openOrCreateDatabase("chit.db",0,null)
  db.execSQL("CREATE TABLE settings (key TEXT PRIMARY KEY,value TEXT NOT NULL)")
  db.execSQL("CREATE TABLE messages (id TEXT PRIMARY KEY,body TEXT NOT NULL,sender TEXT NOT NULL,stamp INTEGER NOT NULL,state TEXT NOT NULL DEFAULT 'pending',reason TEXT NOT NULL DEFAULT '',attempts INTEGER NOT NULL DEFAULT 0)")
  db.execSQL("CREATE TABLE entries (id INTEGER PRIMARY KEY AUTOINCREMENT,amount INTEGER NOT NULL,title TEXT NOT NULL,category TEXT NOT NULL,direction TEXT NOT NULL,day TEXT NOT NULL,status TEXT NOT NULL,source_id TEXT UNIQUE,source TEXT NOT NULL,sender TEXT NOT NULL,note TEXT NOT NULL)")
  db.execSQL("INSERT INTO settings VALUES ('budget','500000')")
  db.execSQL("INSERT INTO messages (id,body,sender,stamp) VALUES ('sms:known','','BANK',1794280200000)")
  for(source in listOf("sms:known","sms:missing","typed:old"))db.execSQL("INSERT INTO entries (amount,title,category,direction,day,status,source_id,source,sender,note) VALUES (25000,'Coffee','coffee','out','2026-11-10','posted',?,'','','')",arrayOf(source))
  db.version=1;db.close()
  LedgerStore(app).use{store->
   assertEquals("500000",store.readSetting("budget"))
   val rows=store.entries().associateBy{it.sourceId};assertEquals(3,rows.size)
   assertEquals(1794280200000L,rows.getValue("sms:known").occurredAt)
   assertNull(rows.getValue("sms:missing").occurredAt);assertNull(rows.getValue("typed:old").occurredAt)
   val row=rows.getValue("sms:known");store.save(row.copy(title="Edited coffee"));assertEquals(row.occurredAt,store.entries().first{it.id==row.id}.occurredAt)
  }
 }
 @Test fun incomingQueueDedupeAndReceiptTimestampSurviveReopen(){
  val app=RuntimeEnvironment.getApplication();app.deleteDatabase("chit.db")
  val sms=Sms(smsKey("INR250 debited",1794280200000),"INR250 debited","BANK",1794280200000)
  LedgerStore(app).use{store->assertTrue(store.enqueue(sms));assertFalse(store.enqueue(sms));store.finish(sms,Entry(amount=25000,title="Coffee",sourceId=sms.id,occurredAt=sms.timestamp),"done")}
  LedgerStore(app).use{store->assertFalse(store.enqueue(sms));assertEquals(sms.timestamp,store.entries().single().occurredAt);assertEquals(1,store.count("done"))}
 }
}
