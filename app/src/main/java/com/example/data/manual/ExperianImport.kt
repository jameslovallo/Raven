package com.example.data.manual

import com.example.data.model.AccountCategory
import com.example.data.model.InstitutionCatalog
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

const val EXPERIAN_LOGIN_URL = "https://usa.experian.com/login/index"
const val EXPERIAN_REPORT_URL = "https://usa.experian.com/mfe/credit/report/experian/now"
const val EXPERIAN_CONNECTION_ID = "experian_report"

data class ExperianAccountDraft(
  val institutionName: String,
  val category: AccountCategory,
  val balanceCents: Long,
  val sourceReportedAtEpochMs: Long?,
  val accountLabel: String = "",
  val externalAccountId: String? = null,
  val rawInstitutionName: String = institutionName,
)

data class ExperianScanResult(
  val accounts: List<ExperianAccountDraft> = emptyList(),
  val error: String? = null,
)

object ExperianImportParser {
  private val preserveAcronyms =
    setOf(
      "US",
      "U.S.",
      "UAS",
      "CU",
      "FCU",
      "MSU",
      "MSUFCU",
      "FSB",
      "NA",
      "LLC",
      "ACG",
      "AAA",
      "BMO",
      "TD",
      "PNC",
      "HSBC",
      "RBC",
      "GE",
      "GM",
      "BMW",
      "HELOC",
      "IRA",
      "MOHELA",
    )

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
    hasSessionCookie: Boolean = false,
  ): Boolean {
    if (alreadyNavigated || !pageReady || isAuthUi) return false
    if (isExperianReportUrl(url) || !isExperianAppHost(url)) {
      return false
    }
    if (isExperianAuthUrl(url) && !hasAuthenticatedUi) {
      return false
    }
    return sawAuthFlow || hasAuthenticatedUi || hasSessionCookie
  }

  fun isExperianSessionAuthenticated(
    url: String?,
    isAuthUi: Boolean,
    hasAuthenticatedUi: Boolean,
    pageReady: Boolean,
    sawAuthCompletion: Boolean,
  ): Boolean {
    if (isAuthUi) return false
    if (isExperianAuthUrl(url) && !hasAuthenticatedUi) return false
    if (!isExperianAppHost(url)) return false
    if (hasAuthenticatedUi) return true
    return pageReady && sawAuthCompletion
  }

  fun extractCookieValue(cookieHeader: String?, cookieName: String): String? {
    if (cookieHeader.isNullOrBlank() || cookieName.isBlank()) return null
    val target = cookieName.lowercase(Locale.ROOT)
    return cookieHeader
      .split(';')
      .asSequence()
      .mapNotNull { part ->
        val trimmed = part.trim()
        val eq = trimmed.indexOf('=')
        if (eq <= 0) return@mapNotNull null
        val name = trimmed.substring(0, eq).trim().lowercase(Locale.ROOT)
        val value = trimmed.substring(eq + 1).trim().trim('"')
        if (name == target) value else null
      }
      .firstOrNull { value ->
        value.isNotBlank() &&
          !value.equals("null", ignoreCase = true) &&
          !value.equals("undefined", ignoreCase = true) &&
          !value.equals("deleted", ignoreCase = true) &&
          !value.equals("expired", ignoreCase = true)
      }
  }

  fun hasSessionIdCookie(cookieHeader: String?): Boolean =
    extractCookieValue(cookieHeader, "session_id") != null

  fun normalizePhoneHintForLogin(rawPhone: String?): String {
    val trimmed = rawPhone?.trim().orEmpty()
    if (trimmed.isEmpty()) return ""
    val digits = trimmed.filter { it.isDigit() }
    return when {
      digits.length == 11 && digits.startsWith("1") -> digits.drop(1)
      digits.length == 10 -> digits
      else -> trimmed
    }
  }

  fun extractVerificationCode(smsMessage: String?): String? {
    val text = smsMessage?.trim().orEmpty()
    if (text.isEmpty()) return null
    OTP_CONTEXT_PATTERN.find(text)?.groupValues?.getOrNull(1)?.let { matched ->
      val digits = matched.filter { it.isDigit() }
      if (digits.length in 4..8) return digits
    }
    return SIX_DIGIT_PATTERN.find(text)?.groupValues?.getOrNull(1)
  }

  private val AUTH_URL_PATTERN =
    Regex("(?:^|[/=?&_\\-])(login|signin|sign-in|signon|auth|oauth|sso|idp|mfa|otp|2fa|verify|verification|confirm|confirmation|passkey|challenge|forgot|reset|register|enroll|logout|signout)(?:[/=?&_\\-]|$)")
  private val OTP_CONTEXT_PATTERN =
    Regex("(?i)(?:confirmation|confirm|security|verification|passcode|one[- ]time|otp|experian|code|pin)[^\\d]{0,40}(\\d{3}[\\s-]\\d{3}(?!\\s*-\\s*\\d)|\\d{4,8})\\b")
  private val SIX_DIGIT_PATTERN = Regex("(?<!-)\\b(\\d{6})\\b(?!-)")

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

    val occurrenceCounts = mutableMapOf<String, Int>()
    val accounts = buildList {
      for (index in 0 until rows.length()) {
        val row = rows.optJSONObject(index) ?: continue
        val cleanedRaw = cleanInstitutionName(row.optString("institution"))
        val rawBalance = row.optString("balanceText")
        val parsedBalance = CurrencyParser.parse(rawBalance) ?: continue
        if (cleanedRaw.isBlank() || parsedBalance.cents == Long.MIN_VALUE) continue

        val sectionKind = row.optString("sectionKind").trim().lowercase(Locale.ROOT)
        val category = inferCategory(sectionKind, cleanedRaw, row.optString("category"))
        val matchedBrand = InstitutionCatalog.matchByInstitutionName(cleanedRaw)
        val inferredInstitution = matchedBrand?.name ?: formatInstitutionDisplayName(cleanedRaw)
        val inferredLabel = inferAccountLabel(sectionKind, cleanedRaw, category)
        val sectionKey = sectionKeyFor(sectionKind, category)
        val baseExternalKey =
          "experian:$sectionKey:${compactKey(matchedBrand?.id ?: cleanedRaw)}"
        val seenCount = (occurrenceCounts[baseExternalKey] ?: 0) + 1
        occurrenceCounts[baseExternalKey] = seenCount
        val externalAccountId =
          if (seenCount == 1) baseExternalKey else "$baseExternalKey:$seenCount"

        add(
          ExperianAccountDraft(
            institutionName = inferredInstitution,
            category = category,
            balanceCents = abs(parsedBalance.cents),
            sourceReportedAtEpochMs = parseReportedDate(row.optString("reportedDateText")),
            accountLabel = inferredLabel,
            externalAccountId = externalAccountId,
            rawInstitutionName = cleanedRaw,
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

  fun buildExternalAccountId(
    category: AccountCategory,
    institutionName: String,
    occurrence: Int = 1,
  ): String {
    val sectionKey = sectionKeyFor("", category)
    val brandId = InstitutionCatalog.matchByInstitutionName(institutionName)?.id
    val base = "experian:$sectionKey:${compactKey(brandId ?: institutionName)}"
    return if (occurrence <= 1) base else "$base:$occurrence"
  }

  fun formatInstitutionDisplayName(raw: String): String {
    val cleaned = cleanInstitutionName(raw)
    if (cleaned.isEmpty()) return ""
    val letters = cleaned.filter { it.isLetter() }
    val allCaps = letters.isNotEmpty() && letters.all { it.isUpperCase() }
    if (!allCaps) return cleaned

    return cleaned
      .split(Regex("(?<=[/\\-])|(?=[/\\-])|\\s+"))
      .filter { it.isNotEmpty() }
      .joinToString(" ") { token ->
        if (token == "/" || token == "-") {
          token
        } else {
          val upper = token.uppercase(Locale.US)
          if (upper in preserveAcronyms) {
            upper
          } else {
            token.lowercase(Locale.US).replaceFirstChar { it.titlecase(Locale.US) }
          }
        }
      }
      .replace(" / ", "/")
      .replace(" - ", "-")
      .trim()
  }

  private fun inferAccountLabel(
    sectionKind: String,
    rawInstitution: String,
    category: AccountCategory,
  ): String {
    val lower = rawInstitution.lowercase(Locale.US)
    return when (sectionKind) {
      "auto_loan" -> if ("lease" in lower) "Auto Lease" else "Auto Loan"
      "real_estate" ->
        if ("heloc" in lower || "home equity" in lower || "equity" in lower) "Home Equity Loan"
        else "Mortgage"
      "student_loan" -> "Student Loan"
      "credit_card" ->
        when {
          "heloc" in lower || "line of credit" in lower || "credit line" in lower -> "Credit Line"
          else -> "Credit Card"
        }
      else ->
        when (category) {
          AccountCategory.CREDIT_CARDS ->
            if ("credit line" in lower || "line of credit" in lower) "Credit Line" else "Credit Card"
          AccountCategory.LOANS_MORTGAGE ->
            when {
              "auto" in lower -> "Auto Loan"
              "mortgage" in lower || "real estate" in lower -> "Mortgage"
              "student" in lower -> "Student Loan"
              else -> "Loan"
            }
          AccountCategory.CHECKING -> "Checking"
          AccountCategory.SAVINGS -> "Savings"
          AccountCategory.RETIREMENT -> "Retirement"
        }
    }
  }

  private fun inferCategory(
    sectionKind: String,
    rawInstitution: String,
    rawCategory: String,
  ): AccountCategory {
    val parsed = runCatching { AccountCategory.valueOf(rawCategory) }.getOrNull()
    val lower = rawInstitution.lowercase(Locale.US)
    return when {
      "checking" in lower && "credit" !in lower -> AccountCategory.CHECKING
      "saving" in lower && "credit" !in lower -> AccountCategory.SAVINGS
      "401k" in lower || "401(k)" in lower || "retirement" in lower -> AccountCategory.RETIREMENT
      sectionKind == "auto_loan" || sectionKind == "real_estate" || sectionKind == "student_loan" ->
        AccountCategory.LOANS_MORTGAGE
      sectionKind == "credit_card" -> AccountCategory.CREDIT_CARDS
      parsed != null -> parsed
      else -> AccountCategory.CREDIT_CARDS
    }
  }

  private fun sectionKeyFor(sectionKind: String, category: AccountCategory): String =
    when (sectionKind) {
      "credit_card" -> "cc"
      "auto_loan" -> "auto"
      "real_estate" -> "re"
      "student_loan" -> "student"
      else ->
        when (category) {
          AccountCategory.CREDIT_CARDS -> "cc"
          AccountCategory.LOANS_MORTGAGE -> "loan"
          AccountCategory.CHECKING -> "checking"
          AccountCategory.SAVINGS -> "savings"
          AccountCategory.RETIREMENT -> "retirement"
        }
    }

  private fun compactKey(raw: String): String =
    raw.lowercase(Locale.ROOT).filter { it.isLetterOrDigit() }.ifBlank { "account" }

  private fun cleanInstitutionName(raw: String): String =
    raw.replace(Regex("\\s+"), " ")
      .replace(Regex("(?i)\\b(?:account|acct)(?:\\s+number)?\\s*(?:ending\\s+in\\s*)?[*xX•-]*\\s*\\d{3,}\\b"), "")
      .replace(Regex("\\s+[*xX•-]*\\s*\\d{4,}$"), "")
      .trim()
      .take(100)

  private fun parseReportedDate(raw: String): Long? {
    val date = raw.trim().trimEnd('.', ',', ':')
    val parsed =
      dateFormatters.firstNotNullOfOrNull { formatter ->
        runCatching { LocalDate.parse(date, formatter) }.getOrNull()
      } ?: return null
    return parsed.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
  }
}