package com.example.data.sync

import com.example.data.model.AccountItem
import com.example.data.model.InstitutionCatalog
import com.example.data.model.InstitutionItem
import com.example.data.model.ProviderAccountRecord
import com.example.data.model.SyncProvider

/** Result of folding a fresh provider account list into the locally stored accounts. */
data class AccountMergeResult(
  val accounts: List<AccountItem>,
  val institutions: List<InstitutionItem>,
  /** Accounts that were not known locally before this merge. */
  val addedAccounts: List<AccountItem>,
)

private fun canonicalizeLegacyInstitutionId(institutionId: String): String {
  if (!institutionId.startsWith("custom-")) return institutionId
  val legacyName = institutionId.removePrefix("custom-").replace('-', ' ')
  return InstitutionCatalog.matchByInstitutionName(legacyName)?.id ?: institutionId
}

/**
 * Merges the accounts a provider (SimpleFIN, Plaid, or Experian report batch) just returned for
 * [connectionId] into [existingAccounts].
 *
 * - Accounts are matched by provider account id (`externalAccountId`), or for legacy Experian
 *   imports without one by a unique institution/category match. A match keeps the local id, category,
 *   custom label, and reminder settings while taking the fresh balance.
 * - An account previously stored under a different connection is adopted rather than duplicated.
 * - Accounts the provider returns that are not known yet are added. Those listed in
 *   [excludedExternalAccountIds] (legacy "removed" accounts) are added as *hidden* so they stay out
 *   of the overview. Hidden accounts are never skipped: they keep syncing and keep their hidden flag.
 * - Accounts of this connection that the provider did not return are left untouched.
 */
fun mergeProviderAccounts(
  existingAccounts: List<AccountItem>,
  existingInstitutions: List<InstitutionItem>,
  connectionId: String,
  fetchedRecords: List<ProviderAccountRecord>,
  excludedExternalAccountIds: Set<String> = emptySet(),
  permanentlyRemovedExternalAccountIds: Set<String> = emptySet(),
): AccountMergeResult {
  val fetchedByExtId = LinkedHashMap<String, ProviderAccountRecord>()
  val fetchedWithoutExtId = mutableListOf<ProviderAccountRecord>()
  for (record in fetchedRecords) {
    val fresh = record.account
    val extId = fresh.externalAccountId
    if (extId != null && extId in permanentlyRemovedExternalAccountIds) continue
    if (extId == null) {
      fetchedWithoutExtId += record
    } else {
      fetchedByExtId[extId] = record
    }
  }

  val usedExtIds = mutableSetOf<String>()
  val institutionIdRemaps = mutableMapOf<String, String>()
  val merged =
    existingAccounts.map { prior ->
      val extId = prior.externalAccountId
      val freshRecord =
        extId?.let(fetchedByExtId::get)?.takeIf { it.account.provider == prior.provider }
          ?: if (prior.provider == SyncProvider.EXPERIAN && extId == null) {
            val candidates = (fetchedByExtId.values + fetchedWithoutExtId).filter { record ->
              val fresh = record.account
              fresh.externalAccountId !in usedExtIds &&
                fresh.category == prior.category &&
              canonicalizeLegacyInstitutionId(fresh.institutionId) ==
                canonicalizeLegacyInstitutionId(prior.institutionId)
            }
            candidates.firstOrNull { it.account.accountLabel == prior.accountLabel } ?: candidates.singleOrNull()
          } else {
            null
          }
      val fresh = freshRecord?.account
      val matchedExtId = fresh?.externalAccountId
      if (fresh != null && matchedExtId != null && usedExtIds.add(matchedExtId)) {
        institutionIdRemaps[fresh.institutionId] = prior.institutionId
        fresh.copy(
          id = prior.id,
          institutionId = prior.institutionId,
          category = prior.category,
          isHidden = prior.isHidden,
          accountLabel = prior.accountLabel.ifBlank { fresh.accountLabel },
          paymentDayOfMonth =
            if (prior.reminderAnchorDate != null || prior.paymentDayOfMonth != null) {
              prior.paymentDayOfMonth
            } else {
              fresh.paymentDayOfMonth
            },
          reminderAnchorDate = prior.reminderAnchorDate ?: fresh.reminderAnchorDate,
          reminderFrequency = prior.reminderFrequency ?: fresh.reminderFrequency,
        )
      } else {
        if (freshRecord != null && prior.provider == SyncProvider.EXPERIAN) {
          freshRecord.account.externalAccountId?.let(usedExtIds::add)
          institutionIdRemaps[freshRecord.account.institutionId] = prior.institutionId
        }
        prior
      }
    }

  val knownIds = merged.mapTo(mutableSetOf()) { it.id }
  val addedRecords =
    (fetchedByExtId.values.filter { it.account.externalAccountId !in usedExtIds } + fetchedWithoutExtId)
      .filter { record -> knownIds.add(record.account.id) }
  val added = addedRecords.map { record ->
    record.account.copy(
      institutionId = institutionIdRemaps[record.account.institutionId] ?: record.account.institutionId,
      isHidden = record.account.isHidden || record.account.externalAccountId in excludedExternalAccountIds,
    )
  }
  val institutionMap = existingInstitutions.associateBy { it.id }.toMutableMap()
  fetchedRecords.forEach { record ->
    val source = record.institution
    val institutionId = institutionIdRemaps[source.id] ?: source.id
    val prior = institutionMap[institutionId]
    institutionMap[institutionId] =
      if (prior == null) source.copy(id = institutionId)
      else prior.copy(
        logoBase64 = prior.logoBase64 ?: source.logoBase64,
        logoUrl = prior.logoUrl ?: source.logoUrl,
        logoAssetName = prior.logoAssetName ?: source.logoAssetName,
      )
  }

  return AccountMergeResult(
    accounts = merged + added,
    institutions = institutionMap.values.toList(),
    addedAccounts = added,
  )
}

