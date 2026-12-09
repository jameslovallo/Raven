package com.example.core

import com.example.data.manual.EXPERIAN_CONNECTION_ID
import com.example.data.manual.ExperianAccountDraft
import com.example.data.manual.ExperianImportParser
import com.example.data.model.AccountCategory
import com.example.data.model.AccountItem
import com.example.data.model.InstitutionCatalog
import com.example.data.model.InstitutionItem
import com.example.data.model.ProviderAccountRecord
import com.example.data.model.SyncProvider
import com.example.data.model.customInstitutionId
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
          updatedAtEpochMs = nowEpochMs,
        )
      } else {
        item
      }
    }
  }

}
