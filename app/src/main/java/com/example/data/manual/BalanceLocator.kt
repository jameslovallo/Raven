package com.example.data.manual

import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory

/**
 * What the in-page script reports about the element whose text the user copied. Collected by
 * [ManualBrowserScripts.CAPTURE] and passed to [BalanceLocatorBuilder] to choose how to find the
 * element again later.
 */
data class CapturedElement(
  val tag: String = "",
  val id: String? = null,
  /** Selected attributes of the element (data-*, aria-label, name, itemprop, role, ...). */
  val attributes: Map<String, String> = emptyMap(),
  /** Short nth-of-type CSS path, anchored at the nearest ancestor with a stable id when possible. */
  val cssPath: String? = null,
  /** Nearby label text (e.g. "Current balance"), used as a fallback when selectors break. */
  val labelText: String? = null,
  /** The text that was copied. Used only to derive [BalanceLocator.valueShape], never stored. */
  val copiedText: String = "",
  val pageUrl: String = "",
)

/**
 * How to find a manual account's balance on its website again. [selectors] are tried in order; if
 * none matches, the page is searched for [labelText] and the nearest amount next to it.
 * Nothing here contains page contents beyond a short label, and never credentials or cookies.
 */
data class BalanceLocator(
  val selectors: List<String> = emptyList(),
  val labelText: String? = null,
  /** Shape of the copied value with digits masked, e.g. "$#,###.##", to sanity-check matches. */
  val valueShape: String? = null,
) {
  fun toJson(): String = adapter.toJson(this)

  companion object {
    private val adapter by lazy {
      Moshi.Builder().add(KotlinJsonAdapterFactory()).build().adapter(BalanceLocator::class.java)
    }

    fun fromJson(json: String?): BalanceLocator? =
      json?.takeIf { it.isNotBlank() }?.let { runCatching { adapter.fromJson(it) }.getOrNull() }
  }
}

object BalanceLocatorBuilder {
  /** Attributes that are usually stable across visits, best first. */
  private val STABLE_ATTRIBUTES =
    listOf(
      "data-testid",
      "data-test-id",
      "data-test",
      "data-qa",
      "data-automation-id",
      "data-cy",
      "itemprop",
      "name",
      "aria-label",
      "aria-labelledby",
    )

  private const val MAX_SELECTORS = 4

  fun build(element: CapturedElement): BalanceLocator {
    val selectors = mutableListOf<String>()
    val tag = element.tag.lowercase().ifBlank { "*" }

    element.id?.takeIf { isStableToken(it) }?.let { selectors += "#${cssEscape(it)}" }

    for (attr in STABLE_ATTRIBUTES) {
      val value = element.attributes[attr]?.trim()?.takeIf { it.isNotEmpty() } ?: continue
      // aria-label containing the amount itself changes every time, so skip values with digits.
      if (attr.startsWith("aria") && value.any { it.isDigit() }) continue
      if (!attr.startsWith("aria") && !isStableToken(value)) continue
      selectors += "$tag[$attr=\"${value.replace("\"", "\\\"")}\"]"
    }

    element.cssPath?.takeIf { it.isNotBlank() }?.let { selectors += it }

    return BalanceLocator(
      selectors = selectors.distinct().take(MAX_SELECTORS),
      labelText = element.labelText?.trim()?.take(80)?.takeIf { it.isNotEmpty() },
      valueShape = valueShapeOf(element.copiedText),
    )
  }

  /**
   * True if an id/attribute value looks hand-written rather than generated per page load (React
   * `:r1:` ids, hashes, UUIDs, long numbers).
   */
  fun isStableToken(value: String): Boolean {
    val v = value.trim()
    if (v.isEmpty() || v.length > 64) return false
    if (v.contains(':')) return false
    if (Regex("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-").containsMatchIn(v)) return false
    if (Regex("\\d{4,}").containsMatchIn(v)) return false
    val digits = v.count { it.isDigit() }
    if (digits * 3 > v.length) return false
    // Hash-like tokens such as "css-1q2w3e4" or "sc-a8f7b2".
    if (Regex("^(css|sc|jsx|emotion)-[a-z0-9]+$", RegexOption.IGNORE_CASE).matches(v)) return false
    return true
  }

  fun valueShapeOf(text: String): String? =
    text.trim().take(40).takeIf { it.any(Char::isDigit) }?.replace(Regex("\\d"), "#")

  private fun cssEscape(id: String): String =
    id.replace(Regex("([^a-zA-Z0-9_-])")) { "\\" + it.value }.let {
      if (it.firstOrNull()?.isDigit() == true) "\\3${it.first()} ${it.drop(1)}" else it
    }
}
