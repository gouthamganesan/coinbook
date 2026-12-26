package dev.goutham.chit

import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test

class DraftAnalyzerTest {
 @Test fun waitsForPauseAndOnlyAnalyzesLatestText() = runBlocking {
  val calls=mutableListOf<String>();val results=mutableListOf<String>()
  val analyzer=DraftAnalyzer(this,{s:String->calls.add(s);s},{_,s->results.add(s)},{throw it},{},{it.length>=4},60)
  analyzer.setActive(true)
  analyzer.update("250 cof")
  delay(20)
  analyzer.update("250 coffee")
  delay(20)
  assertTrue(calls.isEmpty())
  withTimeout(1000){while(results.isEmpty())delay(5)}
  assertEquals(listOf("250 coffee"),calls)
  assertEquals(calls,results)
 }

 @Test fun editedDraftDiscardsLateUncancellableResponse() = runBlocking {
  val firstStarted=CompletableDeferred<Unit>();val releaseFirst=CompletableDeferred<Unit>()
  val results=mutableListOf<String>();var analyzing=false
  val analyzer=DraftAnalyzer(this,{s:String->
   if(s=="old"){firstStarted.complete(Unit);withContext(NonCancellable){releaseFirst.await()}};s
  },{_,s->results.add(s)},{throw it},{analyzing=it},{true},0)
  analyzer.setActive(true);analyzer.update("old");firstStarted.await()
  analyzer.update("new")
  withTimeout(1000){while(results.isEmpty())delay(5)}
  releaseFirst.complete(Unit);delay(20)
  assertEquals(listOf("new"),results);assertFalse(analyzing)
 }

 @Test fun backgroundCancelsAndResumesUnfinishedDraft() = runBlocking {
  val calls=mutableListOf<String>()
  val analyzer=DraftAnalyzer(this,{s:String->calls.add(s);s},{_,_->},{throw it},{},{true},40)
  analyzer.setActive(true);analyzer.update("250 coffee");analyzer.setActive(false)
  delay(70);assertTrue(calls.isEmpty())
  analyzer.setActive(true)
  withTimeout(1000){while(calls.isEmpty())delay(5)}
  assertEquals(listOf("250 coffee"),calls)
 }

 @Test fun dismissPreventsAutomaticReappearanceUntilAnotherEdit() = runBlocking {
  val calls=mutableListOf<String>()
  val analyzer=DraftAnalyzer(this,{s:String->calls.add(s);s},{_,_->},{throw it},{},{true},20)
  analyzer.setActive(true);analyzer.update("250 coffee");analyzer.dismiss()
  analyzer.setActive(false);analyzer.setActive(true)
  delay(50);assertTrue(calls.isEmpty())
  analyzer.update("300 coffee")
  withTimeout(1000){while(calls.isEmpty())delay(5)}
  assertEquals(listOf("300 coffee"),calls)
 }

 @Test fun immediateSubmitReplacesPendingAutomaticRequest() = runBlocking {
  val calls=mutableListOf<String>()
  val analyzer=DraftAnalyzer(this,{s:String->calls.add(s);s},{_,_->},{throw it},{},{true},80)
  analyzer.setActive(true);analyzer.update("250 coffee");analyzer.submit("250 coffee")
  withTimeout(1000){while(calls.isEmpty())delay(5)}
  delay(100)
  assertEquals(listOf("250 coffee"),calls)
 }

 @Test fun errorDoesNotLoopAndExplicitRetryWorks() = runBlocking {
  var attempts=0;var errors=0
  val analyzer=DraftAnalyzer(this,{_:String->attempts++;error("unavailable")},{_,_:Nothing->},{errors++},{},{true},0)
  analyzer.setActive(true);analyzer.update("250 coffee")
  withTimeout(1000){while(errors==0)delay(5)}
  analyzer.setActive(false);analyzer.setActive(true);delay(20)
  assertEquals(1,attempts)
  analyzer.submit("250 coffee")
  withTimeout(1000){while(errors<2)delay(5)}
  assertEquals(2,attempts)
 }

 @Test fun clearingDraftCancelsPendingAnalysis() = runBlocking {
  val calls=mutableListOf<String>()
  val analyzer=DraftAnalyzer(this,{s:String->calls.add(s);s},{_,_->},{throw it},{},{it.length>=4},40)
  analyzer.setActive(true);analyzer.update("250 coffee");analyzer.update("")
  delay(70);assertTrue(calls.isEmpty())
 }
}
