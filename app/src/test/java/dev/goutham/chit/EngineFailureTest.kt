package dev.goutham.chit

import org.junit.Assert.*
import org.junit.Test

class EngineFailureTest {
 @Test fun modelTroubleNeverCountsAgainstAMessage(){
  for(m in listOf("Gemini Nano is not ready. Open settings","Quota exceeded","AICore is busy","Blocked in background"))assertTrue(m,engineFailure(Exception(m)))
  for(m in listOf("Amount evidence not found; message kept for retry","Direction missing","Unrecognized model response"))assertFalse(m,engineFailure(Exception(m)))
 }
}
