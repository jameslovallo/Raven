package com.example.data.manual

import com.example.data.model.AccountCategory
import com.example.data.model.CustomScrapeMetadata
import com.example.data.model.InstitutionCatalog
import java.net.URI
import java.time.LocalDate
import java.time.MonthDay
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeFormatterBuilder
import java.time.temporal.ChronoField
import java.util.Locale
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

data class CustomAccountDraft(
  val institutionName: String,
  val websiteUrl: String,
  val accountLabel: String,
  val category: AccountCategory,
  val balanceCents: Long,
  val dueDate: LocalDate?,
  val customScrape: CustomScrapeMetadata,
  val existingAccountId: String? = null,
)

data class PickedPageElement(
  val pageUrl: String,
  val selector: String,
  val text: String,
)

data class CustomExtractResult(
  val url: String = "",
  val balanceText: String? = null,
  val dueDateText: String? = null,
)

object CustomScrapeParser {

  private val fullDateFormatters =
    listOf(
      DateTimeFormatter.ISO_LOCAL_DATE,
      DateTimeFormatter.ofPattern("M/d/uuuu", Locale.US),
      DateTimeFormatter.ofPattern("MM/dd/uuuu", Locale.US),
      DateTimeFormatter.ofPattern("M-d-uuuu", Locale.US),
      DateTimeFormatterBuilder()
        .appendPattern("M/d/")
        .appendValueReduced(ChronoField.YEAR, 2, 2, 2000)
        .toFormatter(Locale.US),
      DateTimeFormatterBuilder()
        .appendPattern("M-d-")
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
      DateTimeFormatterBuilder()
        .parseCaseInsensitive()
        .appendPattern("MMMM d uuuu")
        .toFormatter(Locale.US),
    )

  private val monthDayFormatters =
    listOf(
      DateTimeFormatterBuilder()
        .parseCaseInsensitive()
        .appendPattern("MMMM d")
        .toFormatter(Locale.US),
      DateTimeFormatterBuilder()
        .parseCaseInsensitive()
        .appendPattern("MMM d")
        .toFormatter(Locale.US),
      DateTimeFormatter.ofPattern("M/d", Locale.US),
      DateTimeFormatter.ofPattern("M-d", Locale.US),
    )

  private val fullDateRegex =
    Regex(
      """\b(\d{4}-\d{1,2}-\d{1,2}|\d{1,2}[/-]\d{1,2}[/-]\d{2,4}|(?:Jan(?:uary)?|Feb(?:ruary)?|Mar(?:ch)?|Apr(?:il)?|May|Jun(?:e)?|Jul(?:y)?|Aug(?:ust)?|Sep(?:tember)?|Oct(?:ober)?|Nov(?:ember)?|Dec(?:ember)?)\s+\d{1,2}(?:st|nd|rd|th)?(?:,\s*|\s+)\d{4})\b""",
      RegexOption.IGNORE_CASE,
    )

  private val monthDayRegex =
    Regex(
      """\b((?:Jan(?:uary)?|Feb(?:ruary)?|Mar(?:ch)?|Apr(?:il)?|May|Jun(?:e)?|Jul(?:y)?|Aug(?:ust)?|Sep(?:tember)?|Oct(?:ober)?|Nov(?:ember)?|Dec(?:ember)?)\s+\d{1,2}(?:st|nd|rd|th)?|\d{1,2}[/-]\d{1,2})\b""",
      RegexOption.IGNORE_CASE,
    )

  private val ordinalSuffixRegex = Regex("""(\d{1,2})(?:st|nd|rd|th)\b""", RegexOption.IGNORE_CASE)

  fun deriveInstitutionNameFromUrl(url: String): String {
    val host =
      runCatching { URI(url.trim()).host }
        .getOrNull()
        ?.lowercase(Locale.ROOT)
        ?.removePrefix("www.")
        ?.takeIf { it.isNotBlank() }
        ?: return "Custom Institution"
    InstitutionCatalog.matchByInstitutionName(host)?.let { return it.name }
    val labels = host.split('.').filter { it.isNotBlank() }
    val core =
      when {
        labels.size >= 3 && labels[0] in setOf("my", "myaccount", "login", "secure", "online", "portal", "app", "www") ->
          labels[1]
        labels.size >= 2 -> labels[labels.size - 2]
        else -> labels.firstOrNull() ?: "Institution"
      }
    InstitutionCatalog.matchByInstitutionName(core)?.let { return it.name }
    return core.split('-', '_').filter { it.isNotBlank() }.joinToString(" ") { part ->
      part.replaceFirstChar { it.titlecase(Locale.US) }
    }.ifBlank { "Custom Institution" }
  }

  fun parseDueDate(rawText: String?, today: LocalDate = LocalDate.now()): LocalDate? {
    val cleaned =
      rawText
        ?.replace('\u00A0', ' ')
        ?.replace(Regex("\\s+"), " ")
        ?.trim()
        ?.takeIf { it.isNotEmpty() }
        ?: return null

    val normalizedOrdinals = ordinalSuffixRegex.replace(cleaned, "$1")

    fullDateRegex.findAll(normalizedOrdinals).forEach { match ->
      val candidate = match.groupValues[1].replace(Regex("\\s+"), " ").trim()
      fullDateFormatters.firstNotNullOfOrNull { formatter ->
        runCatching { LocalDate.parse(candidate, formatter) }.getOrNull()
      }?.let { return it }
    }

    monthDayRegex.findAll(normalizedOrdinals).forEach { match ->
      val candidate = match.groupValues[1].replace(Regex("\\s+"), " ").trim()
      val monthDay =
        monthDayFormatters.firstNotNullOfOrNull { formatter ->
          runCatching { MonthDay.parse(candidate, formatter) }.getOrNull()
        }
      if (monthDay != null) {
        val thisYear =
          runCatching { monthDay.atYear(today.year) }.getOrElse {
            LocalDate.of(today.year, monthDay.month, monthDay.dayOfMonth.coerceAtMost(28))
          }
        return if (thisYear.isBefore(today.minusDays(30))) {
          runCatching { monthDay.atYear(today.year + 1) }.getOrElse {
            LocalDate.of(today.year + 1, monthDay.month, monthDay.dayOfMonth.coerceAtMost(28))
          }
        } else {
          thisYear
        }
      }
    }
    return null
  }

  fun isSameScrapePage(currentUrl: String?, targetUrl: String?): Boolean {
    if (currentUrl.isNullOrBlank() || targetUrl.isNullOrBlank()) return false
    val currentUri = runCatching { URI(currentUrl) }.getOrNull() ?: return false
    val targetUri = runCatching { URI(targetUrl) }.getOrNull() ?: return false
    val currentHost = currentUri.host?.lowercase(Locale.ROOT) ?: return false
    val targetHost = targetUri.host?.lowercase(Locale.ROOT) ?: return false
    if (currentHost != targetHost) return false
    val currentPath = (currentUri.path ?: "/").trimEnd('/').ifEmpty { "/" }
    val targetPath = (targetUri.path ?: "/").trimEnd('/').ifEmpty { "/" }
    if (!currentPath.equals(targetPath, ignoreCase = true)) return false
    val targetFragment = targetUri.fragment?.trim().orEmpty()
    if (targetFragment.isNotEmpty()) {
      val currentFragment = currentUri.fragment?.trim().orEmpty()
      return currentFragment.equals(targetFragment, ignoreCase = true)
    }
    return true
  }

  fun parsePickerPayload(rawJson: String?): PickedPageElement? {
    if (rawJson.isNullOrBlank()) return null
    val obj = runCatching { Json.parseToJsonElement(rawJson).jsonObject }.getOrNull() ?: return null
    val pageUrl = obj["pageUrl"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
    val selector = obj["selector"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
    val text =
      obj["text"]
        ?.jsonPrimitive
        ?.contentOrNull
        .orEmpty()
        .replace('\u00A0', ' ')
        .replace(Regex("\\s+"), " ")
        .trim()
    if (pageUrl.isEmpty() || selector.isEmpty() || text.isEmpty()) return null
    return PickedPageElement(pageUrl = pageUrl, selector = selector, text = text)
  }

  fun parseExtractResult(encodedResult: String?): CustomExtractResult? {
    if (encodedResult.isNullOrBlank() || encodedResult == "null") return null
    val first = runCatching { Json.parseToJsonElement(encodedResult) }.getOrNull() ?: return null
    val obj =
      runCatching {
        when (first) {
          is JsonPrimitive -> Json.parseToJsonElement(first.content).jsonObject
          else -> first.jsonObject
        }
      }.getOrNull() ?: return null
    val balanceFound = obj["balanceFound"]?.jsonPrimitive?.booleanOrNull == true
    val dueDateFound = obj["dueDateFound"]?.jsonPrimitive?.booleanOrNull == true
    val balanceText = obj["balanceText"]?.jsonPrimitive?.contentOrNull?.trim()
    val dueDateText = obj["dueDateText"]?.jsonPrimitive?.contentOrNull?.trim()
    return CustomExtractResult(
      url = obj["url"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty(),
      balanceText = balanceText?.takeIf { balanceFound && it.isNotEmpty() },
      dueDateText = dueDateText?.takeIf { dueDateFound && it.isNotEmpty() },
    )
  }
}
