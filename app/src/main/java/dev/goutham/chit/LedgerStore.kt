package dev.goutham.chit

import android.content.*
import android.database.sqlite.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import org.json.*

class LedgerStore(context:Context):SQLiteOpenHelper(context,"chit.db",null,4) {
 val revision=MutableStateFlow(0)
 override fun onConfigure(db:SQLiteDatabase){db.setForeignKeyConstraintsEnabled(true);db.enableWriteAheadLogging()}
 override fun onCreate(db:SQLiteDatabase){
  db.execSQL("CREATE TABLE settings (key TEXT PRIMARY KEY, value TEXT NOT NULL)")
  db.execSQL("CREATE TABLE messages (id TEXT PRIMARY KEY, body TEXT NOT NULL,sender TEXT NOT NULL,stamp INTEGER NOT NULL,state TEXT NOT NULL DEFAULT 'pending',reason TEXT NOT NULL DEFAULT '',attempts INTEGER NOT NULL DEFAULT 0)")
  db.execSQL("CREATE TABLE entries (id INTEGER PRIMARY KEY AUTOINCREMENT,amount INTEGER NOT NULL CHECK(amount>0), title TEXT NOT NULL,category TEXT NOT NULL,direction TEXT NOT NULL CHECK(direction IN ('in','out')),day TEXT NOT NULL,status TEXT NOT NULL,source_id TEXT UNIQUE,source TEXT NOT NULL,sender TEXT NOT NULL,note TEXT NOT NULL,occurred_at INTEGER,transaction_time TEXT,payment_method TEXT NOT NULL DEFAULT '',transaction_ref TEXT NOT NULL DEFAULT '',details TEXT NOT NULL DEFAULT '')")
  db.execSQL("CREATE INDEX entries_day ON entries(day,status)")
  createCategories(db)
 }
 override fun onUpgrade(db:SQLiteDatabase,oldVersion:Int,newVersion:Int){
  if(oldVersion<2){
   db.execSQL("ALTER TABLE entries ADD COLUMN occurred_at INTEGER")
   db.execSQL("UPDATE entries SET occurred_at=(SELECT stamp FROM messages WHERE messages.id=entries.source_id) WHERE source_id LIKE 'sms:%'")
  }
  if(oldVersion<3){
   createCategories(db)
   // Resolve only unconfirmed, uncategorized merchant hints. Never post or rewrite confirmed entries.
   db.rawQuery("SELECT id,title FROM entries WHERE status='review' AND category='other'",null).use{cursor->
    val corrections=buildList<Pair<Long,String>>{while(cursor.moveToNext())merchantCategoryHint(cursor.getString(1))?.let{add(cursor.getLong(0) to it)}}
    corrections.forEach{(id,category)->db.execSQL("UPDATE entries SET category=? WHERE id=? AND status='review' AND category='other'",arrayOf<Any>(category,id))}
   }
  }
  if(oldVersion<4){
   db.execSQL("ALTER TABLE entries ADD COLUMN transaction_time TEXT")
   db.execSQL("ALTER TABLE entries ADD COLUMN payment_method TEXT NOT NULL DEFAULT ''")
   db.execSQL("ALTER TABLE entries ADD COLUMN transaction_ref TEXT NOT NULL DEFAULT ''")
   db.execSQL("ALTER TABLE entries ADD COLUMN details TEXT NOT NULL DEFAULT ''")
  }
 }
 private fun createCategories(db:SQLiteDatabase){
  db.execSQL("CREATE TABLE categories (id TEXT PRIMARY KEY,name TEXT NOT NULL,name_key TEXT NOT NULL UNIQUE,custom INTEGER NOT NULL CHECK(custom IN (0,1)))")
  for((id,name) in categories)db.insertOrThrow("categories",null,ContentValues().apply{put("id",id);put("name",name);put("name_key",name.lowercase(java.util.Locale.ROOT));put("custom",0)})
 }
 fun categoryMap():Map<String,String> = readableDatabase.rawQuery("SELECT id,name FROM categories ORDER BY custom,rowid",null).use{c->linkedMapOf<String,String>().apply{while(c.moveToNext())put(c.getString(0),c.getString(1))}}
 fun addCategory(rawName:String):String {
  val name=cleanCategoryName(rawName);val id="custom:"+java.util.UUID.randomUUID().toString()
  try{writableDatabase.insertOrThrow("categories",null,ContentValues().apply{put("id",id);put("name",name);put("name_key",name.lowercase(java.util.Locale.ROOT));put("custom",1)})}
  catch(_:SQLiteConstraintException){throw IllegalArgumentException("A category with that name already exists")}
  changed();return id
 }
 fun renameCategory(id:String,rawName:String){
  val name=cleanCategoryName(rawName)
  try{check(writableDatabase.update("categories",ContentValues().apply{put("name",name);put("name_key",name.lowercase(java.util.Locale.ROOT))},"id=? AND custom=1",arrayOf(id))==1){"Only your custom categories can be renamed"}}
  catch(_:SQLiteConstraintException){throw IllegalArgumentException("A category with that name already exists")}
  changed()
 }
 fun changed(){revision.update{it+1}}
 fun readSetting(k:String,default:String=""):String=readableDatabase.rawQuery("SELECT value FROM settings WHERE key=?",arrayOf(k)).use{if(it.moveToFirst())it.getString(0) else default}
 fun setting(k:String,v:String){writableDatabase.insertWithOnConflict("settings",null,ContentValues().apply{put("key",k);put("value",v)},SQLiteDatabase.CONFLICT_REPLACE);changed()}
 fun entries():List<Entry> =entries(readableDatabase)
 private fun entries(db:SQLiteDatabase):List<Entry> =db.rawQuery("SELECT id,amount,title,category,direction,day,status,source_id,source,sender,note,occurred_at,transaction_time,payment_method,transaction_ref,details FROM entries ORDER BY day DESC,id DESC",null).use{c->buildList{while(c.moveToNext()) add(Entry(c.getLong(0),c.getLong(1),c.getString(2),c.getString(3),c.getString(4),c.getString(5),c.getString(6),c.getString(7),c.getString(8),c.getString(9),c.getString(10),if(c.isNull(11))null else c.getLong(11),c.getString(12),c.getString(13),c.getString(14),c.getString(15)))}}
 private fun values(e:Entry)=ContentValues().apply{put("amount",e.amount);put("title",e.title);put("category",e.category);put("direction",e.direction);put("day",e.date);put("status",e.status);put("source_id",e.sourceId);put("source",e.source);put("sender",e.sender);put("note",e.note);if(e.occurredAt==null)putNull("occurred_at") else put("occurred_at",e.occurredAt);put("transaction_time",e.transactionTime);put("payment_method",e.paymentMethod);put("transaction_ref",e.transactionRef);put("details",e.details)}
 /** User-approved likely duplicates may be saved; strong source/reference identity cannot be overridden. */
 fun save(e:Entry,allowLikelyDuplicates:Boolean=false){saveAll(listOf(e),allowLikelyDuplicates)}
 private fun writeEntry(db:SQLiteDatabase,e:Entry){
  if(e.id==0L)db.insertOrThrow("entries",null,values(e))
  else check(db.update("entries",values(e),"id=?",arrayOf(e.id.toString()))==1){"Entry no longer exists"}
 }
 private fun batchConflicts(rows:List<Entry>,existing:List<Entry>):List<Pair<Entry,EntryDuplicate>> {
  val virtual=existing.toMutableList();val conflicts=mutableListOf<Pair<Entry,EntryDuplicate>>()
  for(entry in rows){
   val original=existing.firstOrNull{entry.id>0&&it.id==entry.id}
   // Metadata edits do not create another payment. Confirmation/restoration or identity changes do.
   val unchangedPostedIdentity=original!=null&&original.status=="posted"&&entry.status=="posted"&&original.amount==entry.amount&&original.direction==entry.direction&&original.date==entry.date&&original.sourceId==entry.sourceId&&entryReference(original)==entryReference(entry)&&original.transactionTime==entry.transactionTime
   val nonPostingEdit=original!=null&&entry.status!="posted"
   if(!nonPostingEdit&&!unchangedPostedIdentity)findEntryDuplicate(entry,virtual)?.let{conflicts.add(entry to it)}
   if(entry.id>0)virtual.removeAll{it.id==entry.id}
   virtual.add(entry)
  }
  return conflicts
 }
 fun saveAll(entries:List<Entry>,allowLikelyDuplicates:Boolean=false){
  val db=writableDatabase;db.beginTransaction()
  try{
   val conflicts=batchConflicts(entries,entries(db))
   val blocked=conflicts.firstOrNull{it.second.blocking}?:conflicts.firstOrNull().takeIf{!allowLikelyDuplicates}
   if(blocked!=null)throw EntryDuplicateException(blocked.first,blocked.second,conflicts)
   entries.forEach{writeEntry(db,it)};db.setTransactionSuccessful()
  }finally{db.endTransaction()}
  changed()
 }
 /** Rechecks every identity inside one write transaction; likely conflicts roll the whole batch back. */
 fun saveNewImports(entries:List<Entry>,allowLikelyDuplicates:Boolean=false):Int {
  require(entries.all{it.id==0L&&it.sourceId?.startsWith("import:")==true}){"Invalid imported entry identity"}
  val db=writableDatabase;var inserted=0;db.beginTransaction()
  try{
   val virtual=entries(db).toMutableList();val pending=mutableListOf<Entry>();val conflicts=mutableListOf<Pair<Entry,EntryDuplicate>>()
   for(entry in entries){
    val duplicate=findEntryDuplicate(entry,virtual)
    if(duplicate?.blocking==true)continue
    if(duplicate!=null)conflicts.add(entry to duplicate)
    pending.add(entry);virtual.add(entry)
   }
   if(conflicts.isNotEmpty()&&!allowLikelyDuplicates){val first=conflicts.first();throw EntryDuplicateException(first.first,first.second,conflicts)}
   pending.forEach{writeEntry(db,it);inserted++}
   db.setTransactionSuccessful()
  }finally{db.endTransaction()}
  if(inserted>0)changed()
  return inserted
 }
 /** An explicit comparison resolution keeps provenance and changes only the redundant candidate. */
 fun dismissDuplicate(candidateId:Long,existingId:Long){
  require(candidateId>0&&existingId>0&&candidateId!=existingId){"Choose two different saved entries"}
  val db=writableDatabase;db.beginTransaction()
  try{
   val rows=entries(db)
   val candidate=rows.firstOrNull{it.id==candidateId}?:throw IllegalStateException("The candidate entry no longer exists")
   val existing=rows.firstOrNull{it.id==existingId}?:throw IllegalStateException("The existing entry no longer exists")
   check(entryDuplicate(candidate,existing)!=null){"These entries no longer match. Compare them again."}
   val note="Duplicate of an existing entry (ID $existingId). "+candidate.note
   // Deliberately bypass normal save guards: excluding a duplicate cannot add spending.
   writeEntry(db,candidate.copy(status="excluded",note=note))
   db.setTransactionSuccessful()
  }finally{db.endTransaction()}
  changed()
 }
 fun delete(id:Long){writableDatabase.delete("entries","id=?",arrayOf(id.toString()));changed()}
 fun enqueue(s:Sms):Boolean=writableDatabase.insertWithOnConflict("messages",null,ContentValues().apply{put("id",s.id);put("body",if(isOtp(s.body))"" else s.body);put("sender",s.sender);put("stamp",s.timestamp);if(isOtp(s.body)){put("state","ignored");put("reason","One-time passcode: body not retained")}},SQLiteDatabase.CONFLICT_IGNORE)!=-1L
 fun next():Sms?=readableDatabase.rawQuery("SELECT id,body,sender,stamp FROM messages WHERE state='pending' ORDER BY stamp DESC LIMIT 1",null).use{if(it.moveToFirst())Sms(it.getString(0),it.getString(1),it.getString(2),it.getLong(3)) else null}
 fun finish(s:Sms,e:Entry?,reason:String){
  val db=writableDatabase;db.beginTransaction()
  try{
   val duplicate=e?.let{findEntryDuplicate(it,entries(db))}
   if(e!=null&&duplicate?.blocking!=true){
    val resolved=if(duplicate!=null)e.copy(status="review",note="Possible duplicate of an existing entry. Compare with your ledger before confirming. "+e.note)else e
    db.insertWithOnConflict("entries",null,values(resolved),SQLiteDatabase.CONFLICT_IGNORE)
   }
   db.execSQL("UPDATE messages SET state=?,reason=?,body='' WHERE id=?",arrayOf(if(e==null)"ignored"else"done",if(duplicate?.blocking==true)"Already recorded: matching source or transaction reference"else reason,s.id))
   db.setTransactionSuccessful()
  }finally{db.endTransaction()}
  changed()
 }
 fun fail(id:String,reason:String){writableDatabase.execSQL("UPDATE messages SET attempts=attempts+1,state=CASE WHEN attempts>=2 THEN 'error' ELSE 'pending' END,reason=? WHERE id=?",arrayOf(reason,id));changed()}
 fun errorSummary():String=readableDatabase.rawQuery("SELECT reason,COUNT(*) FROM messages WHERE state='error' GROUP BY reason",null).use{c->buildList{while(c.moveToNext())add("${c.getInt(1)} · ${c.getString(0)}")}.joinToString("\n")}
 fun retry(){writableDatabase.execSQL("UPDATE messages SET state='pending',attempts=0 WHERE state='error'");changed()}
 fun count(state:String):Int=readableDatabase.rawQuery("SELECT COUNT(*) FROM messages"+if(state=="all")"" else " WHERE state=?",if(state=="all")null else arrayOf(state)).use{it.moveToFirst();it.getInt(0)}
 fun csv():String {val labels=categoryMap();fun quote(s:String):String { return "\""+s.replace("\"","\"\"")+"\"" };return "date,title,category,type,amount,status,source,time,payment_method,transaction_reference,details\n"+entries().joinToString("\n"){e->listOf(e.date,e.title,labels[e.category]?:e.category,e.direction,e.amount.toBigDecimal().movePointLeft(2).toPlainString(),e.status,when{e.sourceId?.startsWith("sms:")==true->"SMS";e.sourceId?.startsWith("import:")==true->"import";e.sourceId?.startsWith("legacy:")==true->"legacy";else->"typed"},e.transactionTime.orEmpty(),e.paymentMethod,e.transactionRef,e.details).joinToString(",",transform=::quote)}}
 fun migrate(raw:String){
  val root=JSONObject(raw);val ledger=root.optString("ledger").takeIf{it!="null" && it.isNotBlank()}?.let{JSONObject(it)}
  val db=writableDatabase;db.beginTransaction();try{
   if(ledger!=null){for(key in listOf("L","R")){val a=ledger.optJSONArray(key)?:continue;for(i in 0 until a.length()){val o=a.getJSONObject(i);val amt=amountPaise(o.optString("amt"))?:continue;val date=runCatching{java.time.Instant.parse(o.optString("d")).atZone(java.time.ZoneId.systemDefault()).toLocalDate().toString()}.getOrElse{java.time.LocalDate.now().toString()};db.insertWithOnConflict("entries",null,values(Entry(amount=amt,title=o.optString("title","Imported entry"),category=o.optString("cat","other"),direction=if(o.optString("type")=="in")"in" else "out",date=date,status=if(key=="R")"review" else "posted",sourceId="legacy:$key:${o.optString("id",i.toString())}",source=o.optString("raw"),note="Imported from previous Chit",occurredAt=runCatching{java.time.Instant.parse(o.optString("d")).toEpochMilli()}.getOrNull())),SQLiteDatabase.CONFLICT_IGNORE)}}
    amountPaise(ledger.optString("budget"))?.let{setting("budget",it.toString())}
   }
   val theme=root.optString("theme");if(theme in listOf("dark","light","system"))setting("theme",theme)
   val wall=root.optString("wall");if(wall.contains("0.0")||wall.contains("Obsidian")||runCatching{JSONObject(wall).optDouble("cx",1.0)<0.1}.getOrDefault(false))setting("palette","obsidian")
   setting("migrated","yes");db.setTransactionSuccessful()
  }finally{db.endTransaction()}
 }
}
