package dev.goutham.chit

import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

class CategoryRulesTest {
 @Test fun modelLabelsAndSynonymsResolve(){
  for(value in listOf("eat","Eating out"," food ","DINING","Food & dining","food_and_dining","snack","snacks"))assertEquals("eat",resolveCategory(value))
  assertEquals("groc",resolveCategory("groceries"));assertEquals("ride",resolveCategory("transportation"));assertEquals("other",resolveCategory("invented"))
 }
 @Test fun merchantHintsAreSpecificAndDoNotOverrideSelections(){
  assertEquals("eat",categoryForMerchant("other","SAMPLE SWEET STALL"))
  assertEquals("eat",categoryForMerchant("other","A2B"))
  assertEquals("health",categoryForMerchant("other","SAMPLE HOSPITAL CITY"))
  assertNull(merchantCategoryHint("Ananda Kumar"));assertNull(merchantCategoryHint("AAB"))
  val map=categories+mapOf("custom:test" to "Team meals","custom:snack" to "Snacks")
  assertEquals("custom:snack",resolveCategory("snacks",map))
  assertEquals("custom:test",categoryForMerchant("Team meals","A2B",map))
  assertEquals("people",categoryForMerchant("people","Sweets",map))
 }
}
@RunWith(RobolectricTestRunner::class)
@Config(sdk=[34],manifest=Config.NONE)
class CategoryStoreTest {
 @Before fun setup(){RuntimeEnvironment.getApplication().deleteDatabase("chit.db")}
 @After fun clean(){RuntimeEnvironment.getApplication().deleteDatabase("chit.db")}
 @Test fun customCategoriesPersistAndRenamePreservesEntryAssociation(){
  val app=RuntimeEnvironment.getApplication();var id=""
  LedgerStore(app).use{store->id=store.addCategory("  Board   games ");assertEquals("Board games",store.categoryMap()[id]);store.save(Entry(amount=50000,title="Game",category=id));store.renameCategory(id,"Hobbies")}
  LedgerStore(app).use{store->assertEquals("Hobbies",store.categoryMap()[id]);assertEquals(id,store.entries().single().category);assertEquals(categories.size+1,store.categoryMap().size)}
 }
 @Test fun categoryValidationRejectsDuplicatesInvalidNamesAndDefaultRename(){
  LedgerStore(RuntimeEnvironment.getApplication()).use{store->
   store.addCategory("Team meals")
   for(name in listOf(" team MEALS ","GROCERIES"," ","x".repeat(41)))assertThrows(IllegalArgumentException::class.java){store.addCategory(name)}
   assertThrows(IllegalStateException::class.java){store.renameCategory("eat","Food")}
   assertEquals("Food & dining",store.categoryMap()["eat"])
  }
 }
 @Test fun coffeeMovesIntoFoodWithoutChangingAnythingElse(){
  val app=RuntimeEnvironment.getApplication()
  legacyLedgerDatabase(app,4).use{db->
   db.execSQL("INSERT INTO categories VALUES ('custom:c','Coffee beans','coffee beans',1)")
   for((title,category) in listOf("Blue Tokai" to "coffee","Mess" to "eat","Beans" to "custom:c"))db.execSQL("INSERT INTO entries (amount,title,category,direction,day,status,source,sender,note) VALUES (25000,?,?,'out','2026-11-10','posted','src','snd','n')",arrayOf(title,category))
  }
  LedgerStore(app).use{store->
   assertEquals(mapOf("Blue Tokai" to "eat","Mess" to "eat","Beans" to "custom:c"),store.entries().associate{it.title to it.category});assertTrue(store.entries().all{it.amount==25000L&&it.status=="posted"&&it.note=="n"&&it.date=="2026-11-10"})
   assertFalse("coffee" in store.categoryMap());assertEquals("Food & dining",store.categoryMap()["eat"]);assertEquals(categories.size+1,store.categoryMap().size)
  }
 }
 @Test fun versionTwoMigrationHintsOnlyUnconfirmedOtherMerchants(){
  val app=RuntimeEnvironment.getApplication()
  legacyLedgerDatabase(app,2).use{db->
   db.execSQL("INSERT INTO settings VALUES ('budget','90000')")
   db.execSQL("INSERT INTO entries (amount,title,category,direction,day,status,source,sender,note,occurred_at) VALUES (30000,'SAMPLE SWEET STALL','other','out','2026-11-10','review','','','',1234)")
   db.execSQL("INSERT INTO entries (amount,title,category,direction,day,status,source,sender,note) VALUES (50000,'SAMPLE SWEET STALL','other','out','2026-11-10','posted','','','')")
  }
  LedgerStore(app).use{store->assertEquals(categories,store.categoryMap());assertEquals("eat",store.entries().single{it.status=="review"}.category);assertEquals("other",store.entries().single{it.status=="posted"}.category);assertEquals(1234L,store.entries().single{it.status=="review"}.occurredAt);assertEquals("90000",store.readSetting("budget"))}
 }
}
