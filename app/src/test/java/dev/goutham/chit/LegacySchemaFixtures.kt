package dev.goutham.chit

import android.content.Context
import android.database.sqlite.SQLiteDatabase

/** Real old schemas, rather than downgrading current tables with unsupported DROP COLUMN. */
internal fun legacyLedgerDatabase(context:Context,version:Int):SQLiteDatabase {
 val db=context.openOrCreateDatabase("chit.db",0,null)
 db.execSQL("CREATE TABLE settings (key TEXT PRIMARY KEY,value TEXT NOT NULL)")
 db.execSQL("CREATE TABLE messages (id TEXT PRIMARY KEY,body TEXT NOT NULL,sender TEXT NOT NULL,stamp INTEGER NOT NULL,state TEXT NOT NULL DEFAULT 'pending',reason TEXT NOT NULL DEFAULT '',attempts INTEGER NOT NULL DEFAULT 0)")
 db.execSQL("CREATE TABLE entries (id INTEGER PRIMARY KEY AUTOINCREMENT,amount INTEGER NOT NULL CHECK(amount>0),title TEXT NOT NULL,category TEXT NOT NULL,direction TEXT NOT NULL CHECK(direction IN ('in','out')),day TEXT NOT NULL,status TEXT NOT NULL,source_id TEXT UNIQUE,source TEXT NOT NULL,sender TEXT NOT NULL,note TEXT NOT NULL)")
 if(version>=2)db.execSQL("ALTER TABLE entries ADD COLUMN occurred_at INTEGER")
 db.execSQL("CREATE INDEX entries_day ON entries(day,status)")
 if(version>=3){
  db.execSQL("CREATE TABLE categories (id TEXT PRIMARY KEY,name TEXT NOT NULL,name_key TEXT NOT NULL UNIQUE,custom INTEGER NOT NULL CHECK(custom IN (0,1)))")
  for((id,name) in mapOf("coffee" to "Coffee")+categories)db.execSQL("INSERT INTO categories VALUES (?,?,?,0)",arrayOf(id,name,name.lowercase(java.util.Locale.ROOT)))
 }
 if(version>=4)for(column in listOf("transaction_time TEXT","payment_method TEXT NOT NULL DEFAULT ''","transaction_ref TEXT NOT NULL DEFAULT ''","details TEXT NOT NULL DEFAULT ''"))db.execSQL("ALTER TABLE entries ADD COLUMN $column")
 db.version=version
 return db
}
