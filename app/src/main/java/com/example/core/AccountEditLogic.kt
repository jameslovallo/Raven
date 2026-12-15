package com.example.core

import com.example.data.manual.CustomAccountDraft
import com.example.data.manual.EXPERIAN_CONNECTION_ID
import com.example.data.manual.ExperianAccountDraft
import com.example.data.manual.ExperianImportParser
import com.example.data.model.AccountCategory
import com.example.data.model.AccountItem
import com.example.data.model.InstitutionCatalog
import com.example.data.model.InstitutionDestination
import com.example.data.model.InstitutionItem
import com.example.data.model.ProviderAccountRecord
import com.example.data.model.ReminderFrequency
import com.example.data.model.SyncProvider
import com.example.data.model.canonicalInstitutionId
import com.example.data.model.customInstitutionId
import com.example.data.model.institutionIconUrl
import com.example.data.sync.AccountMergeResult
import java.time.ZoneOffset
import java.util.UUID
import kotlin.math.abs

object AccountEditLogic {


  fun createExperianAccount(
    draft: ExperianAccountDraft,
    reminderDate: java.time.LocalDate? = null,
    reminderFrequency: com.example.data.model.ReminderFrequency? = null,
    nowEpochMs: Long = System.currentTimeMillis(),
    id: String = UUID.randomUUID().toString(),
  ): ProviderAccountRecord {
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
    val institutionName = brand?.name ?: draft.institutionName
    val institutionId = brand?.id ?: customInstitutionId(institutionName)
    val externalId =
      draft.externalAccountId?.takeIf { it.isNotBlank() }
        ?: ExperianImportParser.buildExternalAccountId(draft.category, draft.institutionName)
    return ProviderAccountRecord(
      account =
        AccountItem(
          id = id,
          institutionId = institutionId,
          accountLabel = draft.accountLabel,
          category = draft.category,
          balanceCents = if (draft.balanceCents == Long.MIN_VALUE) 0L else abs(draft.balanceCents),
          updatedAtEpochMs = nowEpochMs,
          sourceReportedAtEpochMs = draft.sourceReportedAtEpochMs,
          provider = SyncProvider.EXPERIAN,
          connectionId = EXPERIAN_CONNECTION_ID,
          externalAccountId = externalId,
          paymentDayOfMonth =
            resolvedReminderDate.dayOfMonth.takeIf { resolvedReminderFrequency == com.example.data.model.ReminderFrequency.MONTHLY },
          reminderAnchorDate = resolvedReminderDate.toString(),
          reminderFrequency = resolvedReminderFrequency,
        ),
      institution =
        InstitutionItem(
          id = institutionId,
          name = institutionName,
          logoUrl = com.example.data.model.institutionIconUrl(brand?.domain),
        ),
    )
  }

  fun updateAccountDetails(
    accounts: List<AccountItem>,
    accountId: String,
    accountLabel: String,
    category: AccountCategory,
    nowEpochMs: Long = System.currentTimeMillis(),
  ): List<AccountItem> {
    return accounts.map { item ->
      if (item.id == accountId) {
        item.copy(
          accountLabel = accountLabel.trim(),
          category = category,
        )
      } else {
        item
      }
    }
  }

  fun applyCustomAccountDrafts(
    existingAccounts: List<AccountItem>,
    existingInstitutions: List<InstitutionItem>,
    institutionIdOverride: String? = null,
    institutionName: String,
    websiteUrl: String,
    logoAssetName: String? = null,
    drafts: List<CustomAccountDraft>,
    nowEpochMs: Long = System.currentTimeMillis(),
  ): AccountMergeResult {
    val trimmedName = institutionName.trim().ifBlank { "Custom Institution" }
    val resolvedInstitutionId =
      institutionIdOverride?.takeIf { it.isNotBlank() } ?: canonicalInstitutionId(trimmedName)
    val matchedBrand = InstitutionCatalog.findById(resolvedInstitutionId)
      ?: InstitutionCatalog.matchByInstitutionName(trimmedName)
    val existingInstitution = existingInstitutions.firstOrNull { it.id == resolvedInstitutionId }
    val nextInstitution =
      if (existingInstitution != null) {
        existingInstitution.copy(
          name = trimmedName,
          logoUrl = existingInstitution.logoUrl ?: institutionIconUrl(matchedBrand?.domain ?: websiteUrl),
          logoAssetName = logoAssetName ?: existingInstitution.logoAssetName,
          destination =
            if (existingInstitution.destination == InstitutionDestination.None) {
              InstitutionDestination.Website(websiteUrl)
            } else {
              existingInstitution.destination
            },
        )
      } else {
        InstitutionItem(
          id = resolvedInstitutionId,
          name = trimmedName,
          logoUrl = institutionIconUrl(matchedBrand?.domain ?: websiteUrl),
          logoAssetName = logoAssetName,
          destination = InstitutionDestination.Website(websiteUrl),
        )
      }

    val workingAccounts = existingAccounts.toMutableList()
    val addedAccounts = mutableListOf<AccountItem>()

    drafts.forEach { draft ->
      val balanceCents = if (draft.balanceCents == Long.MIN_VALUE) 0L else abs(draft.balanceCents)
      val dueEpochMs =
        draft.dueDate?.atStartOfDay(ZoneOffset.UTC)?.toInstant()?.toEpochMilli()
      val existingIndex =
        draft.existingAccountId?.let { targetId ->
          workingAccounts.indexOfFirst { it.id == targetId }
        } ?: -1
      if (existingIndex >= 0) {
        val prior = workingAccounts[existingIndex]
        val nextFrequency =
          if (draft.dueDate != null) {
            prior.reminderFrequency ?: ReminderFrequency.MONTHLY
          } else {
            prior.reminderFrequency
          }
        workingAccounts[existingIndex] =
          prior.copy(
            accountLabel = draft.accountLabel.trim().ifBlank { prior.accountLabel },
            category = draft.category,
            balanceCents = balanceCents,
            updatedAtEpochMs = nowEpochMs,
            sourceReportedAtEpochMs = dueEpochMs ?: prior.sourceReportedAtEpochMs,
            provider = SyncProvider.CUSTOM,
            paymentDayOfMonth =
              draft.dueDate?.dayOfMonth?.takeIf { nextFrequency == ReminderFrequency.MONTHLY }
                ?: prior.paymentDayOfMonth,
            reminderAnchorDate = draft.dueDate?.toString() ?: prior.reminderAnchorDate,
            reminderFrequency = nextFrequency,
            customScrape = draft.customScrape,
          )
      } else {
        val created =
          AccountItem(
            id = UUID.randomUUID().toString(),
            institutionId = resolvedInstitutionId,
            accountLabel = draft.accountLabel.trim(),
            category = draft.category,
            balanceCents = balanceCents,
            updatedAtEpochMs = nowEpochMs,
            sourceReportedAtEpochMs = dueEpochMs,
            provider = SyncProvider.CUSTOM,
            paymentDayOfMonth = draft.dueDate?.dayOfMonth,
            reminderAnchorDate = draft.dueDate?.toString(),
            reminderFrequency = if (draft.dueDate != null) ReminderFrequency.MONTHLY else null,
            customScrape = draft.customScrape,
          )
        workingAccounts += created
        addedAccounts += created
      }
    }

    val updatedInstitutions =
      if (existingInstitution != null) {
        existingInstitutions.map { if (it.id == resolvedInstitutionId) nextInstitution else it }
      } else {
        existingInstitutions + nextInstitution
      }

    return AccountMergeResult(
      accounts = workingAccounts,
      institutions = updatedInstitutions,
      addedAccounts = addedAccounts,
    )
  }

}
