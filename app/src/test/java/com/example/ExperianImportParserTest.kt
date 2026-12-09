package com.example

import com.example.data.manual.EXPERIAN_LOGIN_URL
import com.example.data.manual.EXPERIAN_REPORT_URL
import com.example.data.manual.ExperianImportParser
import com.example.data.model.AccountCategory
import com.example.data.model.InstitutionCatalog
import com.example.ui.browser.ExperianImportScripts
import java.time.LocalDate
import java.time.ZoneOffset
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExperianImportParserTest {

  @Test
  fun `only exact HTTPS Experian credit report path is accepted`() {
    assertTrue(ExperianImportParser.isExperianReportUrl(EXPERIAN_REPORT_URL))
    assertTrue(
      ExperianImportParser.isExperianReportUrl(
        "https://usa.experian.com/mfe/credit/report/experian/now/"
      )
    )
    assertTrue(
      ExperianImportParser.isExperianReportUrl(
        "https://usa.experian.com/mfe/credit/report/experian/now?view=accounts"
      )
    )
    assertFalse(ExperianImportParser.isExperianReportUrl("https://usa.experian.com/mfe/credit/report"))
    assertFalse(
      ExperianImportParser.isExperianReportUrl(
        "https://usa.experian.com/mfe/credit/report/experian/123?view=accounts"
      )
    )
    assertFalse(ExperianImportParser.isExperianReportUrl("http://usa.experian.com/mfe/credit/report/experian/now"))
    assertFalse(ExperianImportParser.isExperianReportUrl("https://usa.experian.com.evil.test/mfe/credit/report/experian/now"))
    assertFalse(ExperianImportParser.isExperianReportUrl("https://login.usa.experian.com/mfe/credit/report/experian/now"))
    assertFalse(ExperianImportParser.isExperianReportUrl("https://usa.experian.com/profile"))
    assertFalse(ExperianImportParser.isExperianReportUrl("https://usa.experian.com:444/mfe/credit/report/experian/now"))
  }

  @Test
  fun `detects Experian auth pages and post-authentication redirect candidates`() {
    assertEquals("https://usa.experian.com/login/index", EXPERIAN_LOGIN_URL)
    assertTrue(ExperianImportParser.isExperianAuthUrl(EXPERIAN_LOGIN_URL))
    assertTrue(ExperianImportParser.isExperianAuthUrl("https://usa.experian.com/login"))
    assertTrue(ExperianImportParser.isExperianAuthUrl("https://usa.experian.com/mfe/signin"))
    assertTrue(ExperianImportParser.isExperianAuthUrl("https://accounts.google.com/o/oauth2/v2/auth"))
    assertFalse(ExperianImportParser.isExperianAuthUrl("https://usa.experian.com/mfe/member/home"))

    assertTrue(
      ExperianImportParser.shouldNavigateToReportAfterAuth(
        url = "https://usa.experian.com/mfe/member/home",
        sawAuthFlow = true,
        isAuthUi = false,
        hasAuthenticatedUi = false,
        pageReady = true,
        alreadyNavigated = false,
        hasSessionCookie = true,
      )
    )
    assertTrue(
      ExperianImportParser.shouldNavigateToReportAfterAuth(
        url = "https://usa.experian.com/dashboard",
        sawAuthFlow = false,
        isAuthUi = false,
        hasAuthenticatedUi = true,
        pageReady = true,
        alreadyNavigated = false,
      )
    )
    assertFalse(
      ExperianImportParser.shouldNavigateToReportAfterAuth(
        url = EXPERIAN_LOGIN_URL,
        sawAuthFlow = true,
        isAuthUi = true,
        hasAuthenticatedUi = false,
        pageReady = true,
        alreadyNavigated = false,
        hasSessionCookie = true,
      )
    )
    assertFalse(
      ExperianImportParser.shouldNavigateToReportAfterAuth(
        url = EXPERIAN_LOGIN_URL,
        sawAuthFlow = true,
        isAuthUi = false,
        hasAuthenticatedUi = false,
        pageReady = true,
        alreadyNavigated = false,
        hasSessionCookie = true,
      )
    )
    assertFalse(
      ExperianImportParser.shouldNavigateToReportAfterAuth(
        url = EXPERIAN_REPORT_URL,
        sawAuthFlow = true,
        isAuthUi = false,
        hasAuthenticatedUi = true,
        pageReady = true,
        alreadyNavigated = false,
        hasSessionCookie = true,
      )
    )
    assertFalse(
      ExperianImportParser.shouldNavigateToReportAfterAuth(
        url = "https://usa.experian.com/mfe/member/home",
        sawAuthFlow = true,
        isAuthUi = true,
        hasAuthenticatedUi = false,
        pageReady = true,
        alreadyNavigated = false,
      )
    )
    assertFalse(
      ExperianImportParser.shouldNavigateToReportAfterAuth(
        url = "https://usa.experian.com/mfe/member/home",
        sawAuthFlow = true,
        isAuthUi = false,
        hasAuthenticatedUi = true,
        pageReady = false,
        alreadyNavigated = false,
      )
    )
    assertFalse(
      ExperianImportParser.shouldNavigateToReportAfterAuth(
        url = "https://usa.experian.com/mfe/member/home",
        sawAuthFlow = true,
        isAuthUi = false,
        hasAuthenticatedUi = true,
        pageReady = true,
        alreadyNavigated = true,
      )
    )

    assertFalse(
      ExperianImportParser.isExperianSessionAuthenticated(
        url = EXPERIAN_LOGIN_URL,
        isAuthUi = true,
        hasAuthenticatedUi = false,
        pageReady = true,
        sawAuthCompletion = false,
      )
    )
    assertFalse(
      ExperianImportParser.isExperianSessionAuthenticated(
        url = EXPERIAN_REPORT_URL,
        isAuthUi = false,
        hasAuthenticatedUi = false,
        pageReady = false,
        sawAuthCompletion = false,
      )
    )
    assertTrue(
      ExperianImportParser.isExperianSessionAuthenticated(
        url = EXPERIAN_REPORT_URL,
        isAuthUi = false,
        hasAuthenticatedUi = false,
        pageReady = true,
        sawAuthCompletion = true,
      )
    )
    assertTrue(
      ExperianImportParser.isExperianSessionAuthenticated(
        url = EXPERIAN_REPORT_URL,
        isAuthUi = false,
        hasAuthenticatedUi = true,
        pageReady = true,
        sawAuthCompletion = false,
      )
    )
  }

  @Test
  fun `parses session_id cookies, phone hints, and 6-digit SMS verification codes`() {
    assertEquals(
      "abc123XYZ",
      ExperianImportParser.extractCookieValue("foo=bar; session_id=abc123XYZ; theme=dark", "session_id"),
    )
    assertTrue(ExperianImportParser.hasSessionIdCookie("a=1; SESSION_ID=\"tok_999\""))
    assertFalse(ExperianImportParser.hasSessionIdCookie("a=1; session_id=; theme=light"))
    assertFalse(ExperianImportParser.hasSessionIdCookie("session_id=deleted"))
    assertNull(ExperianImportParser.extractCookieValue("other=value", "session_id"))

    assertEquals("5552345678", ExperianImportParser.normalizePhoneHintForLogin("+15552345678"))
    assertEquals("5552345678", ExperianImportParser.normalizePhoneHintForLogin("+1 (555) 234-5678"))
    assertEquals("5552345678", ExperianImportParser.normalizePhoneHintForLogin("555-234-5678"))
    assertEquals("+447911123456", ExperianImportParser.normalizePhoneHintForLogin("+447911123456"))
    assertEquals("", ExperianImportParser.normalizePhoneHintForLogin("   "))

    assertEquals(
      "482910",
      ExperianImportParser.extractVerificationCode("Experian: Your security code is 482910. Do not share it."),
    )
    assertEquals(
      "482910",
      ExperianImportParser.extractVerificationCode("Your Experian confirmation code is 482910."),
    )
    assertEquals(
      "482910",
      ExperianImportParser.extractVerificationCode("Experian confirmation code: 482-910"),
    )
    assertEquals(
      "004192",
      ExperianImportParser.extractVerificationCode("004192 is your Experian one-time verification code."),
    )
    assertNull(ExperianImportParser.extractVerificationCode("Call 800-555-1234 for Experian support."))
    assertNull(ExperianImportParser.extractVerificationCode(null))

    val inspectScript = ExperianImportScripts.INSPECT_AUTH_STATE
    assertTrue(inspectScript.contains("needsPhoneField"))
    assertTrue(inspectScript.contains("needsOtp"))
    assertTrue(inspectScript.contains("confirmation"))
    assertTrue(inspectScript.contains("IFRAME"))
    assertTrue(inspectScript.contains("shadowRoot"))

    val fillPhoneScript = ExperianImportScripts.fillLoginIdentifier("5552345678")
    assertTrue(fillPhoneScript.contains("\"5552345678\""))
    assertTrue(fillPhoneScript.contains("HTMLInputElement"))

    val fillOtpScript = ExperianImportScripts.fillVerificationCode("482910")
    assertTrue(fillOtpScript.contains("\"482910\""))
    assertTrue(fillOtpScript.contains("confirmation"))
    assertTrue(fillOtpScript.contains("InputEvent"))
    assertTrue(fillOtpScript.contains("maxlength"))
  }

  @Test
  fun `infers institutions, account labels, categories, and deterministic ids from Experian report rows`() {
    val payload =
      JSONObject()
        .put("url", EXPERIAN_REPORT_URL)
        .put("ok", true)
        .put(
          "accounts",
          JSONArray()
            .put(
              JSONObject()
                .put("institution", "INDEPENDENTBANK")
                .put("balanceText", "$114")
                .put("reportedDateText", "Oct 31, 2026")
                .put("category", "CREDIT_CARDS")
                .put("sectionKind", "credit_card")
            )
            .put(
              JSONObject()
                .put("institution", "UAS/LAKE TRUST CREDIT")
                .put("balanceText", "$35,560")
                .put("reportedDateText", "Oct 31, 2026")
                .put("category", "CREDIT_CARDS")
                .put("sectionKind", "credit_card")
            )
            .put(
              JSONObject()
                .put("institution", "US BANK/ACG AAA")
                .put("balanceText", "$5,060")
                .put("reportedDateText", "Nov 19, 2026")
                .put("category", "CREDIT_CARDS")
                .put("sectionKind", "credit_card")
            )
            .put(
              JSONObject()
                .put("institution", "Capital One Card ****1234")
                .put("balanceText", "-$1,234.56")
                .put("reportedDateText", "Jan 3, 2025")
                .put("category", "CREDIT_CARDS")
                .put("sectionKind", "credit_card")
            )
            .put(
              JSONObject()
                .put("institution", "ACME AUTO FINANCE Account ending in 987654")
                .put("balanceText", "$25,304")
                .put("reportedDateText", "Nov 14, 2026")
                .put("category", "LOANS_MORTGAGE")
                .put("sectionKind", "auto_loan")
            )
            .put(
              JSONObject()
                .put("institution", "ONITY MORTGAGE")
                .put("balanceText", "$45,705")
                .put("reportedDateText", "Nov 10, 2026")
                .put("category", "LOANS_MORTGAGE")
                .put("sectionKind", "real_estate")
            )
            .put(
              JSONObject()
                .put("institution", "AIDVANTAGE")
                .put("balanceText", "$53,717")
                .put("reportedDateText", "12/31/25")
                .put("category", "LOANS_MORTGAGE")
                .put("sectionKind", "student_loan")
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
    assertEquals(7, result.accounts.size)

    assertEquals("Independent Bank", result.accounts[0].institutionName)
    assertEquals("Credit Card", result.accounts[0].accountLabel)
    assertEquals(11400L, result.accounts[0].balanceCents)
    assertEquals(epochDay("2026-10-31"), result.accounts[0].sourceReportedAtEpochMs)
    assertEquals("experian:cc:independentbank", result.accounts[0].externalAccountId)

    assertEquals("Lake Trust Credit Union", result.accounts[1].institutionName)
    assertEquals(3556000L, result.accounts[1].balanceCents)
    assertEquals("experian:cc:laketrust", result.accounts[1].externalAccountId)

    assertEquals("AAA Daily Advantage (U.S. Bank)", result.accounts[2].institutionName)
    assertEquals("Credit Card", result.accounts[2].accountLabel)
    assertEquals(506000L, result.accounts[2].balanceCents)
    assertEquals(epochDay("2026-11-19"), result.accounts[2].sourceReportedAtEpochMs)
    assertEquals("experian:cc:aaausbank", result.accounts[2].externalAccountId)

    assertEquals("Capital One", result.accounts[3].institutionName)
    assertEquals(123456L, result.accounts[3].balanceCents)
    assertEquals(epochDay("2025-01-03"), result.accounts[3].sourceReportedAtEpochMs)

    assertEquals("Acme Auto Finance", result.accounts[4].institutionName)
    assertEquals("Auto Loan", result.accounts[4].accountLabel)
    assertEquals(AccountCategory.LOANS_MORTGAGE, result.accounts[4].category)
    assertEquals(2530400L, result.accounts[4].balanceCents)

    assertEquals("Onity Mortgage", result.accounts[5].institutionName)
    assertEquals("Mortgage", result.accounts[5].accountLabel)
    assertEquals(AccountCategory.LOANS_MORTGAGE, result.accounts[5].category)
    assertEquals(4570500L, result.accounts[5].balanceCents)

    assertEquals("Aidvantage", result.accounts[6].institutionName)
    assertEquals("Student Loan", result.accounts[6].accountLabel)
    assertEquals(epochDay("2025-12-31"), result.accounts[6].sourceReportedAtEpochMs)
  }

  @Test
  fun `institution catalog matches co-branded and abbreviated Experian strings cleanly`() {
    assertEquals("aaa_us_bank", InstitutionCatalog.matchByInstitutionName("US BANK/ACG AAA")?.id)
    assertEquals("aaa_us_bank", InstitutionCatalog.matchByInstitutionName("USBANK/ACG AAA")?.id)
    assertEquals("lake_trust", InstitutionCatalog.matchByInstitutionName("UAS/LAKE TRUST CREDIT")?.id)
    assertEquals("lake_trust", InstitutionCatalog.matchByInstitutionName("UAS/LAKETRUST CREDIT")?.id)
    assertEquals("uas", InstitutionCatalog.matchByInstitutionName("UAS")?.id)
    assertEquals("independent_bank", InstitutionCatalog.matchByInstitutionName("INDEPENDENT BANK")?.id)
    assertEquals("independent_bank", InstitutionCatalog.matchByInstitutionName("INDEPENDENTBANK")?.id)
    assertEquals("us_bank", InstitutionCatalog.matchByInstitutionName("U.S. Bank")?.id)
  }

  @Test
  fun `Experian scanner script handles Shadow DOM Atlas rows and all report sections`() {
    val script = ExperianImportScripts.SCAN_REPORT
    assertTrue(script.contains("#accountsCredit"))
    assertTrue(script.contains("#accountsAutoLoans"))
    assertTrue(script.contains("#accountsRealEstateLoans"))
    assertTrue(script.contains("#accountsStudentLoans"))
    assertTrue(script.contains("shadowRoot"))
    assertTrue(script.contains("ATLAS-CREDIT-LIST-ROW"))
    assertTrue(script.contains("cr-accounts-link-"))
    assertTrue(script.contains("app-self-reported-accounts"))
    assertTrue(script.contains("credit-cards-perks-desktop"))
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