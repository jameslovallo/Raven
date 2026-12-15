package com.example

import com.example.core.AccountEditLogic
import com.example.data.crypto.YamlCryptoEngine
import com.example.data.manual.CustomAccountDraft
import com.example.data.manual.CustomScrapeParser
import com.example.data.model.AccountCategory
import com.example.data.model.CustomScrapeMetadata
import com.example.data.model.InstitutionDestination
import com.example.data.model.ReminderFrequency
import com.example.data.model.ScrapedFieldSpec
import com.example.data.model.SyncProvider
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CustomScrapeParserTest {

  @Test
  fun `derives readable institution names from bank and portal urls`() {
    assertEquals(
      "Aidvantage",
      CustomScrapeParser.deriveInstitutionNameFromUrl("https://myaccount.aidvantage.studentaid.gov/AccountSummary"),
    )
    assertEquals(
      "Chase",
      CustomScrapeParser.deriveInstitutionNameFromUrl("https://secure.chase.com/dashboard"),
    )
    assertEquals(
      "North Credit",
      CustomScrapeParser.deriveInstitutionNameFromUrl("https://online.north-credit.org/login"),
    )
  }

  @Test
  fun `parses full and yearless due dates inside surrounding text`() {
    val today = LocalDate.of(2026, 11, 15)
    assertEquals(
      LocalDate.of(2026, 12, 1),
      CustomScrapeParser.parseDueDate("Next Payment Due Date: Dec 1, 2026", today),
    )
    assertEquals(
      LocalDate.of(2026, 11, 30),
      CustomScrapeParser.parseDueDate("Due on 11/30/26", today),
    )
    assertEquals(
      LocalDate.of(2026, 12, 5),
      CustomScrapeParser.parseDueDate("Due December 5th", today),
    )
    assertEquals(
      LocalDate.of(2027, 1, 10),
      CustomScrapeParser.parseDueDate("Next due 01/10", today),
    )
    assertNull(CustomScrapeParser.parseDueDate("No due date scheduled", today))
  }

  @Test
  fun `compares scrape page urls ignoring trailing slash and query noise`() {
    assertTrue(
      CustomScrapeParser.isSameScrapePage(
        "https://bank.example.com/accounts/summary/?tab=1",
        "https://bank.example.com/accounts/summary",
      )
    )
    assertFalse(
      CustomScrapeParser.isSameScrapePage(
        "https://bank.example.com/accounts/summary",
        "https://bank.example.com/accounts/payments",
      )
    )
  }

  @Test
  fun `parses picker json and extract json cleanly`() {
    val picked =
      CustomScrapeParser.parsePickerPayload(
        """{"pageUrl":"https://bank.example.com/home","selector":"#acct-bal >>> .amount","text":"  $1,420.50\u00a0 "}"""
      )!!
    assertEquals("https://bank.example.com/home", picked.pageUrl)
    assertEquals("#acct-bal >>> .amount", picked.selector)
    assertEquals("$1,420.50", picked.text)

    val extracted =
      CustomScrapeParser.parseExtractResult(
        """"{\"url\":\"https://bank.example.com/home\",\"balanceFound\":true,\"balanceText\":\"$1,400.00\",\"dueDateFound\":true,\"dueDateText\":\"Dec 15, 2026\"}""""
      )!!
    assertEquals("https://bank.example.com/home", extracted.url)
    assertEquals("$1,400.00", extracted.balanceText)
    assertEquals("Dec 15, 2026", extracted.dueDateText)
  }

  @Test
  fun `custom drafts create update and persist custom scrape metadata in yaml`() {
    val metadata =
      CustomScrapeMetadata(
        label = ScrapedFieldSpec("https://bank.example.com/summary", ".title", "Emerald Card"),
        balance = ScrapedFieldSpec("https://bank.example.com/summary", ".balance", "$842.19"),
        dueDate = ScrapedFieldSpec("https://bank.example.com/pay", "#due-date", "Jan 18, 2027"),
      )

    val created =
      AccountEditLogic.applyCustomAccountDrafts(
        existingAccounts = emptyList(),
        existingInstitutions = emptyList(),
        institutionName = "Example Bank",
        websiteUrl = "https://bank.example.com/login",
        drafts =
          listOf(
            CustomAccountDraft(
              institutionName = "Example Bank",
              websiteUrl = "https://bank.example.com/login",
              accountLabel = "Emerald Card",
              category = AccountCategory.CREDIT_CARDS,
              balanceCents = 84219L,
              dueDate = LocalDate.of(2027, 1, 18),
              customScrape = metadata,
            )
          ),
        nowEpochMs = 1_767_225_600_000L,
      )

    val createdAccount = created.accounts.single()
    val createdInst = created.institutions.single()
    assertEquals(SyncProvider.CUSTOM, createdAccount.provider)
    assertEquals(84219L, createdAccount.balanceCents)
    assertEquals("2027-01-18", createdAccount.reminderAnchorDate)
    assertEquals(ReminderFrequency.MONTHLY, createdAccount.reminderFrequency)
    assertEquals(metadata, createdAccount.customScrape)
    assertEquals(InstitutionDestination.Website("https://bank.example.com/login"), createdInst.destination)

    val yaml = YamlCryptoEngine.encodeConfigYaml(created.accounts, institutions = created.institutions)
    val decoded = YamlCryptoEngine.decodeConfigYaml(yaml)
    assertEquals(createdAccount, decoded.accounts.single())
    assertEquals(createdInst, decoded.institutions.single())

    val updatedMetadata =
      metadata.copy(
        balance = metadata.balance?.copy(lastValueText = "$510.00"),
        dueDate = metadata.dueDate?.copy(lastValueText = "Feb 18, 2027"),
      )
    val resynced =
      AccountEditLogic.applyCustomAccountDrafts(
        existingAccounts = created.accounts,
        existingInstitutions = created.institutions,
        institutionIdOverride = createdInst.id,
        institutionName = createdInst.name,
        websiteUrl = "https://bank.example.com/login",
        drafts =
          listOf(
            CustomAccountDraft(
              institutionName = createdInst.name,
              websiteUrl = "https://bank.example.com/login",
              accountLabel = "Emerald Card",
              category = AccountCategory.CREDIT_CARDS,
              balanceCents = 51000L,
              dueDate = LocalDate.of(2027, 2, 18),
              customScrape = updatedMetadata,
              existingAccountId = createdAccount.id,
            )
          ),
        nowEpochMs = 1_767_312_000_000L,
      )

    assertEquals(1, resynced.accounts.size)
    val updated = resynced.accounts.single()
    assertEquals(createdAccount.id, updated.id)
    assertEquals(51000L, updated.balanceCents)
    assertEquals("2027-02-18", updated.reminderAnchorDate)
    assertEquals(updatedMetadata, updated.customScrape)
  }
}
