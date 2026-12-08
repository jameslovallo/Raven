package com.example.core

import com.example.data.manual.EXPERIAN_CONNECTION_ID
import com.example.data.manual.EXPERIAN_REPORT_URL
import com.example.data.manual.ExperianAccountDraft
import com.example.data.manual.ExperianImportParser
import com.example.data.model.AccountCategory
import com.example.data.model.AccountItem
import com.example.data.model.InstitutionCatalog
import com.example.data.model.SyncProvider
import com.example.data.model.customInstitutionId
import com.example.data.model.institutionIconUrl
import com.example.ui.browser.ManualCapture
import com.example.ui.browser.ManualCaptureTarget
import java.util.UUID
import kotlin.math.abs
import kotlin.math.roundToLong

object AccountEditLogic {

  fun parseDollarsToCents(input: String): Long? {
    val trimmed = input.trim()
    if (trimmed.isEmpty()) return null
    val parsed = trimmed.toDoubleOrNull() ?: return null
    if (parsed < 0.0) return null
    return (parsed * 100.0).roundToLong()
  }

  fun createManualAccount(
    title: String,
    category: AccountCategory,
    accountLabel: String = "",
    logoAssetName: String? = null,
    websiteUrl: String? = null,
    reminderDate: java.time.LocalDate? = null,
    reminderFrequency: com.example.data.model.ReminderFrequency? = null,
    nowEpochMs: Long = System.currentTimeMillis(),
    id: String = UUID.randomUUID().toString(),
  ): AccountItem {
    val cleanTitle = title.trim().ifBlank { "Manual account" }
    val brand = InstitutionCatalog.matchByInstitutionName(cleanTitle)
    val cleanUrl = websiteUrl?.trim()?.takeIf { it.isNotEmpty() }
    val fallbackIconUrl = if (logoAssetName.isNullOrBlank()) institutionIconUrl(cleanUrl) else null
    val effectiveFreq = if (reminderDate != null) reminderFrequency ?: com.example.data.model.ReminderFrequency.MONTHLY else null
    return AccountItem(
      id = id,
      institutionId = brand?.id ?: customInstitutionId(cleanTitle),
      institutionName = brand?.name ?: cleanTitle,
      accountLabel =
        accountLabel.trim().ifBlank {
          cleanTitle.takeIf { brand != null && !brand.name.equals(cleanTitle, true) }.orEmpty()
        },
      category = category,
      balanceCents = 0L,
      updatedAtEpochMs = nowEpochMs,
      provider = SyncProvider.MANUAL,
      logoUrl = fallbackIconUrl,
      logoAssetName = logoAssetName?.takeIf { it.isNotBlank() },
      manualSourceUrl = cleanUrl,
      paymentDayOfMonth = reminderDate?.dayOfMonth?.takeIf { effectiveFreq == com.example.data.model.ReminderFrequency.MONTHLY },
      reminderAnchorDate = reminderDate?.toString(),
      reminderFrequency = effectiveFreq,
    )
  }

  fun createExperianAccount(
    draft: ExperianAccountDraft,
    reminderDate: java.time.LocalDate? = null,
    reminderFrequency: com.example.data.model.ReminderFrequency? = null,
    nowEpochMs: Long = System.currentTimeMillis(),
    id: String = UUID.randomUUID().toString(),
  ): AccountItem {
    val resolvedReminderDate =
      reminderDate
        ?: draft.sourceReportedAtEpochMs?.let {
          java.time.Instant.ofEpochMilli(it).atZone(java.time.ZoneOffset.UTC).toLocalDate()
        }
        ?: java.time.Instant.ofEpochMilli(nowEpochMs).atZone(java.time.ZoneOffset.UTC).toLocalDate()
    val resolvedReminderFrequency =
      reminderFrequency ?: com.example.data.model.ReminderFrequency.MONTHLY
    val brand =
      InstitutionCatalog.matchByInstitutionName(draft.institutionName)
        ?: InstitutionCatalog.matchByInstitutionName(draft.rawInstitutionName)
    val base =
      createManualAccount(
        title = brand?.name ?: draft.institutionName,
        category = draft.category,
        accountLabel = draft.accountLabel,
        reminderDate = resolvedReminderDate,
        reminderFrequency = resolvedReminderFrequency,
        nowEpochMs = nowEpochMs,
        id = id,
      )
    val externalId =
      draft.externalAccountId?.takeIf { it.isNotBlank() }
        ?: ExperianImportParser.buildExternalAccountId(draft.category, draft.institutionName)
    return base.copy(
      balanceCents = if (draft.balanceCents == Long.MIN_VALUE) 0L else abs(draft.balanceCents),
      sourceReportedAtEpochMs = draft.sourceReportedAtEpochMs,
      connectionId = EXPERIAN_CONNECTION_ID,
      externalAccountId = externalId,
      logoUrl = institutionIconUrl(brand?.domain),
      manualSourceUrl = EXPERIAN_REPORT_URL,
    )
  }

  fun updateAccountDetails(
    accounts: List<AccountItem>,
    accountId: String,
    institutionName: String,
    accountLabel: String,
    category: AccountCategory,
    balanceCents: Long,
    nowEpochMs: Long = System.currentTimeMillis(),
  ): List<AccountItem> {
    return accounts.map { item ->
      if (item.id == accountId) {
        item.copy(
          institutionName = institutionName.trim().ifEmpty { item.institutionName },
          accountLabel = accountLabel.trim(),
          category = category,
          balanceCents =
            if (item.provider == SyncProvider.MANUAL) abs(balanceCents) else item.balanceCents,
          updatedAtEpochMs = nowEpochMs,
        )
      } else {
        item
      }
    }
  }

  fun applyManualCapture(
    accounts: List<AccountItem>,
    capture: ManualCapture,
    nowEpochMs: Long = System.currentTimeMillis(),
  ): List<AccountItem> {
    val locatorJson = capture.locator?.toJson()
    return when (val target = capture.target) {
      is ManualCaptureTarget.Existing ->
        accounts.map { item ->
          if (item.id == target.accountId) {
            item.copy(
              balanceCents = abs(capture.balanceCents),
              updatedAtEpochMs = nowEpochMs,
              manualSourceUrl = capture.pageUrl,
              balanceLocator = locatorJson ?: item.balanceLocator,
            )
          } else {
            item
          }
        }
      is ManualCaptureTarget.NewAccount -> {
        val brand = InstitutionCatalog.matchByInstitutionName(target.institutionName)
        accounts +
          AccountItem(
            id = UUID.randomUUID().toString(),
            institutionId = brand?.id ?: customInstitutionId(target.institutionName),
            institutionName = brand?.name ?: target.institutionName.ifBlank { "Institution" },
            accountLabel = target.accountLabel,
            category = target.category,
            balanceCents = abs(capture.balanceCents),
            updatedAtEpochMs = nowEpochMs,
            provider = SyncProvider.MANUAL,
            manualSourceUrl = capture.pageUrl,
            balanceLocator = locatorJson,
          )
      }
    }
  }
}
