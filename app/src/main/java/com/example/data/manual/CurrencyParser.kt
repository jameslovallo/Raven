package com.example.data.manual

import kotlin.math.roundToLong

/** Parses balances copied from bank websites, e.g. "$1,234.56", "-$12", "(45.00)", "1.234,56 €". */
object CurrencyParser {
  data class Amount(val cents: Long, val isNegative: Boolean)

  private val AMOUNT = Regex("""[-−(]?\s*[$€£¥]?\s*[-−]?\s*\d[\d,.\s']*""")

  fun parse(raw: String): Amount? {
    val text = raw.trim().replace('\u00A0', ' ')
    if (text.isEmpty() || text.length > 60) return null
    val matches = AMOUNT.findAll(text).toList()
    // Prefer the amount with a currency symbol ("As of 12/05: $50" -> $50), else the first one.
    val match = matches.firstOrNull { m -> m.value.any { it in "$€£¥" } } ?: matches.firstOrNull() ?: return null
    var token = match.value.trim()
    val negative =
      token.contains('-') || token.contains('−') ||
        (text.trimStart().startsWith("(") && text.contains(")"))
    token = token.replace(Regex("""[^\d,.]"""), "")
    if (token.isEmpty()) return null

    val lastDot = token.lastIndexOf('.')
    val lastComma = token.lastIndexOf(',')
    val decimalSep: Char? =
      when {
        lastDot >= 0 && lastComma >= 0 -> if (lastDot > lastComma) '.' else ','
        lastDot >= 0 -> if (token.length - lastDot - 1 in 1..2) '.' else null
        lastComma >= 0 -> if (token.length - lastComma - 1 in 1..2) ',' else null
        else -> null
      }
    val normalized =
      if (decimalSep == null) {
        token.replace(",", "").replace(".", "")
      } else {
        val thousands = if (decimalSep == '.') "," else "."
        token.replace(thousands, "").replace(decimalSep, '.')
      }
    val value = normalized.toDoubleOrNull() ?: return null
    return Amount(cents = (value * 100.0).roundToLong(), isNegative = negative)
  }

  fun parseCents(raw: String): Long? = parse(raw)?.cents
}
