package com.example.data.manual

import com.example.data.model.AccountCategory
import java.net.URI
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeFormatterBuilder
import java.time.temporal.ChronoField
import java.util.Locale
import kotlin.math.abs
import org.json.JSONObject
import org.json.JSONTokener

const val EXPERIAN_REPORT_URL = "https://usa.experian.com/mfe/credit/report/experian/now"

data class ExperianAccountDraft(
  val institutionName: String,
  val category: AccountCategory,
  val balanceCents: Long,
  val sourceReportedAtEpochMs: Long?,
)

data class ExperianScanResult(
  val accounts: List<ExperianAccountDraft> = emptyList(),
  val error: String? = null,
)

object ExperianImportParser {
  private val dateFormatters =
    listOf(
      DateTimeFormatter.ISO_LOCAL_DATE,
      DateTimeFormatter.ofPattern("M/d/uuuu", Locale.US),
      DateTimeFormatter.ofPattern("MM/dd/uuuu", Locale.US),
      DateTimeFormatterBuilder()
        .appendPattern("M/d/")
        .appendValueReduced(ChronoField.YEAR, 2, 2, 2000)
        .toFormatter(Locale.US),
      DateTimeFormatterBuilder()
        .parseCaseInsensitive()
        .appendPattern("MMM d, uuuu")
        .toFormatter(Locale.US),
      DateTimeFormatterBuilder()
        .parseCaseInsensitive()
        .appendPattern("MMMM d, uuuu")
        .toFormatter(Locale.US),
      DateTimeFormatterBuilder()
        .parseCaseInsensitive()
        .appendPattern("MMM d uuuu")
        .toFormatter(Locale.US),
    )

  fun isExperianReportUrl(url: String?): Boolean {
    val uri = url?.let { runCatching { URI(it) }.getOrNull() } ?: return false
    val path = (uri.path?.lowercase(Locale.ROOT) ?: return false).trimEnd('/')
    return uri.scheme.equals("https", ignoreCase = true) &&
      uri.host.equals("usa.experian.com", ignoreCase = true) &&
      uri.userInfo == null &&
      (uri.port == -1 || uri.port == 443) &&
      path == "/mfe/credit/report/experian/now"
  }

  fun isExperianAppHost(url: String?): Boolean {
    val uri = url?.let { runCatching { URI(it) }.getOrNull() } ?: return false
    val host = uri.host?.lowercase(Locale.ROOT) ?: return false
    return uri.scheme.equals("https", ignoreCase = true) &&
      uri.userInfo == null &&
      (uri.port == -1 || uri.port == 443) &&
      (host == "experian.com" || host.endsWith(".experian.com"))
  }

  fun isExperianAuthUrl(url: String?): Boolean {
    val uri = url?.let { runCatching { URI(it) }.getOrNull() } ?: return false
    val host = uri.host?.lowercase(Locale.ROOT) ?: return false
    if (
      host == "accounts.google.com" ||
        host == "appleid.apple.com" ||
        host.startsWith("login.") ||
        host.startsWith("signin.") ||
        host.startsWith("auth.") ||
        host.startsWith("sso.") ||
        host.startsWith("idp.")
    ) {
      return true
    }
    val combined =
      "${uri.path.orEmpty()}?${uri.query.orEmpty()}".lowercase(Locale.ROOT)
    return AUTH_URL_PATTERN.containsMatchIn(combined)
  }

  fun shouldNavigateToReportAfterAuth(
    url: String?,
    sawAuthFlow: Boolean,
    isAuthUi: Boolean,
    hasAuthenticatedUi: Boolean,
    pageReady: Boolean,
    alreadyNavigated: Boolean,
  ): Boolean {
    if (alreadyNavigated || !pageReady || isAuthUi) return false
    if (isExperianReportUrl(url) || isExperianAuthUrl(url) || !isExperianAppHost(url)) {
      return false
    }
    return sawAuthFlow || hasAuthenticatedUi
  }

  private val AUTH_URL_PATTERN =
    Regex("(?:^|[/=?&_\\-])(login|signin|sign-in|signon|auth|oauth|sso|idp|mfa|otp|2fa|verify|verification|passkey|challenge|forgot|reset|register|enroll|logout|signout)(?:[/=?&_\\-]|$)")

  fun parseJavascriptResult(encodedResult: String?): ExperianScanResult {
    if (encodedResult.isNullOrBlank() || encodedResult == "null") {
      return ExperianScanResult(error = "Could not read the report. Try scanning again.")
    }
    val decoded = runCatching { JSONTokener(encodedResult).nextValue() }.getOrNull()
    val payload =
      when (decoded) {
        is String -> runCatching { JSONObject(decoded) }.getOrNull()
        is JSONObject -> decoded
        else -> null
      } ?: return ExperianScanResult(error = "Could not read the report. Try scanning again.")

    if (!isExperianReportUrl(payload.optString("url"))) {
      return ExperianScanResult(error = "Open your Experian credit report before scanning.")
    }
    if (!payload.optBoolean("ok")) {
      return ExperianScanResult(
        error = payload.optString("message").takeIf { it.isNotBlank() }
          ?: "The report account section is not ready yet. Try again after it loads."
      )
    }

    val rows = payload.optJSONArray("accounts")
    if (rows == null || rows.length() == 0) {
      return ExperianScanResult(
        error = "No account balances were found. Wait for the report to finish loading, then scan again."
      )
    }

    val accounts = buildList {
      for (index in 0 until rows.length()) {
        val row = rows.optJSONObject(index) ?: continue
        val name = cleanInstitutionName(row.optString("institution"))
        val rawBalance = row.optString("balanceText")
        val parsedBalance = CurrencyParser.parse(rawBalance) ?: continue
        if (name.isBlank() || parsedBalance.cents == Long.MIN_VALUE) continue
        add(
          ExperianAccountDraft(
            institutionName = name,
            category = parseCategory(row.optString("category")),
            balanceCents = abs(parsedBalance.cents),
            sourceReportedAtEpochMs = parseReportedDate(row.optString("reportedDateText")),
          )
        )
      }
    }

    return if (accounts.isEmpty()) {
      ExperianScanResult(
        error = "No labeled account balances could be read. Review the report and try scanning again."
      )
    } else {
      ExperianScanResult(accounts = accounts)
    }
  }

  private fun cleanInstitutionName(raw: String): String =
    raw.replace(Regex("\\s+"), " ")
      .replace(Regex("(?i)\\b(?:account|acct)(?:\\s+number)?\\s*(?:ending\\s+in\\s*)?[*xX•-]*\\s*\\d{3,}\\b"), "")
      .replace(Regex("\\s+[*xX•-]*\\s*\\d{4,}$"), "")
      .trim()
      .take(100)

  private fun parseCategory(raw: String): AccountCategory =
    runCatching { AccountCategory.valueOf(raw) }.getOrDefault(AccountCategory.CREDIT_CARDS)

  private fun parseReportedDate(raw: String): Long? {
    val date = raw.trim().trimEnd('.', ',', ':')
    val parsed =
      dateFormatters.firstNotNullOfOrNull { formatter ->
        runCatching { LocalDate.parse(date, formatter) }.getOrNull()
      } ?: return null
    return parsed.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
  }
}