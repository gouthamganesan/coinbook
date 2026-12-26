package dev.goutham.chit

import java.io.File
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Opt-in local verification. No personal workbook is copied to the project or printed. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk=[34],manifest=Config.NONE)
class StatementLocalFileTest {
 @Test fun suppliedRedactedHdfcTemplateMatchesWithoutModel(){
  val path=System.getenv("CHIT_TEST_HDFC_TEMPLATE").orEmpty();assumeTrue(path.isNotBlank())
  val text=readXlsx(File(path));val result=structuredStatementEntries(text,categories)
  assertTrue("Expected known HDFC header mapping",result.recognized)
  assertEquals("Redacted amounts must never generate entries",0,result.entries.size)
  assertTrue("Expected compact redaction warning",result.warnings.any{it.startsWith("125 rows:")&&it.contains("redacted")})
  assertEquals("Unexpected separator/footer warning",1,result.warnings.size)
  assertTrue(result.mapping.contains("Withdrawal Amt. → Expense"))
  assertTrue(result.mapping.contains("Deposit Amt. → Income"))
 }
}
