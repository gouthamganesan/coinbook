package dev.goutham.chit

import android.content.*
import android.database.sqlite.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import org.json.*

internal const val CATEGORY_ORDER="category_order"
internal const val CATEGORY_ICON="category_icon:"
internal const val CATEGORY_BUDGET="category_budget:"

/** Exact rows before and after one ledger change. Only [LedgerStore.undo] can use it. */
class LedgerUndo internal constructor(before:List<Entry>,after:List<Entry>) {
 internal val changes:List<Pair<Entry?,Entry?>>
 /** An unread message this change settled, to be put back with it. */
 internal var message:Sms?=null
 init{val old=before.associateBy{it.id};val new=after.associateBy{it.id};changes=(old.keys+new.keys).map{old[it] to new[it]}.filter{it.first!=it.second}}
}
class LedgerStore(context:Context):SQLiteOpenHelper(context,"chit.db",null,6) {
 val revision=MutableStateFlow(0)
 override fun onConfigure(db:SQLiteDatabase){db.setForeignKeyConstraintsEnabled(true);db.enableWriteAheadLogging()}
 override fun onCreate(db:SQLiteDatabase){
  db.execSQL("CREATE TABLE settings (key TEXT PRIMARY KEY, value TEXT NOT NULL)")
  db.execSQL("CREATE TABLE messages (id TEXT PRIMARY KEY, body TEXT NOT NULL,sender TEXT NOT NULL,stamp INTEGER NOT NULL,state TEXT NOT NULL DEFAULT 'pending',reason TEXT NOT NULL DEFAULT '',attempts INTEGER NOT NULL DEFAULT 0)")
  db.execSQL("CREATE TABLE entries (id INTEGER PRIMARY KEY AUTOINCREMENT,amount INTEGER NOT NULL CHECK(amount>0), title TEXT NOT NULL,category TEXT NOT NULL,direction TEXT NOT NULL CHECK(direction IN ('in','out')),day TEXT NOT NULL,status TEXT NOT NULL,source_id TEXT UNIQUE,source TEXT NOT NULL,sender TEXT NOT NULL,note TEXT NOT NULL,occurred_at INTEGER,transaction_time TEXT,payment_method TEXT NOT NULL DEFAULT '',transaction_ref TEXT NOT NULL DEFAULT '',details TEXT NOT NULL DEFAULT '',split_id TEXT,split_total INTEGER,split_title TEXT,split_category TEXT)")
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
  if(oldVersion<5){
   db.execSQL("ALTER TABLE entries ADD COLUMN split_id TEXT")
   db.execSQL("ALTER TABLE entries ADD COLUMN split_total INTEGER")
   db.execSQL("ALTER TABLE entries ADD COLUMN split_title TEXT")
   db.execSQL("ALTER TABLE entries ADD COLUMN split_category TEXT")
  }
  if(oldVersion<6){
   // Coffee became part of Food & dining. Only the label moves.
   db.execSQL("UPDATE entries SET category='eat' WHERE category='coffee'")
   db.execSQL("UPDATE entries SET split_category='eat' WHERE split_category='coffee'")
   db.execSQL("DELETE FROM categories WHERE id='coffee' AND custom=0")
  }
 }
 private fun createCategories(db:SQLiteDatabase){
  db.execSQL("CREATE TABLE categories (id TEXT PRIMARY KEY,name TEXT NOT NULL,name_key TEXT NOT NULL UNIQUE,custom INTEGER NOT NULL CHECK(custom IN (0,1)))")
  for((id,name) in categories)db.insertOrThrow("categories",null,ContentValues().apply{put("id",id);put("name",name);put("name_key",name.lowercase(java.util.Locale.ROOT));put("custom",0)})
 }
 fun categoryMap():Map<String,String> = readableDatabase.rawQuery("SELECT id,name FROM categories ORDER BY custom,rowid",null).use{c->linkedMapOf<String,String>().apply{while(c.moveToNext())put(c.getString(0),c.getString(1))}}.let{all->
  // The owner's order first. Anything newer than that order follows in its usual place.
  val order=readSetting(CATEGORY_ORDER).split(",").filter{it in all};(order+all.keys).distinct().associateWith(all::getValue)}
 /** Values kept per category under [prefix], for categories that still exist. */
 fun perCategory(prefix:String):Map<String,String> =readableDatabase.rawQuery("SELECT substr(key,?),value FROM settings WHERE substr(key,1,?)=? AND value<>'' AND substr(key,?) IN (SELECT id FROM categories)",arrayOf("${prefix.length+1}","${prefix.length}",prefix,"${prefix.length+1}")).use{c->buildMap{while(c.moveToNext())put(c.getString(0),c.getString(1))}}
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
 private fun entries(db:SQLiteDatabase):List<Entry> =db.rawQuery("SELECT id,amount,title,category,direction,day,status,source_id,source,sender,note,occurred_at,transaction_time,payment_method,transaction_ref,details,split_id,split_total,split_title,split_category FROM entries ORDER BY day DESC,id DESC",null).use{c->buildList{while(c.moveToNext()) add(Entry(c.getLong(0),c.getLong(1),c.getString(2),c.getString(3),c.getString(4),c.getString(5),c.getString(6),c.getString(7),c.getString(8),c.getString(9),c.getString(10),if(c.isNull(11))null else c.getLong(11),c.getString(12),c.getString(13),c.getString(14),c.getString(15),c.getString(16),if(c.isNull(17))null else c.getLong(17),c.getString(18),c.getString(19)))}}
 private fun values(e:Entry)=ContentValues().apply{put("amount",e.amount);put("title",e.title);put("category",e.category);put("direction",e.direction);put("day",e.date);put("status",e.status);put("source_id",e.sourceId);put("source",e.source);put("sender",e.sender);put("note",e.note);if(e.occurredAt==null)putNull("occurred_at") else put("occurred_at",e.occurredAt);put("transaction_time",e.transactionTime);put("payment_method",e.paymentMethod);put("transaction_ref",e.transactionRef);put("details",e.details);put("split_id",e.splitId);put("split_total",e.splitTotal);put("split_title",e.splitTitle);put("split_category",e.splitCategory)}
 /** User-approved likely duplicates may be saved; strong source/reference identity cannot be overridden. */
 fun save(e:Entry,allowLikelyDuplicates:Boolean=false):LedgerUndo=saveAll(listOf(e),allowLikelyDuplicates)
 private fun writeEntry(db:SQLiteDatabase,e:Entry){
  if(e.id==0L)db.insertOrThrow("entries",null,values(e))
  else check(db.update("entries",values(e),"id=?",arrayOf(e.id.toString()))==1){"Entry no longer exists"}
 }
 /** One transaction per change. Comparing whole tables lets undo cover mirrored and created rows too. */
 private fun write(change:(SQLiteDatabase,List<Entry>)->Unit):LedgerUndo {
  val db=writableDatabase;db.beginTransaction()
  val undo=try{val before=entries(db);change(db,before);LedgerUndo(before,entries(db)).also{db.setTransactionSuccessful()}}finally{db.endTransaction()}
  changed();return undo
 }
 /** Restores exact rows, or writes nothing if any of them changed since. */
 fun undo(u:LedgerUndo):Boolean {
  if(u.changes.isEmpty()&&u.message==null)return true
  val db=writableDatabase;db.beginTransaction()
  try{
   val current=entries(db).associateBy{it.id};val ids=u.changes.map{(it.first?:it.second)!!.id}.toSet()
   if(u.changes.any{(before,after)->current[(before?:after)!!.id]!=after})return false
   val restored=u.changes.mapNotNull{it.first};val sources=restored.mapNotNull{it.sourceId}.toSet()
   if(current.values.any{it.id !in ids&&it.sourceId in sources})return false
   // Clear every affected row first so a restored source_id never meets the row that replaced it.
   u.changes.forEach{(_,after)->if(after!=null)check(db.delete("entries","id=?",arrayOf(after.id.toString()))==1)}
   restored.forEach{db.insertOrThrow("entries",null,values(it).apply{put("id",it.id)})}
   u.message?.let{db.execSQL("UPDATE messages SET state='error',body=?,reason='Put back' WHERE id=?",arrayOf(it.body,it.id))}
   db.setTransactionSuccessful()
  }finally{db.endTransaction()}
  changed();return true
 }
 private fun batchConflicts(rows:List<Entry>,existing:List<Entry>):List<Pair<Entry,EntryDuplicate>> {
  val virtual=existing.toMutableList();val conflicts=mutableListOf<Pair<Entry,EntryDuplicate>>()
  for(entry in rows){
   val original=existing.firstOrNull{entry.id>0&&it.id==entry.id}
   // Metadata edits do not create another payment. Confirmation/restoration or identity changes do.
   val unchangedPostedIdentity=original!=null&&original.status=="posted"&&entry.status=="posted"&&original.paid==entry.paid&&original.direction==entry.direction&&original.date==entry.date&&original.sourceId==entry.sourceId&&entryReference(original)==entryReference(entry)&&original.transactionTime==entry.transactionTime
   val nonPostingEdit=original!=null&&entry.status!="posted"
   if(!nonPostingEdit&&!unchangedPostedIdentity)findEntryDuplicate(entry,virtual)?.let{conflicts.add(entry to it)}
   if(entry.id>0)virtual.removeAll{it.id==entry.id}
   virtual.add(entry)
  }
  return conflicts
 }
 private fun refuseConflicts(conflicts:List<Pair<Entry,EntryDuplicate>>,allowLikelyDuplicates:Boolean){
  val blocked=conflicts.firstOrNull{it.second.blocking}?:conflicts.firstOrNull().takeIf{!allowLikelyDuplicates}
  if(blocked!=null)throw EntryDuplicateException(blocked.first,blocked.second,conflicts)
 }
 private fun paymentFacts(e:Entry)=listOf(e.date,e.direction,e.transactionTime,e.paymentMethod,e.transactionRef)
 /** Two parts are one payment: its facts stay equal, and only split() and join() change the amounts. */
 private fun withSplitSiblings(rows:List<Entry>,existing:List<Entry>):List<Entry> {
  val stored=existing.associateBy{it.id}
  for(e in rows){
   val old=stored[e.id]
   require(e.splitId==old?.splitId&&e.splitTotal==old?.splitTotal&&e.splitTitle==old?.splitTitle&&e.splitCategory==old?.splitCategory){"This payment's split changed. Open it again."}
   require(e.splitId==null||e.amount==old?.amount){"Change the split to edit its amounts"}
  }
  return rows.flatMap{e->
   val siblings=if(e.splitId==null)emptyList() else existing.filter{it.splitId==e.splitId&&it.id!=e.id}
   listOf(e)+siblings.mapNotNull{sibling->
    val edited=rows.filter{it.id==sibling.id}
    require(edited.all{paymentFacts(it)==paymentFacts(e)}){"Both parts of a split need the same payment details"}
    sibling.copy(date=e.date,direction=e.direction,transactionTime=e.transactionTime,paymentMethod=e.paymentMethod,transactionRef=e.transactionRef).takeIf{edited.isEmpty()&&it!=sibling}
   }
  }
 }
 /** Messages the model tried and could not turn into an entry, newest first. */
 fun unread():List<Sms> =messages("error")
 private fun settle(db:SQLiteDatabase,id:String,state:String,reason:String)=db.execSQL("UPDATE messages SET state=?,reason=?,body='' WHERE id=?",arrayOf(state,reason,id))
 /** The owner says an unread message is not a payment. */
 fun dismissMessage(id:String):LedgerUndo {
  val s=unread().firstOrNull{it.id==id}?:throw IllegalStateException("That message is no longer waiting")
  return write{db,_->settle(db,id,"ignored","Dismissed by you")}.also{it.message=s}
 }
 /**
  * Counts a payment that is still waiting in Check, from outside the app's screens. Null when it was settled first or the category is gone.
  * Checked and saved in one transaction, so a second tap or the open app can never be overwritten.
  */
 internal fun countWaiting(sourceId:String,category:String):LedgerUndo?{
  val db=writableDatabase;db.beginTransaction()
  val undo=try{
   val e=entries(db).firstOrNull{it.sourceId==sourceId&&it.status=="review"&&it.splitId==null}
   if(e==null||category !in categoryMap())return null
   save(e.withPayee().counted(category)).also{db.setTransactionSuccessful()}
  }finally{db.endTransaction()}
  changed();return undo
 }
 fun saveAll(entries:List<Entry>,allowLikelyDuplicates:Boolean=false):LedgerUndo {
  val typedIn=entries.singleOrNull{it.id==0L&&it.sourceId?.startsWith("sms:")==true}?.let{e->unread().firstOrNull{it.id==e.sourceId}}
  // An entry made from an unread message settles it, and teaches its wording like any other confirmed one.
  return saveRows(if(typedIn==null)entries else entries.map{it.copy(note=CONFIRMED)},allowLikelyDuplicates,typedIn?.id).also{it.message=typedIn}
 }
 private fun saveRows(entries:List<Entry>,allowLikelyDuplicates:Boolean,settles:String?):LedgerUndo=write{db,existing->
  settles?.let{settle(db,it,"done","Added by you")}
  val rows=withSplitSiblings(entries,existing);val conflicts=batchConflicts(rows,existing)
  // Both parts of one payment can match the same entry; ask about it once.
  refuseConflicts(conflicts.filterIndexed{i,(e,_)->e.splitId==null||conflicts.take(i).none{it.first.splitId==e.splitId}},allowLikelyDuplicates)
  val waiting=existing.filter{it.status=="review"&&it.sourceId?.startsWith("sms:")==true}.map{it.id}.toSet()
  rows.forEach{e->writeEntry(db,if(e.id in waiting&&e.status=="posted"&&CONFIRMED !in e.note)e.copy(note=if(e.note.isBlank())CONFIRMED else "${e.note} · $CONFIRMED")else e.copy(note=e.note.replace(FILED_TOGETHER,CONFIRMED)))}
 }
 fun splitParts(splitId:String):List<Entry> =splitParts(entries(),splitId)
 private fun splitParts(rows:List<Entry>,splitId:String)=rows.filter{it.splitId==splitId}.sortedBy{it.id}
 /** Splits a payment, or changes an existing split when [id] is either part. The first part keeps the original row. */
 fun split(id:Long,first:SplitPart,second:SplitPart,allowLikelyDuplicates:Boolean=false):LedgerUndo=write{db,rows->
  val original=rows.firstOrNull{it.id==id}?:throw IllegalStateException("Entry no longer exists")
  require(first.amount>0&&second.amount>0&&first.amount+second.amount==original.paid){"Both amounts must be above zero and add up to the original payment"}
  fun Entry.part(p:SplitPart)=copy(amount=p.amount,title=p.title,category=p.category)
  if(original.splitId!=null){
   val parts=splitParts(rows,original.splitId);check(parts.size==2){"This split is incomplete. Join it first."}
   writeEntry(db,parts[0].part(first));writeEntry(db,parts[1].part(second))
  }else{
   val confirmed=original.copy(status="posted")
   refuseConflicts(batchConflicts(listOf(confirmed),rows),allowLikelyDuplicates)
   val kept=confirmed.part(first).copy(splitId=java.util.UUID.randomUUID().toString(),splitTotal=original.amount,splitTitle=original.title,splitCategory=original.category)
   writeEntry(db,kept)
   writeEntry(db,kept.part(second).copy(id=0,sourceId=original.sourceId?.let{"$it#2"},note=""))
  }
 }
 /** Turns both parts back into the original payment. */
 fun join(splitId:String):LedgerUndo=write{db,rows->
  val parts=splitParts(rows,splitId);check(parts.isNotEmpty()){"This payment is no longer split"}
  val kept=parts.first()
  parts.drop(1).forEach{db.delete("entries","id=?",arrayOf(it.id.toString()))}
  writeEntry(db,kept.copy(amount=kept.paid,title=kept.splitTitle?:kept.title,category=kept.splitCategory?:kept.category,status=if(parts.all{it.status=="excluded"})"excluded" else "posted",splitId=null,splitTotal=null,splitTitle=null,splitCategory=null))
 }
 /** An explicit comparison resolution keeps provenance and changes only the redundant candidate. */
 fun dismissDuplicate(candidateId:Long,existingId:Long):LedgerUndo {
  require(candidateId>0&&existingId>0&&candidateId!=existingId){"Choose two different saved entries"}
  return write{db,rows->
   val candidate=rows.firstOrNull{it.id==candidateId}?:throw IllegalStateException("The candidate entry no longer exists")
   val existing=rows.firstOrNull{it.id==existingId}?:throw IllegalStateException("The existing entry no longer exists")
   check(entryDuplicate(candidate,existing)!=null){"These entries no longer match. Compare them again."}
   // The whole payment is redundant, so a split candidate leaves the budget with both parts.
   val redundant=if(candidate.splitId==null)listOf(candidate) else splitParts(rows,candidate.splitId)
   // Deliberately bypass normal save guards: excluding a duplicate cannot add spending.
   redundant.forEach{writeEntry(db,it.asDuplicateOf(existingId))}
  }
 }
 /** One part cannot go alone: the rest would no longer add up to the payment. */
 fun delete(id:Long):LedgerUndo=write{db,rows->
  require(rows.none{it.id==id&&it.splitId!=null}){"Join this split before deleting it"}
  db.delete("entries","id=?",arrayOf(id.toString()))
 }
 fun enqueue(s:Sms):Boolean=writableDatabase.insertWithOnConflict("messages",null,ContentValues().apply{put("id",s.id);put("body",if(isOtp(s.body))"" else s.body);put("sender",s.sender);put("stamp",s.timestamp);if(isOtp(s.body)){put("state","ignored");put("reason","One-time passcode: body not retained")}},SQLiteDatabase.CONFLICT_IGNORE)!=-1L
 fun next():Sms?=readableDatabase.rawQuery("SELECT id,body,sender,stamp FROM messages WHERE state='pending' ORDER BY stamp DESC LIMIT 1",null).use{if(it.moveToFirst())Sms(it.getString(0),it.getString(1),it.getString(2),it.getLong(3)) else null}
 fun pending():List<Sms> =messages("pending")
 private fun messages(state:String):List<Sms> =readableDatabase.rawQuery("SELECT id,body,sender,stamp FROM messages WHERE state=? ORDER BY stamp DESC",arrayOf(state)).use{c->buildList{while(c.moveToNext())add(Sms(c.getString(0),c.getString(1),c.getString(2),c.getLong(3)))}}
 /** Corrects waiting entries the model gave up on, where the bank's wording is known. They stay in Check, or leave it as a card bill: no total changes. */
 fun rereadUncertain():Int {
  val fixed=entries().filter{it.status=="review"&&it.splitId==null&&it.note.startsWith("Nano could not determine")&&it.occurredAt!=null}.mapNotNull{old->
   val facts=readBankMessage(old.source,old.sender)?.takeIf{it.amount==old.amount}?:return@mapNotNull null
   facts.entry(Sms(old.sourceId.orEmpty(),old.source,old.sender,old.occurredAt!!)).copy(id=old.id,sourceId=old.sourceId)
  }
  if(fixed.isEmpty())return 0
  val db=writableDatabase;db.beginTransaction()
  try{fixed.forEach{db.update("entries",values(it),"id=? AND status='review'",arrayOf(it.id.toString()))};db.setTransactionSuccessful()}finally{db.endTransaction()}
  changed();return fixed.size
 }
 /** pending, error, done or ignored; null for a message never queued. */
 fun messageState(id:String):String?=readableDatabase.rawQuery("SELECT state FROM messages WHERE id=?",arrayOf(id)).use{if(it.moveToFirst())it.getString(0) else null}
 /** Records a message once. The background and the open app may both read it, and only the first to finish counts. */
 fun finish(s:Sms,e:Entry?,reason:String){
  val db=writableDatabase;db.beginTransaction()
  try{
   if(messageState(s.id) in listOf("done","ignored"))return
   val duplicate=e?.let{findEntryDuplicate(it,entries(db))}
   if(e!=null&&duplicate?.blocking!=true){
    val twin=duplicate?.existing;val certain=twin!=null&&isCertainDuplicate(e,twin)
    // The bank's message is the better record, so it replaces a shop's message that is still waiting.
    val replaces=certain&&twin.status=="review"&&twin.splitId==null&&bankSender(e.sender)!=null
    val resolved=when{twin==null||replaces->e;certain->e.asDuplicateOf(twin.id);else->e.copy(status="review",note="Possible duplicate of an existing entry. Compare with your ledger before confirming. "+e.note)}
    val id=db.insertWithOnConflict("entries",null,values(resolved),SQLiteDatabase.CONFLICT_IGNORE)
    if(replaces&&id>0)writeEntry(db,twin.asDuplicateOf(id))
   }
   db.execSQL("UPDATE messages SET state=?,reason=?,body='' WHERE id=?",arrayOf(if(e==null)"ignored"else"done",if(duplicate?.blocking==true)"Already recorded: matching source or transaction reference"else reason,s.id))
   db.setTransactionSuccessful()
  }finally{db.endTransaction()}
  changed()
 }
 fun fail(id:String,reason:String){writableDatabase.execSQL("UPDATE messages SET attempts=attempts+1,state=CASE WHEN attempts>=2 THEN 'error' ELSE 'pending' END,reason=? WHERE id=? AND state='pending'",arrayOf(reason,id));changed()}
 fun errorSummary():String=readableDatabase.rawQuery("SELECT reason,COUNT(*) FROM messages WHERE state='error' GROUP BY reason",null).use{c->buildList{while(c.moveToNext())add("${c.getInt(1)} · ${c.getString(0)}")}.joinToString("\n")}
 fun retry(){writableDatabase.execSQL("UPDATE messages SET state='pending',attempts=0 WHERE state='error'");changed()}
 fun count(state:String):Int=readableDatabase.rawQuery("SELECT COUNT(*) FROM messages"+if(state=="all")"" else " WHERE state=?",if(state=="all")null else arrayOf(state)).use{it.moveToFirst();it.getInt(0)}
 fun csv():String {
  val labels=categoryMap()
  fun quote(s:String)="\""+s.replace("\"","\"\"")+"\""
  fun money(paise:Long)=paise.toBigDecimal().movePointLeft(2).toPlainString()
  return "date,title,category,type,amount,status,source,time,payment_method,transaction_reference,details,split_of\n"+entries().map(Entry::withPayee).joinToString("\n"){e->listOf(e.date,e.title,labels[e.category]?:e.category,e.direction,money(e.amount),e.status,when{e.sourceId?.startsWith("sms:")==true->"SMS";e.sourceId?.startsWith("import:")==true->"import";e.sourceId?.startsWith("legacy:")==true->"legacy";else->"typed"},(e.transactionTime?:messageClock(e)).orEmpty(),e.paymentMethod,e.transactionRef,e.details,e.splitTotal?.let(::money).orEmpty()).joinToString(",",transform=::quote)}
 }
 fun migrate(raw:String){
  val root=JSONObject(raw);val ledger=root.optString("ledger").takeIf{it!="null" && it.isNotBlank()}?.let{JSONObject(it)}
  val db=writableDatabase;db.beginTransaction();try{
   if(ledger!=null){for(key in listOf("L","R")){val a=ledger.optJSONArray(key)?:continue;for(i in 0 until a.length()){val o=a.getJSONObject(i);val amt=amountPaise(o.optString("amt"))?:continue;val date=runCatching{java.time.Instant.parse(o.optString("d")).atZone(java.time.ZoneId.systemDefault()).toLocalDate().toString()}.getOrElse{java.time.LocalDate.now().toString()};db.insertWithOnConflict("entries",null,values(Entry(amount=amt,title=o.optString("title","Imported entry"),category=o.optString("cat","other").let{if(it=="coffee")"eat" else it},direction=if(o.optString("type")=="in")"in" else "out",date=date,status=if(key=="R")"review" else "posted",sourceId="legacy:$key:${o.optString("id",i.toString())}",source=o.optString("raw"),note="Imported from previous Chit",occurredAt=runCatching{java.time.Instant.parse(o.optString("d")).toEpochMilli()}.getOrNull())),SQLiteDatabase.CONFLICT_IGNORE)}}
    amountPaise(ledger.optString("budget"))?.let{setting("budget",it.toString())}
   }
   val theme=root.optString("theme");if(theme in listOf("dark","light","system"))setting("theme",theme)
   val wall=root.optString("wall");if(wall.contains("0.0")||wall.contains("Obsidian")||runCatching{JSONObject(wall).optDouble("cx",1.0)<0.1}.getOrDefault(false))setting("palette","obsidian")
   setting("migrated","yes");db.setTransactionSuccessful()
  }finally{db.endTransaction()}
 }
}
