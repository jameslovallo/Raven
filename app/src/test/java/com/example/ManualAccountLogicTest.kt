package com.example

import com.example.data.crypto.YamlCryptoEngine
import com.example.data.manual.BalanceLocator
import com.example.data.manual.BalanceLocatorBuilder
import com.example.data.manual.CapturedElement
import com.example.data.manual.CurrencyParser
import com.example.data.manual.PaymentReminderSchedule
import com.example.data.model.AccountCategory
import com.example.data.model.AccountItem
import com.example.data.model.SyncProvider
import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ManualAccountLogicTest {

  // --- Locator selection ---

  @Test
  fun `stable id is preferred, then stable attributes, then css path`() {
    val locator =
      BalanceLocatorBuilder.build(
        CapturedElement(
          tag = "span",
          id = "current-balance",
          attributes = mapOf("data-testid" to "balance-amount", "aria-label" to "Current balance"),
          cssPath = "#summary > div:nth-of-type(2) > span",
          labelText = "Current balance",
          copiedText = "$1,234.56",
        )
      )
    assertEquals(
      listOf(
        "#current-balance",
        "span[data-testid=\"balance-amount\"]",
        "span[aria-label=\"Current balance\"]",
        "#summary > div:nth-of-type(2) > span",
      ),
      locator.selectors,
    )
    assertEquals("Current balance", locator.labelText)
    assertEquals("$#,###.##", locator.valueShape)
  }

  @Test
  fun `generated ids and attributes containing the amount are skipped`() {
    val locator =
      BalanceLocatorBuilder.build(
        CapturedElement(
          tag = "div",
          id = ":r1a:",
          attributes = mapOf("aria-label" to "Balance $1,234.56", "data-testid" to "acct-88412093"),
          cssPath = "body > main > div:nth-of-type(3)",
          copiedText = "1,234.56",
        )
      )
    assertEquals(listOf("body > main > div:nth-of-type(3)"), locator.selectors)
  }

  @Test
  fun `stable token heuristics`() {
    assertTrue(BalanceLocatorBuilder.isStableToken("availableBalance"))
    assertTrue(BalanceLocatorBuilder.isStableToken("acct-balance-2"))
    assertFalse(BalanceLocatorBuilder.isStableToken("css-1q2w3e"))
    assertFalse(BalanceLocatorBuilder.isStableToken("3f2b8c1e-12ab-4cde-9f00-1234567890ab"))
    assertFalse(BalanceLocatorBuilder.isStableToken("ember1234"))
    assertFalse(BalanceLocatorBuilder.isStableToken(""))
  }

  @Test
  fun `locator survives json roundtrip and bad json is ignored`() {
    val locator = BalanceLocator(listOf("#a", "span[name=\"b\"]"), "Balance", "$#.##")
    assertEquals(locator, BalanceLocator.fromJson(locator.toJson()))
    assertNull(BalanceLocator.fromJson("not json"))
    assertNull(BalanceLocator.fromJson(null))
  }

  // --- Currency parsing ---

  @Test
  fun `parses common balance formats`() {
    assertEquals(123456L, CurrencyParser.parseCents("$1,234.56"))
    assertEquals(123456L, CurrencyParser.parseCents("  $ 1,234.56 "))
    assertEquals(1200L, CurrencyParser.parseCents("-$12"))
    assertEquals(4500L, CurrencyParser.parseCents("(45.00)"))
    assertEquals(123456L, CurrencyParser.parseCents("1.234,56 €"))
    assertEquals(100000000L, CurrencyParser.parseCents("$1,000,000"))
    assertEquals(5000L, CurrencyParser.parseCents("As of 12/05: $50.00"))
    assertEquals(99L, CurrencyParser.parseCents("$0.99"))
    assertEquals(123400L, CurrencyParser.parseCents("USD 1,234"))
  }

  @Test
  fun `detects negative amounts`() {
    assertTrue(CurrencyParser.parse("-$12.00")!!.isNegative)
    assertTrue(CurrencyParser.parse("$-12.00")!!.isNegative)
    assertTrue(CurrencyParser.parse("($12.00)")!!.isNegative)
    assertFalse(CurrencyParser.parse("$12.00")!!.isNegative)
  }

  @Test
  fun `rejects text without an amount`() {
    assertNull(CurrencyParser.parseCents("Current balance"))
    assertNull(CurrencyParser.parseCents(""))
    assertNull(CurrencyParser.parseCents("x".repeat(100)))
  }

  // --- Payment reminders ---

  private val zone = ZoneId.of("America/Chicago")

  private fun at(y: Int, m: Int, d: Int, h: Int = 12) = ZonedDateTime.of(y, m, d, h, 0, 0, 0, zone)

  @Test
  fun `reminder is later this month when the day is still ahead`() {
    assertEquals(at(2026, 12, 15, 9), PaymentReminderSchedule.nextReminder(15, at(2026, 12, 6)))
  }

  @Test
  fun `reminder moves to next month once the time has passed`() {
    assertEquals(at(2027, 1, 6, 9), PaymentReminderSchedule.nextReminder(6, at(2026, 12, 6, 12)))
    assertEquals(at(2026, 12, 6, 9), PaymentReminderSchedule.nextReminder(6, at(2026, 12, 6, 8)))
  }

  @Test
  fun `day past the end of a short month falls on its last day`() {
    assertEquals(at(2027, 2, 28, 9), PaymentReminderSchedule.nextReminder(31, at(2027, 2, 1)))
    assertEquals(at(2028, 2, 29, 9), PaymentReminderSchedule.nextReminder(30, at(2028, 2, 10)))
    assertEquals(at(2027, 3, 31, 9), PaymentReminderSchedule.nextReminder(31, at(2027, 2, 28, 10)))
  }

  @Test
  fun `delay is positive`() {
    assertTrue(PaymentReminderSchedule.delayMillis(1, at(2026, 12, 31, 23)) > 0)
  }

  // --- Storage ---

  @Test
  fun `manual account fields survive yaml roundtrip and old files load without them`() {
    val account =
      AccountItem(
        id = "m1",
        institutionId = "custom",
        institutionName = "Local CU",
        category = AccountCategory.LOANS_MORTGAGE,
        balanceCents = 1000,
        provider = SyncProvider.MANUAL,
        manualSourceUrl = "https://example.com/accounts",
        balanceLocator = BalanceLocator(listOf("#bal")).toJson(),
        paymentDayOfMonth = 15,
      )
    val decoded = YamlCryptoEngine.decodeConfigYaml(YamlCryptoEngine.encodeConfigYaml(listOf(account))).accounts.single()
    assertEquals(account.manualSourceUrl, decoded.manualSourceUrl)
    assertEquals(account.balanceLocator, decoded.balanceLocator)
    assertEquals(15, decoded.paymentDayOfMonth)

    val legacy = account.copy(manualSourceUrl = null, balanceLocator = null, paymentDayOfMonth = null)
    val legacyDecoded = YamlCryptoEngine.decodeConfigYaml(YamlCryptoEngine.encodeConfigYaml(listOf(legacy))).accounts.single()
    assertNull(legacyDecoded.manualSourceUrl)
    assertNull(legacyDecoded.balanceLocator)
    assertNull(legacyDecoded.paymentDayOfMonth)
  }
}
