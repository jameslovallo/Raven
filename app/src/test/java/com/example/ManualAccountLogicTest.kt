package com.example

import com.example.core.AccountEditLogic
import com.example.data.crypto.YamlCryptoEngine
import com.example.data.manual.BalanceLocator
import com.example.data.manual.BalanceLocatorBuilder
import com.example.data.manual.CapturedElement
import com.example.data.manual.CurrencyParser
import com.example.data.manual.EXPERIAN_REPORT_URL
import com.example.data.manual.ExperianAccountDraft
import com.example.data.manual.PaymentReminderSchedule
import com.example.data.model.AccountCategory
import com.example.data.model.AccountItem
import com.example.data.model.ReminderFrequency
import com.example.data.model.SyncProvider
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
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

  @Test
  fun `daily, weekly, and monthly schedules advance from anchor date`() {
    val anchor = LocalDate.of(2027, 1, 31)

    // Future anchor is always respected first
    assertEquals(
      at(2027, 1, 31, 9),
      PaymentReminderSchedule.nextReminder(anchor, ReminderFrequency.DAILY, at(2027, 1, 10, 12)),
    )

    // Daily repeats every day at 09:00 once anchor passes
    assertEquals(
      at(2027, 2, 1, 9),
      PaymentReminderSchedule.nextReminder(anchor, ReminderFrequency.DAILY, at(2027, 1, 31, 12)),
    )
    assertEquals(
      at(2027, 2, 1, 9),
      PaymentReminderSchedule.nextReminder(anchor, ReminderFrequency.DAILY, at(2027, 2, 1, 8)),
    )

    // Weekly steps in 7-day intervals from anchorDate
    assertEquals(
      at(2027, 2, 7, 9),
      PaymentReminderSchedule.nextReminder(anchor, ReminderFrequency.WEEKLY, at(2027, 1, 31, 10)),
    )
    assertEquals(
      at(2027, 2, 14, 9),
      PaymentReminderSchedule.nextReminder(anchor, ReminderFrequency.WEEKLY, at(2027, 2, 7, 10)),
    )

    // Monthly clamps Jan 31 -> Feb 28 (non-leap year), then returns to Mar 31
    assertEquals(
      at(2027, 2, 28, 9),
      PaymentReminderSchedule.nextReminder(anchor, ReminderFrequency.MONTHLY, at(2027, 1, 31, 10)),
    )
    assertEquals(
      at(2027, 3, 31, 9),
      PaymentReminderSchedule.nextReminder(anchor, ReminderFrequency.MONTHLY, at(2027, 2, 28, 10)),
    )
  }

  @Test
  fun `resolveSchedule handles anchor frequency and legacy paymentDayOfMonth`() {
    val today = LocalDate.of(2026, 12, 6)
    val modern =
      AccountItem(
        id = "m1",
        institutionId = "custom",
        institutionName = "Local CU",
        category = AccountCategory.CHECKING,
        balanceCents = 0L,
        provider = SyncProvider.MANUAL,
        reminderAnchorDate = "2026-12-20",
        reminderFrequency = ReminderFrequency.WEEKLY,
      )
    val resolvedModern = PaymentReminderSchedule.resolveSchedule(modern, today)!!
    assertEquals(LocalDate.of(2026, 12, 20), resolvedModern.anchorDate)
    assertEquals(ReminderFrequency.WEEKLY, resolvedModern.frequency)

    val legacy =
      AccountItem(
        id = "m2",
        institutionId = "custom",
        institutionName = "Card",
        category = AccountCategory.CREDIT_CARDS,
        balanceCents = 0L,
        provider = SyncProvider.MANUAL,
        paymentDayOfMonth = 15,
      )
    val resolvedLegacy = PaymentReminderSchedule.resolveSchedule(legacy, today)!!
    assertEquals(LocalDate.of(2026, 12, 15), resolvedLegacy.anchorDate)
    assertEquals(ReminderFrequency.MONTHLY, resolvedLegacy.frequency)

    val synced = modern.copy(provider = SyncProvider.PLAID)
    assertEquals(resolvedModern, PaymentReminderSchedule.resolveSchedule(synced, today))
  }

  // --- Storage ---

  @Test
  fun `manual account fields, asset name, and reminder schedule survive yaml roundtrip without image binary`() {
    val account =
      AccountItem(
        id = "m1",
        institutionId = "custom",
        institutionName = "Local CU",
        category = AccountCategory.LOANS_MORTGAGE,
        balanceCents = 1000,
        provider = SyncProvider.MANUAL,
        logoAssetName = "img_custom_bank.png",
        manualSourceUrl = "https://example.com/accounts",
        balanceLocator = BalanceLocator(listOf("#bal")).toJson(),
        paymentDayOfMonth = 15,
        reminderAnchorDate = "2026-12-15",
        reminderFrequency = ReminderFrequency.WEEKLY,
      )
    val yaml = YamlCryptoEngine.encodeConfigYaml(listOf(account))
    assertFalse(yaml.contains("iVBORw0KGgo"))
    val decoded = YamlCryptoEngine.decodeConfigYaml(yaml).accounts.single()
    assertEquals(account.manualSourceUrl, decoded.manualSourceUrl)
    assertEquals(account.balanceLocator, decoded.balanceLocator)
    assertEquals(15, decoded.paymentDayOfMonth)
    assertEquals("img_custom_bank.png", decoded.logoAssetName)
    assertEquals("2026-12-15", decoded.reminderAnchorDate)
    assertEquals(ReminderFrequency.WEEKLY, decoded.reminderFrequency)

    val legacy =
      account.copy(
        logoAssetName = null,
        manualSourceUrl = null,
        balanceLocator = null,
        paymentDayOfMonth = null,
        reminderAnchorDate = null,
        reminderFrequency = null,
      )
    val legacyDecoded = YamlCryptoEngine.decodeConfigYaml(YamlCryptoEngine.encodeConfigYaml(listOf(legacy))).accounts.single()
    assertNull(legacyDecoded.logoAssetName)
    assertNull(legacyDecoded.manualSourceUrl)
    assertNull(legacyDecoded.balanceLocator)
    assertNull(legacyDecoded.paymentDayOfMonth)
    assertNull(legacyDecoded.reminderAnchorDate)
    assertNull(legacyDecoded.reminderFrequency)
  }

  @Test
  fun `experian import account stores report date and reminder schedule independently`() {
    val reportedAt = LocalDate.of(2025, 1, 3).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
    val reminderDate = LocalDate.of(2026, 1, 10)
    val account =
      AccountEditLogic.createExperianAccount(
        draft =
          ExperianAccountDraft(
            institutionName = "Example Card",
            category = AccountCategory.CREDIT_CARDS,
            balanceCents = 123456L,
            sourceReportedAtEpochMs = reportedAt,
          ),
        reminderDate = reminderDate,
        reminderFrequency = ReminderFrequency.MONTHLY,
        nowEpochMs = 1_767_225_600_000L,
        id = "experian_1",
      )

    assertEquals(123456L, account.balanceCents)
    assertEquals(1_767_225_600_000L, account.updatedAtEpochMs)
    assertEquals(reportedAt, account.sourceReportedAtEpochMs)
    assertEquals("2026-01-10", account.reminderAnchorDate)
    assertEquals(ReminderFrequency.MONTHLY, account.reminderFrequency)
    assertEquals(EXPERIAN_REPORT_URL, account.manualSourceUrl)

    val restored =
      YamlCryptoEngine.decodeConfigYaml(YamlCryptoEngine.encodeConfigYaml(listOf(account)))
        .accounts
        .single()
    assertEquals(reportedAt, restored.sourceReportedAtEpochMs)
    assertEquals("2026-01-10", restored.reminderAnchorDate)

    val defaulted =
      AccountEditLogic.createExperianAccount(
        draft =
          ExperianAccountDraft(
            institutionName = "Independent Bank",
            category = AccountCategory.CREDIT_CARDS,
            balanceCents = 11400L,
            sourceReportedAtEpochMs = reportedAt,
          ),
        nowEpochMs = 1_767_225_600_000L,
        id = "experian_2",
      )
    assertEquals("2025-01-03", defaulted.reminderAnchorDate)
    assertEquals(ReminderFrequency.MONTHLY, defaulted.reminderFrequency)
    assertEquals(3, defaulted.paymentDayOfMonth)

    val fallbackDate =
      AccountEditLogic.createExperianAccount(
        draft =
          ExperianAccountDraft(
            institutionName = "Aidvantage",
            category = AccountCategory.LOANS_MORTGAGE,
            balanceCents = 5371700L,
            sourceReportedAtEpochMs = null,
          ),
        nowEpochMs = LocalDate.of(2026, 12, 8).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
        id = "experian_3",
      )
    assertEquals("2026-12-08", fallbackDate.reminderAnchorDate)
    assertEquals(ReminderFrequency.MONTHLY, fallbackDate.reminderFrequency)
    assertEquals(8, fallbackDate.paymentDayOfMonth)
  }

  @Test
  fun `createManualAccount prefers uploaded logoAssetName over favicon url and wires reminder fields`() {
    val createdWithAsset =
      AccountEditLogic.createManualAccount(
        title = "Neighborhood CU",
        category = AccountCategory.CHECKING,
        accountLabel = "Primary Checking",
        logoAssetName = "img_123.png",
        websiteUrl = "https://neighborhood.example.com",
        reminderDate = LocalDate.of(2026, 12, 10),
        reminderFrequency = ReminderFrequency.WEEKLY,
        id = "manual_1",
      )
    assertEquals("img_123.png", createdWithAsset.logoAssetName)
    assertEquals("Primary Checking", createdWithAsset.accountLabel)
    assertNull(createdWithAsset.logoUrl)
    assertEquals("2026-12-10", createdWithAsset.reminderAnchorDate)
    assertEquals(ReminderFrequency.WEEKLY, createdWithAsset.reminderFrequency)
    assertNull(createdWithAsset.paymentDayOfMonth)

    val createdMonthly =
      AccountEditLogic.createManualAccount(
        title = "Auto Loan",
        category = AccountCategory.LOANS_MORTGAGE,
        logoAssetName = null,
        websiteUrl = "https://loan.example.com",
        reminderDate = LocalDate.of(2026, 12, 22),
        reminderFrequency = ReminderFrequency.MONTHLY,
        id = "manual_2",
      )
    assertNull(createdMonthly.logoAssetName)
    assertTrue(createdMonthly.logoUrl?.contains("loan.example.com") == true)
    assertEquals("2026-12-22", createdMonthly.reminderAnchorDate)
    assertEquals(ReminderFrequency.MONTHLY, createdMonthly.reminderFrequency)
    assertEquals(22, createdMonthly.paymentDayOfMonth)
  }

  @Test
  fun `manual browser scripts include tap capture, disarm, and TreeWalker locator`() {
    val capture = com.example.ui.browser.ManualBrowserScripts.CAPTURE
    assertTrue(capture.contains("__rvPickBalanceTarget"))
    assertTrue(capture.contains("__ravenPickActive = true"))
    assertTrue(com.example.ui.browser.ManualBrowserScripts.DISARM_CAPTURE.contains("false"))

    val locate = com.example.ui.browser.ManualBrowserScripts.locate(BalanceLocator(listOf("#bal"), "Current balance", "$#,###.##").toJson())
    assertTrue(locate.contains("createTreeWalker"))
    assertTrue(locate.contains("onBalanceText"))
  }

  @Test
  fun `last sync timestamp formats never, just now, and older dates`() {
    val now = 1_700_000_000_000L
    assertEquals("Never", com.example.core.OrganizationLogic.formatLastSyncTimestamp(null, nowMs = now))
    assertEquals("Never", com.example.core.OrganizationLogic.formatLastSyncTimestamp(0L, nowMs = now))
    assertEquals("Just now", com.example.core.OrganizationLogic.formatLastSyncTimestamp(now - 20_000L, nowMs = now))
    val older = com.example.core.OrganizationLogic.formatLastSyncTimestamp(now - 3_600_000L, nowMs = now)
    assertTrue(older.isNotBlank() && older != "Never" && older != "Just now")
  }
}
