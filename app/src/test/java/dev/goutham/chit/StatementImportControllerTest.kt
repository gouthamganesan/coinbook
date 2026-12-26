package dev.goutham.chit

import android.net.Uri
import kotlinx.coroutines.*
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[34],manifest=Config.NONE)
class StatementImportControllerTest {
 private fun response(title:String="Coffee",index:Int=0)=JSONObject("""{"kind":"entries","entries":[{"amountIndex":$index,"title":"$title","category":"coffee","direction":"out"}]}""")
 private class Harness(val scope:CoroutineScope){
  val existing=mutableListOf<Entry>();val saved=mutableListOf<Entry>()
  var model:suspend(String)->JSONObject={JSONObject("""{"kind":"entries","entries":[{"amountIndex":0,"title":"Coffee","category":"coffee","direction":"out"}]}""")}
  var schema:(suspend(String)->JSONObject)?=null
  var reader:suspend(ImportAttachment,String,(String)->Unit)->StatementDocument={file,_,_->StatementDocument(file.name,"Coffee INR250")}
  var writer:suspend(List<Entry>)->Unit={rows->saved.addAll(rows);existing.addAll(rows)}
  val controller=StatementImportController(scope,StatementImportServices(
   read={f,p,progress->reader(f,p,progress)},analyze={model(it)},existing={existing.toList()},labels={categories},saveNew={writer(it)},schema={sample->schema?.invoke(sample)?:error("Nano schema unavailable")}
  ))
 }
 private suspend fun awaitIdle(controller:StatementImportController,timeoutMillis:Long=2000){withTimeout(timeoutMillis){while(controller.state.value.working)delay(5)}}
 @Test fun ordinalModelIndicesStillProduceCorrectThreeRowExpenseTotal()=runBlocking{
  val scope=CoroutineScope(coroutineContext+SupervisorJob());try{
   val h=Harness(scope);h.model={JSONObject("""{"kind":"entries","entries":[{"rowIndex":0,"amountIndex":0,"title":"Salary","direction":"in"},{"rowIndex":1,"amountIndex":1,"title":"Coffee","direction":"out"},{"rowIndex":2,"amountIndex":2,"title":"Groceries","direction":"out"}]}""")}
   val c=h.controller;c.setText("2026-11-03 Salary INR1000\n2026-11-04 Coffee INR100\n2026-11-05 Groceries INR200");c.analyze();awaitIdle(c)
   assertEquals(3,c.state.value.entries.size);assertEquals(30000L,c.state.value.entries.filter{it.direction=="out"}.sumOf{it.amount});assertTrue(c.state.value.complete)
   val keys=c.state.value.entries.map{it.sourceId};c.analyze();awaitIdle(c);assertEquals(keys,c.state.value.entries.map{it.sourceId})
  }finally{scope.cancel()}
 }
 private fun hdfcStatement(secondBalance:String="775.00")=listOf(
  "Date\tNarration\tChq./Ref.No.\tValue Dt\tWithdrawal Amt.\tDeposit Amt.\tClosing Balance",
  "03/11/26\tSALARY ACME 999999999999\tNEFT123456789012\t03/11/26\t\t1000.00\t1000.00",
  "04/11/26\tUPI-ADYAR ANANDA BHAVAN-987654321012-5000\tREF987654321012\t04/11/26\t225.00\t\t$secondBalance",
 ).joinToString("\n")
 @Test fun hdfcColumnsUseMoneyCellsWithoutCallingNano()=runBlocking{
  val scope=CoroutineScope(coroutineContext+SupervisorJob());try{
   val h=Harness(scope);var calls=0;var schemaCalls=0;h.model={calls++;error("quota exceeded")};h.schema={schemaCalls++;error("quota exceeded")}
   val c=h.controller;c.setText(hdfcStatement());c.analyze();awaitIdle(c)
   val result=c.state.value
   assertEquals(0,calls);assertEquals(0,schemaCalls);assertEquals(1,result.columnMappedDocuments);assertTrue(result.complete);assertFalse(result.partial)
   assertEquals(listOf(100000L,22500L),result.entries.map{it.amount});assertEquals(listOf("in","out"),result.entries.map{it.direction})
   assertEquals(listOf("2026-11-03","2026-11-04"),result.entries.map{it.date})
   assertEquals("REF987654321012",result.entries.last().transactionRef)
   assertTrue(result.entries.last().source.contains("987654321012-5000"));assertEquals(setOf(0,1),result.selected)
   assertTrue(result.columnMappings.isNotEmpty());c.setText("Coffee INR250");assertEquals(0,c.state.value.columnMappedDocuments);assertTrue(c.state.value.columnMappings.isEmpty())
  }finally{scope.cancel()}
 }
 @Test fun structuredTableStillWorksAfterEarlierSourceHitsQuota()=runBlocking{
  val scope=CoroutineScope(coroutineContext+SupervisorJob());try{
   val h=Harness(scope);var calls=0;h.model={calls++;error("quota exceeded")};h.reader={file,_,_->StatementDocument(file.name,hdfcStatement())}
   val c=h.controller;c.setText("Coffee INR250");c.addAttachments(listOf(Uri.parse("content://test/hdfc")));c.analyze();awaitIdle(c)
   assertEquals(1,calls);assertEquals(2,c.state.value.entries.size);assertEquals(1,c.state.value.columnMappedDocuments)
   assertTrue(c.state.value.partial);assertTrue(c.state.value.error.contains("usage limit"))
  }finally{scope.cancel()}
 }
 @Test fun invalidStructuredTableDoesNotFallBackToGuessingAmounts()=runBlocking{
  val scope=CoroutineScope(coroutineContext+SupervisorJob());try{
   val h=Harness(scope);var calls=0;h.model={calls++;response()}
   val c=h.controller;c.setText(hdfcStatement().lineSequence().take(1).joinToString("\n")+"\n04/11/26\tUPI REF 999999999999\tREF123456789\t04/11/26\tBROKEN\t\t775.00")
   c.analyze();awaitIdle(c)
   assertEquals(0,calls);assertEquals(1,c.state.value.columnMappedDocuments);assertTrue(c.state.value.entries.isEmpty());assertTrue(c.state.value.partial)
  }finally{scope.cancel()}
 }
 @Test fun structuredEntriesKeepStableIdentityAndExistingDuplicateProtection()=runBlocking{
  val scope=CoroutineScope(coroutineContext+SupervisorJob());try{
   val h=Harness(scope);h.model={error("Nano must not be needed")}
   val c=h.controller;c.setText(hdfcStatement());c.analyze();awaitIdle(c);val original=c.state.value.entries
   h.existing.add(original.first().copy(status="posted"));c.analyze();awaitIdle(c)
   assertEquals(original.map{it.sourceId},c.state.value.entries.map{it.sourceId});assertEquals(setOf(0),c.state.value.alreadyImported);assertEquals(setOf(1),c.state.value.selected)
   var saved=false;c.saveSelected{saved=true};awaitIdle(c)
   assertTrue(saved);assertEquals(listOf(22500L),h.saved.map{it.amount});assertEquals(0,c.state.value.columnMappedDocuments)
  }finally{scope.cancel()}
 }
 @Test fun balanceMismatchIsRetainedForReviewButInitiallyUnselected()=runBlocking{
  val scope=CoroutineScope(coroutineContext+SupervisorJob());try{
   val h=Harness(scope);val c=h.controller;c.setText(hdfcStatement("900.00"));c.analyze();awaitIdle(c)
   assertEquals(2,c.state.value.entries.size);assertTrue(c.state.value.entries.last().note.contains("Balance check failed"))
   assertEquals(setOf(0),c.state.value.selected);assertTrue(c.state.value.partial)
   c.toggle(1);assertEquals(setOf(0,1),c.state.value.selected)
  }finally{scope.cancel()}
 }
 private fun unfamiliarStatement()=listOf(
  "Posted On\tParticulars\tPaid Amount\tReceived Amount\tRunning balance\tReference",
  "03/11/26\tSalary\t\t1000.00\t1000.00\tNEFT123456789012",
  "04/11/26\tUPI COFFEE 999999999999\t225.00\t\t775.00\tREF987654321012",
 ).joinToString("\n")
 private fun inferredMapping()=JSONObject("""{"headerRow":0,"dateColumn":0,"narrationColumn":1,"withdrawalColumn":2,"depositColumn":3,"balanceColumn":4,"referenceColumn":5,"valueDateColumn":-1}""")
 @Test fun unfamiliarTableUsesOneSchemaCallThenProgrammaticAmounts()=runBlocking{
  val scope=CoroutineScope(coroutineContext+SupervisorJob());try{
   val h=Harness(scope);var schemaCalls=0;var amountCalls=0;h.schema={schemaCalls++;inferredMapping()};h.model={amountCalls++;response()}
   val c=h.controller;c.setText(unfamiliarStatement());c.analyze();awaitIdle(c)
   assertEquals(1,schemaCalls);assertEquals(0,amountCalls);assertEquals(listOf(100000L,22500L),c.state.value.entries.map{it.amount})
   assertEquals(listOf("in","out"),c.state.value.entries.map{it.direction});assertEquals(1,c.state.value.columnMappedDocuments)
   assertTrue(c.state.value.columnMappings.single().contains("Paid Amount"));assertTrue(c.state.value.entries.all{it.note.contains("Check column mapping")})
   assertTrue(c.state.value.selected.isEmpty());c.toggle(0);assertEquals(setOf(0),c.state.value.selected)
  }finally{scope.cancel()}
 }
 @Test fun modelCannotMapNarrationOrReferenceAsMoneyOrFallBackToAmounts()=runBlocking{
  for(badColumn in listOf(1,5)){
   val scope=CoroutineScope(coroutineContext+SupervisorJob());try{
    val h=Harness(scope);var amountCalls=0;h.schema={inferredMapping().put("withdrawalColumn",badColumn).put("narrationColumn",2).put("referenceColumn",-1)};h.model={amountCalls++;response()}
    val c=h.controller;c.setText(unfamiliarStatement());c.analyze();awaitIdle(c)
    assertEquals(0,amountCalls);assertTrue(c.state.value.entries.isEmpty());assertTrue(c.state.value.partial);assertTrue(c.state.value.warnings.any{it.contains("amount columns")})
   }finally{scope.cancel()}
  }
 }
 @Test fun unknownTableQuotaLeavesNoGuessedEntries()=runBlocking{
  val scope=CoroutineScope(coroutineContext+SupervisorJob());try{
   val h=Harness(scope);var calls=0;h.schema={error("quota exceeded")};h.model={calls++;response()}
   val c=h.controller;c.setText(unfamiliarStatement());c.analyze();awaitIdle(c)
   assertEquals(0,calls);assertTrue(c.state.value.entries.isEmpty());assertTrue(c.state.value.partial);assertTrue(c.state.value.error.contains("usage limit"))
  }finally{scope.cancel()}
 }
 @Test fun hdfcRedactedTemplateDoesNotSpendNanoQuotaOrInventAmounts()=runBlocking{
  val scope=CoroutineScope(coroutineContext+SupervisorJob());try{
   val h=Harness(scope);var calls=0;h.model={calls++;response()};h.schema={calls++;inferredMapping()}
   val preamble=(1..20).joinToString("\n"){"Statement metadata row $it"}
   val header="Date\tNarration\tChq./Ref.No.\tValue Dt\tWithdrawal Amt.\tDeposit Amt.\tClosing Balance"
   val rows=(1..125).joinToString("\n"){"04/11/26\txxx\txxx\t04/11/26\txxx\txxx\txxx"}
   val c=h.controller;c.setText("$preamble\n$header\n$rows");c.analyze();awaitIdle(c)
   assertEquals(0,calls);assertEquals(1,c.state.value.columnMappedDocuments);assertTrue(c.state.value.entries.isEmpty());assertTrue(c.state.value.selected.isEmpty())
   assertTrue(c.state.value.partial);assertTrue(c.state.value.warnings.isNotEmpty())
  }finally{scope.cancel()}
 }
 @Test fun indexedDuplicateMarksMatchFullScanAcrossLargeMixedBatch(){
  val existing=(1..1000).map{i->Entry(id=i.toLong(),amount=i*100L,title="Merchant $i",date="2026-11-04",direction=if(i%2==0)"in"else"out",sourceId="sms:existing:$i")}.toMutableList()
  val rows=(1..1000).map{i->Entry(amount=200_000L+i,title="New merchant $i",date="2026-11-05",direction="out",sourceId="import:new:$i")}.toMutableList()
  // Source identity still blocks even when the amount and direction disagree.
  rows.add(existing[0].copy(id=0,amount=999_999L,direction="in"))
  // A manual/bank likely match remains reviewable, not silently blocked.
  rows.add(existing[1].copy(id=0,title="Different description",sourceId="manual:new"))
  // Same id must never count as a duplicate of itself.
  rows.add(existing[2])
  // A later strong reference wins over an earlier likely match in the same amount group.
  existing.add(Entry(amount=77700L,title="Cafe",date="2026-11-04",direction="out",sourceId="manual:cafe"))
  existing.add(Entry(amount=77700L,title="Cafe",date="2026-11-04",direction="out",sourceId="sms:cafe",transactionRef="UTR123456789012"))
  rows.add(Entry(amount=77700L,title="Cafe",date="2026-11-04",direction="out",sourceId="import:cafe",transactionRef="UTR123456789012"))
  // Earlier batch rows participate, including already-blocked ones.
  rows.add(rows[0].copy(amount=88888L))
  rows.add(rows[1000].copy(amount=99999L))
  val expectedAlready=rows.indices.filter{i->(existing+rows.take(i)).any{entryDuplicate(rows[i],it)?.blocking==true}}.toSet()
  val expectedLikely=rows.indices.filter{i->i !in expectedAlready&&(existing+rows.take(i)).any{entryDuplicate(rows[i],it)?.kind==EntryDuplicateKind.LIKELY}}.toSet()
  assertEquals(expectedAlready to expectedLikely,importDuplicateMarks(rows,existing))
  assertEquals(setOf(1000,1003,1004,1005),expectedAlready);assertEquals(setOf(1001),expectedLikely)
 }
 @Test fun largeStructuredBatchKeepsSelectionAndSavingDuplicateRules()=runBlocking{
  val scope=CoroutineScope(coroutineContext+SupervisorJob());try{
   val h=Harness(scope);h.model={error("Known columns must not call Nano")}
   val header="Date\tNarration\tWithdrawal Amt.\tDeposit Amt."
   val text=header+"\n"+(1..1000).joinToString("\n"){i->"04/11/26\tMerchant $i\t$i.00\t"}
   val c=h.controller;c.setText(text);c.analyze();awaitIdle(c,10_000)
   assertEquals(1000,c.state.value.entries.size);assertEquals(1000,c.state.value.selected.size)
   h.existing.add(c.state.value.entries.first().copy(status="posted"));c.analyze();awaitIdle(c,10_000)
   assertEquals(setOf(0),c.state.value.alreadyImported);assertEquals(999,c.state.value.selected.size)
   c.selectAll(false);assertTrue(c.state.value.selected.isEmpty());c.selectAll(true);assertEquals(999,c.state.value.selected.size)
   var done=false;c.saveSelected{done=true};awaitIdle(c,10_000);assertTrue(done);assertEquals(999,h.saved.size)
  }finally{scope.cancel()}
 }
 @Test fun sourceAndPasswordChangesInvalidatePreviousReview()=runBlocking{
  val scope=CoroutineScope(coroutineContext+SupervisorJob());try{
   val h=Harness(scope);val c=h.controller;c.setText("Coffee INR250");c.analyze();awaitIdle(c);assertEquals(1,c.state.value.entries.size)
   c.setText("Rent INR15000");assertTrue(c.state.value.entries.isEmpty());assertTrue(c.state.value.selected.isEmpty());assertFalse(c.state.value.complete)
   c.analyze();awaitIdle(c);c.setPassword("new password");assertTrue(c.state.value.entries.isEmpty());assertEquals("new password",c.state.value.password)
  }finally{scope.cancel()}
 }
 @Test fun canceledNonCooperativeModelCannotOverwriteRestartedAnalysis()=runBlocking{
  val scope=CoroutineScope(coroutineContext+SupervisorJob());try{
   val h=Harness(scope);var call=0
   h.model={call++;if(call==1)withContext(NonCancellable){delay(80);response("Old")}else response("New")}
   val c=h.controller;c.setText("Old INR250");c.analyze();delay(10);c.cancelWork();assertTrue(c.state.value.partial)
   c.setText("New INR500");c.analyze();awaitIdle(c);delay(100)
   assertEquals("New",c.state.value.entries.single().title);assertEquals(50000L,c.state.value.entries.single().amount)
  }finally{scope.cancel()}
 }
 @Test fun sourceMutationDuringAnalysisCancelsOldWork()=runBlocking{
  val scope=CoroutineScope(coroutineContext+SupervisorJob());try{
   val h=Harness(scope);h.model={withContext(NonCancellable){delay(60);response()}}
   val c=h.controller;c.setText("Coffee INR250");c.analyze();delay(10);c.setText("Rent INR15000");delay(80)
   assertEquals("Rent INR15000",c.state.value.pastedText);assertFalse(c.state.value.working);assertTrue(c.state.value.entries.isEmpty())
  }finally{scope.cancel()}
 }
 @Test fun chunkFailureRetainsOnlyDetectedEntriesAndMarksPartial()=runBlocking{
  val scope=CoroutineScope(coroutineContext+SupervisorJob());try{
   val h=Harness(scope);var calls=0;h.model={calls++;if(calls==2)error("Nano busy")else response()}
   val c=h.controller;c.setText((1..7).joinToString("\n"){"%02d/11/2026 Coffee INR250".format(it)});c.analyze();awaitIdle(c)
   assertEquals(2,calls);assertEquals(1,c.state.value.entries.size);assertTrue(c.state.value.partial);assertFalse(c.state.value.complete)
   assertTrue(c.state.value.warnings.any{it.contains("partial batch")});assertFalse(c.state.value.working)
  }finally{scope.cancel()}
 }
 @Test fun unavailableOrQuotaEngineStopsInsteadOfRetryingEveryChunk()=runBlocking{
  for(message in listOf("Gemini Nano is not ready","quota exceeded","AICore RESOURCE_EXHAUSTED","Nano is busy","background inference forbidden")){
   val scope=CoroutineScope(coroutineContext+SupervisorJob());try{
    val h=Harness(scope);var calls=0;h.model={calls++;error(message)}
    val c=h.controller;c.setText((1..15).joinToString("\n"){"%02d/11/2026 Coffee INR250".format(it)});c.analyze();awaitIdle(c)
    assertEquals(message,1,calls);assertTrue(c.state.value.partial);assertFalse(c.state.value.complete);assertTrue(c.state.value.error.isNotBlank())
   }finally{scope.cancel()}
  }
 }
 @Test fun ordinaryBadChunkDoesNotPreventLaterChunks()=runBlocking{
  val scope=CoroutineScope(coroutineContext+SupervisorJob());try{
   val h=Harness(scope);var calls=0;h.model={calls++;if(calls==2)error("Invalid JSON response")else response()}
   val c=h.controller;c.setText((1..15).joinToString("\n"){"%02d/11/2026 Coffee INR250".format(it)});c.analyze();awaitIdle(c)
   assertEquals(3,calls);assertEquals(2,c.state.value.entries.size);assertTrue(c.state.value.partial)
  }finally{scope.cancel()}
 }
 @Test fun engineTimeoutStopsAndPreservesEarlierDetectedEntries()=runBlocking{
  val scope=CoroutineScope(coroutineContext+SupervisorJob());try{
   val h=Harness(scope);var calls=0;h.model={calls++;if(calls==2)withTimeout(5){delay(50);response()}else response()}
   val c=h.controller;c.setText((1..15).joinToString("\n"){"%02d/11/2026 Coffee INR250".format(it)});c.analyze();awaitIdle(c)
   assertEquals(2,calls);assertEquals(1,c.state.value.entries.size);assertTrue(c.state.value.partial);assertTrue(c.state.value.error.contains("timed out"))
  }finally{scope.cancel()}
 }
 @Test fun unreadableAttachmentDoesNotDiscardValidPastedSource()=runBlocking{
  val scope=CoroutineScope(coroutineContext+SupervisorJob());try{
   val h=Harness(scope);h.reader={_,_,_->error("Wrong password")};val c=h.controller
   c.setText("Coffee INR250");c.addAttachments(listOf(Uri.parse("content://test/statement")));c.setPassword("secret");c.analyze();awaitIdle(c)
   assertEquals(1,c.state.value.entries.size);assertTrue(c.state.value.partial);assertEquals("",c.state.value.password);assertTrue(c.state.value.warnings.any{it.contains("Wrong password")})
  }finally{scope.cancel()}
 }
 @Test fun readerPageSeparatorsDoNotMarkValidBatchPartial()=runBlocking{
  val scope=CoroutineScope(coroutineContext+SupervisorJob());try{
   val h=Harness(scope);val c=h.controller;c.setText("--- Page 1 ---\nAccount no 12345678\nCoffee INR250");c.analyze();awaitIdle(c)
   assertEquals(1,c.state.value.entries.size);assertTrue(c.state.value.complete);assertFalse(c.state.value.partial)
   assertTrue(c.state.value.extractedText.contains("--- Page 1 ---"))
  }finally{scope.cancel()}
 }
 @Test fun rejectedGroundingIsExplicitlyPartial()=runBlocking{
  val scope=CoroutineScope(coroutineContext+SupervisorJob());try{
   val h=Harness(scope);h.model={JSONObject("""{"kind":"entries","entries":[{"amountIndex":999,"direction":"out"}]}""")}
   val c=h.controller;c.setText("Coffee INR250");c.analyze();awaitIdle(c)
   assertTrue(c.state.value.entries.isEmpty());assertTrue(c.state.value.partial);assertFalse(c.state.value.complete);assertTrue(c.state.value.warnings.any{it.contains("source validation")})
  }finally{scope.cancel()}
 }
 @Test fun sameSourceHasStableIdentityDespiteModelWordingAndUserEdits()=runBlocking{
  val scope=CoroutineScope(coroutineContext+SupervisorJob());try{
   val h=Harness(scope);val c=h.controller;c.setText("Coffee INR250");c.analyze();awaitIdle(c);val original=c.state.value.entries.single()
   c.updateEntry(original,original.copy(title="Edited",sourceId="invented",id=900));assertEquals(original.sourceId,c.state.value.entries.single().sourceId);assertEquals(0L,c.state.value.entries.single().id)
   h.model={response("Other wording")};c.analyze();awaitIdle(c);assertEquals(original.sourceId,c.state.value.entries.single().sourceId)
  }finally{scope.cancel()}
 }
 @Test fun newDuplicateAtCommitRequiresAnotherReview()=runBlocking{
  val scope=CoroutineScope(coroutineContext+SupervisorJob());try{
   val h=Harness(scope);val c=h.controller;c.setText("Coffee INR250");c.analyze();awaitIdle(c)
   h.existing.add(c.state.value.entries.single().copy(sourceId="sms:new",status="posted"));var done=false
   c.saveSelected{done=true};awaitIdle(c)
   assertFalse(done);assertTrue(h.saved.isEmpty());assertEquals(setOf(0),c.state.value.duplicates);assertTrue(c.state.value.selected.isEmpty());assertTrue(c.state.value.error.contains("ledger changed"))
   c.toggle(0);c.saveSelected{done=true};awaitIdle(c);assertTrue(done);assertEquals(1,h.saved.size)
  }finally{scope.cancel()}
 }
 @Test fun exactAlreadyImportedSourceIsSkippedAtCommit()=runBlocking{
  val scope=CoroutineScope(coroutineContext+SupervisorJob());try{
   val h=Harness(scope);val c=h.controller;c.setText("Coffee INR250");c.analyze();awaitIdle(c)
   h.existing.add(c.state.value.entries.single().copy(status="posted"));var done=false;c.saveSelected{done=true};awaitIdle(c)
   assertTrue(done);assertTrue(h.saved.isEmpty())
  }finally{scope.cancel()}
 }
 @Test fun lifecycleCancellationCannotInterruptStartedCommit()=runBlocking{
  val scope=CoroutineScope(coroutineContext+SupervisorJob())
  val h=Harness(scope);val started=CompletableDeferred<Unit>();var done=false
  h.writer={rows->started.complete(Unit);delay(60);h.saved.addAll(rows)}
  val c=h.controller;c.setText("Coffee INR250");c.analyze();awaitIdle(c);c.saveSelected{done=true};started.await()
  c.cancelWork();c.reset();scope.cancel();withTimeout(1000){while(!done)delay(5)}
  assertEquals(1,h.saved.size);assertFalse(c.state.value.saving);assertFalse(c.state.value.working)
 }
 @Test fun failedCommitRetainsReviewAndCanRetry()=runBlocking{
  val scope=CoroutineScope(coroutineContext+SupervisorJob());try{
   val h=Harness(scope);var attempts=0;h.writer={rows->attempts++;if(attempts==1)error("Disk busy")else h.saved.addAll(rows)}
   val c=h.controller;c.setText("Coffee INR250");c.analyze();awaitIdle(c);c.saveSelected{};awaitIdle(c)
   assertEquals(1,c.state.value.entries.size);assertFalse(c.state.value.saving);assertTrue(c.state.value.error.isNotBlank())
   var done=false;c.saveSelected{done=true};awaitIdle(c);assertTrue(done);assertEquals(1,h.saved.size)
  }finally{scope.cancel()}
 }
}
