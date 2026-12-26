package dev.goutham.chit

import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

/** Real reader and SQLite pipeline, with a named test-only model response at the inference boundary. */
@RunWith(AndroidJUnit4::class)
class StatementPipelineDeviceTest {
 @Test fun pdfReviewSavesOnlySelectedRowsAndReimportFindsExactDuplicates()=runBlocking {
  val sandbox=StatementTestSandbox()
  val context=sandbox.context
  val store=LedgerStore(context)
  val uri=sandbox.uri("chit-test.pdf")
  val scope=CoroutineScope(SupervisorJob()+Dispatchers.Main)
  val controller=StatementImportController(scope,StatementImportServices(
   read={attachment,password,progress->readStatement(context,attachment.uri,password,progress)},
   analyze={text->fixtureModelResponse(text)},
   existing={withContext(Dispatchers.IO){store.entries()}},
   labels={withContext(Dispatchers.IO){store.categoryMap()}},
   saveNew={rows->withContext(Dispatchers.IO){store.saveNewImports(rows)}}
  ),attachmentName={"chit-test.pdf"})
  try{
   controller.addAttachments(listOf(uri));controller.analyze()
   val review=withTimeout(30000){controller.state.first{!it.working&&it.complete}}
   assertEquals(3,review.entries.size);assertEquals(0,store.entries().size)
   assertEquals(30000L,review.entries.filter{it.direction=="out"}.sumOf{it.amount})
   val income=review.entries.indexOfFirst{it.direction=="in"};controller.toggle(income)
   val saved=CompletableDeferred<Unit>();controller.saveSelected{saved.complete(Unit)}
   withTimeout(10000){saved.await()}
   assertEquals(2,store.entries().size);assertTrue(store.entries().all{it.status=="posted"&&it.direction=="out"})
   controller.addAttachments(listOf(uri));controller.analyze()
   val repeat=withTimeout(30000){controller.state.first{!it.working&&it.complete}}
   assertEquals(2,repeat.alreadyImported.size);assertEquals(1,repeat.selected.size)
  }finally{scope.cancel();store.close();sandbox.close()}
 }
 private fun fixtureModelResponse(text:String):JSONObject {
  val amounts=moneyEvidence(text,true)
  val rows=JSONArray()
  listOf(Triple(100000L,"Codex Test Store Salary","in"),Triple(10000L,"Codex Test Store Coffee","out"),Triple(20000L,"Codex Test Store Groceries","out")).forEach{(amount,title,direction)->
   val word=title.substringAfterLast(' ')
   val evidence=amounts.firstOrNull{candidate->candidate.paise==amount&&text.substring(text.lastIndexOf('\n',candidate.offset).let{if(it<0)0 else it+1},text.indexOf('\n',candidate.offset).let{if(it<0)text.length else it}).contains(word,true)}
   if(evidence!=null)rows.put(JSONObject().put("amountIndex",evidence.index).put("title",title).put("direction",direction).put("category",if(direction=="in")"salary"else if(word=="Coffee")"coffee"else"groc"))
  }
  return JSONObject().put("kind","entries").put("entries",rows)
 }
}
