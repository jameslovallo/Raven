package com.example

import com.example.core.AccountEditLogic
import com.example.data.crypto.YamlCryptoEngine
import com.example.data.manual.CurrencyParser
import com.example.data.manual.ExperianAccountDraft
import com.example.data.manual.PaymentReminderSchedule
import com.example.data.model.AccountCategory
import com.example.data.model.AccountItem
import com.example.data.model.InstitutionDestination
import com.example.data.model.InstitutionItem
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

  @Test
  fun `isAccountStale flags accounts last updated before their due reminder`() {
    val today = LocalDate.of(2026, 12, 14)
    val dec9Ms = at(2026, 12, 9, 12).toInstant().toEpochMilli()
    val nov29Ms = at(2026, 11, 29, 12).toInstant().toEpochMilli()
    val nov30Ms = at(2026, 11, 30, 8).toInstant().toEpochMilli()

    val base =
      AccountItem(
        id = "a1",
        institutionId = "aidvantage",
        category = AccountCategory.LOANS_MORTGAGE,
        balanceCents = 50_000L,
        updatedAtEpochMs = dec9Ms,
        provider = SyncProvider.EXPERIAN,
      )

    // No reminder -> never stale
    assertFalse(PaymentReminderSchedule.isAccountStale(base, today = today, zoneId = zone))

    // Future anchor -> not yet due -> fresh
    val futureAnchor =
      base.copy(
        reminderAnchorDate = "2026-12-20",
        reminderFrequency = ReminderFrequency.MONTHLY,
      )
    assertFalse(PaymentReminderSchedule.isAccountStale(futureAnchor, today = today, zoneId = zone))

    // Monthly Nov 30 anchor on Dec 14 -> due date is Nov 30; updated Dec 9 is fresh, Nov 29 is stale, Nov 30 is fresh
    val monthlyNov30 =
      base.copy(
        reminderAnchorDate = "2026-11-30",
        reminderFrequency = ReminderFrequency.MONTHLY,
      )
    assertFalse(PaymentReminderSchedule.isAccountStale(monthlyNov30, today = today, zoneId = zone))
    assertTrue(
      PaymentReminderSchedule.isAccountStale(
        monthlyNov30.copy(updatedAtEpochMs = nov29Ms),
        today = today,
        zoneId = zone,
      )
    )
    assertFalse(
      PaymentReminderSchedule.isAccountStale(
        monthlyNov30.copy(updatedAtEpochMs = nov30Ms),
        today = today,
        zoneId = zone,
      )
    )

    // Once Dec 30 arrives, updated Dec 9 becomes stale against the Dec 30 occurrence
    assertTrue(
      PaymentReminderSchedule.isAccountStale(
        monthlyNov30,
        today = LocalDate.of(2026, 12, 30),
        zoneId = zone,
      )
    )

    // Weekly and daily schedules resolve the most recent due date on or before today
    val weeklyDec1 =
      base.copy(
        reminderAnchorDate = "2026-12-01",
        reminderFrequency = ReminderFrequency.WEEKLY,
        updatedAtEpochMs = at(2026, 12, 7, 15).toInstant().toEpochMilli(),
      )
    assertEquals(
      LocalDate.of(2026, 12, 8),
      PaymentReminderSchedule.latestDueReminderDate(
        LocalDate.of(2026, 12, 1),
        ReminderFrequency.WEEKLY,
        today,
      ),
    )
    assertTrue(PaymentReminderSchedule.isAccountStale(weeklyDec1, today = today, zoneId = zone))

    val dailyDec10 =
      base.copy(
        reminderAnchorDate = "2026-12-10",
        reminderFrequency = ReminderFrequency.DAILY,
        updatedAtEpochMs = dec9Ms,
      )
    assertTrue(PaymentReminderSchedule.isAccountStale(dailyDec10, today = today, zoneId = zone))

    // Month-end clamping: Jan 31 -> Feb 28 in non-leap year 2027
    assertEquals(
      LocalDate.of(2027, 2, 28),
      PaymentReminderSchedule.latestDueReminderDate(
        LocalDate.of(2027, 1, 31),
        ReminderFrequency.MONTHLY,
        LocalDate.of(2027, 3, 15),
      ),
    )

    // Renaming/recategorizing preserves updatedAtEpochMs so stale status is not cleared
    val edited =
      AccountEditLogic.updateAccountDetails(
        accounts = listOf(monthlyNov30.copy(updatedAtEpochMs = nov29Ms)),
        accountId = "a1",
        accountLabel = "Student Loan",
        category = AccountCategory.LOANS_MORTGAGE,
        nowEpochMs = dec9Ms,
      ).single()
    assertEquals(nov29Ms, edited.updatedAtEpochMs)
    assertTrue(PaymentReminderSchedule.isAccountStale(edited, today = today, zoneId = zone))
  }

  // --- Storage ---

  @Test
  fun `institution website and account reminder schedule survive yaml roundtrip`() {
    val account =
      AccountItem(
        id = "m1",
        institutionId = "custom",
        category = AccountCategory.LOANS_MORTGAGE,
        balanceCents = 1000,
        provider = SyncProvider.MANUAL,
        paymentDayOfMonth = 15,
        reminderAnchorDate = "2026-12-15",
        reminderFrequency = ReminderFrequency.WEEKLY,
      )
    val institution =
      InstitutionItem(
        id = "custom",
        name = "Local CU",
        logoAssetName = "img_custom_bank.png",
        destination = InstitutionDestination.Website("https://example.com/accounts"),
      )
    val yaml = YamlCryptoEngine.encodeConfigYaml(listOf(account), institutions = listOf(institution))
    assertFalse(yaml.contains("iVBORw0KGgo"))
    val payload = YamlCryptoEngine.decodeConfigYaml(yaml)
    val decoded = payload.accounts.single()
    assertEquals(institution, payload.institutions.single())
    assertEquals(15, decoded.paymentDayOfMonth)
    assertEquals("2026-12-15", decoded.reminderAnchorDate)
    assertEquals(ReminderFrequency.WEEKLY, decoded.reminderFrequency)

    val noReminder = account.copy(paymentDayOfMonth = null, reminderAnchorDate = null, reminderFrequency = null)
    val noReminderDecoded = YamlCryptoEngine.decodeConfigYaml(YamlCryptoEngine.encodeConfigYaml(listOf(noReminder))).accounts.single()
    assertNull(noReminderDecoded.paymentDayOfMonth)
    assertNull(noReminderDecoded.reminderAnchorDate)
    assertNull(noReminderDecoded.reminderFrequency)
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

    assertEquals(123456L, account.account.balanceCents)
    assertEquals(1_767_225_600_000L, account.account.updatedAtEpochMs)
    assertEquals(reportedAt, account.account.sourceReportedAtEpochMs)
    assertEquals("2026-01-10", account.account.reminderAnchorDate)
    assertEquals(ReminderFrequency.MONTHLY, account.account.reminderFrequency)
    assertEquals(SyncProvider.EXPERIAN, account.account.provider)

    val restored =
      YamlCryptoEngine.decodeConfigYaml(YamlCryptoEngine.encodeConfigYaml(listOf(account.account)))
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
    assertEquals("2025-01-03", defaulted.account.reminderAnchorDate)
    assertEquals(ReminderFrequency.MONTHLY, defaulted.account.reminderFrequency)
    assertEquals(3, defaulted.account.paymentDayOfMonth)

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
    assertEquals("2026-12-08", fallbackDate.account.reminderAnchorDate)
    assertEquals(ReminderFrequency.MONTHLY, fallbackDate.account.reminderFrequency)
    assertEquals(8, fallbackDate.account.paymentDayOfMonth)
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
