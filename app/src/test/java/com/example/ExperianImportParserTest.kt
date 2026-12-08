package com.example

import com.example.data.manual.EXPERIAN_REPORT_URL
import com.example.data.manual.ExperianImportParser
import com.example.data.model.AccountCategory
import java.time.LocalDate
import java.time.ZoneOffset
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExperianImportParserTest {

  @Test
  fun `only HTTPS Experian credit report paths are accepted`() {
    assertTrue(ExperianImportParser.isExperianReportUrl(EXPERIAN_REPORT_URL))
    assertTrue(
      ExperianImportParser.isExperianReportUrl(
        "https://usa.experian.com/mfe/credit/report/experian/now"
      )
    )
    assertTrue(
      ExperianImportParser.isExperianReportUrl(
        "https://usa.experian.com/mfe/credit/report/experian/123?view=accounts"
      )
    )
    assertFalse(ExperianImportParser.isExperianReportUrl("http://usa.experian.com/mfe/credit/report/"))
    assertFalse(ExperianImportParser.isExperianReportUrl("https://usa.experian.com.evil.test/mfe/credit/report/"))
    assertFalse(ExperianImportParser.isExperianReportUrl("https://login.usa.experian.com/mfe/credit/report/"))
    assertFalse(ExperianImportParser.isExperianReportUrl("https://usa.experian.com/profile"))
    assertFalse(ExperianImportParser.isExperianReportUrl("https://usa.experian.com:444/mfe/credit/report/"))
  }

  @Test
  fun `parses account suggestions and keeps reported date separate`() {
    val payload =
      JSONObject()
        .put("url", "${EXPERIAN_REPORT_URL}experian/123")
        .put("ok", true)
        .put(
          "accounts",
          JSONArray()
            .put(
              JSONObject()
                .put("institution", "Capital One Card ****1234")
                .put("balanceText", "-$1,234.56")
                .put("reportedDateText", "Jan 3, 2025")
                .put("category", "CREDIT_CARDS")
            )
            .put(
              JSONObject()
                .put("institution", "Auto Lender Account ending in 987654")
                .put("balanceText", "$0")
                .put("reportedDateText", "12/31/25")
                .put("category", "LOANS_MORTGAGE")
            )
            .put(
              JSONObject()
                .put("institution", "Balance unavailable")
                .put("balanceText", "")
                .put("category", "CREDIT_CARDS")
            ),
        )

    val result = ExperianImportParser.parseJavascriptResult(JSONObject.quote(payload.toString()))

    assertEquals(null, result.error)
    assertEquals(2, result.accounts.size)
    assertEquals("Capital One Card", result.accounts[0].institutionName)
    assertEquals(AccountCategory.CREDIT_CARDS, result.accounts[0].category)
    assertEquals(123456L, result.accounts[0].balanceCents)
    assertEquals(epochDay("2025-01-03"), result.accounts[0].sourceReportedAtEpochMs)
    assertEquals("Auto Lender", result.accounts[1].institutionName)
    assertEquals(AccountCategory.LOANS_MORTGAGE, result.accounts[1].category)
    assertEquals(0L, result.accounts[1].balanceCents)
    assertEquals(epochDay("2025-12-31"), result.accounts[1].sourceReportedAtEpochMs)
  }

  @Test
  fun `rejects scan payloads from other pages and reports missing account data`() {
    val wrongPage =
      JSONObject()
        .put("url", "https://example.com/mfe/credit/report/")
        .put("ok", true)
        .put("accounts", JSONArray().put(JSONObject().put("institution", "Bank").put("balanceText", "$10")))
    val wrongPageResult = ExperianImportParser.parseJavascriptResult(JSONObject.quote(wrongPage.toString()))
    assertNotNull(wrongPageResult.error)
    assertTrue(wrongPageResult.accounts.isEmpty())

    val noRows =
      JSONObject()
        .put("url", EXPERIAN_REPORT_URL)
        .put("ok", false)
        .put("message", "The report account section is not ready yet.")
    val noRowsResult = ExperianImportParser.parseJavascriptResult(JSONObject.quote(noRows.toString()))
    assertEquals("The report account section is not ready yet.", noRowsResult.error)
    assertTrue(noRowsResult.accounts.isEmpty())
    assertNotNull(ExperianImportParser.parseJavascriptResult(null).error)
  }

  private fun epochDay(date: String): Long =
    LocalDate.parse(date).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
}