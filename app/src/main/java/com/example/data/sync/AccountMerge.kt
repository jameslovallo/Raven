package com.example.data.sync

import com.example.data.manual.EXPERIAN_CONNECTION_ID
import com.example.data.manual.ExperianImportParser
import com.example.data.model.AccountItem
import com.example.data.model.SyncProvider
import java.util.Locale

/** Result of folding a fresh provider account list into the locally stored accounts. */
data class AccountMergeResult(
  val accounts: List<AccountItem>,
  /** Accounts that were not known locally before this merge. */
  val addedAccounts: List<AccountItem>,
)

/**
 * Merges the accounts a provider (SimpleFIN, Plaid, or Experian report batch) just returned for
 * [connectionId] into [existingAccounts].
 *
 * - Accounts are matched by provider account id (`externalAccountId`), or for legacy Experian
 *   imports lacking an `externalAccountId` by Experian report URL, category, and institution. A match
 *   keeps the local id, the user's category choice and any custom label, and takes the fresh balance.
 *   An account that was previously stored under a different connection (for example after re-claiming
 *   a SimpleFIN setup token) is adopted by this connection instead of being duplicated.
 * - Accounts the provider returns that are not known yet are added. Those listed in
 *   [excludedExternalAccountIds] (legacy "removed" accounts) are added as *hidden* so they stay out
 *   of the overview. Hidden accounts are never skipped: they keep syncing and keep their hidden flag.
 * - Accounts of this connection that the provider did not return are left untouched.
 */
fun mergeProviderAccounts(
  existingAccounts: List<AccountItem>,
  connectionId: String,
  fetchedAccounts: List<AccountItem>,
  excludedExternalAccountIds: Set<String> = emptySet(),
  permanentlyRemovedExternalAccountIds: Set<String> = emptySet(),
  institutionNameHint: String? = null,
  logoAssetNameHint: String? = null,
): AccountMergeResult {
  val fetchedByExtId = LinkedHashMap<String, AccountItem>()
  val fetchedWithoutExtId = mutableListOf<AccountItem>()
  for (fresh in fetchedAccounts) {
    val extId = fresh.externalAccountId
    if (extId != null && extId in permanentlyRemovedExternalAccountIds) continue
    if (extId == null) {
      fetchedWithoutExtId += fresh
    } else {
      fetchedByExtId[extId] = fresh
    }
  }

  val isExperianSync = connectionId == EXPERIAN_CONNECTION_ID
  val usedExtIds = mutableSetOf<String>()
  val merged =
    existingAccounts.map { prior ->
      val extId = prior.externalAccountId
      val canMatchExtId =
        extId != null && (prior.provider != SyncProvider.MANUAL || isExperianSync)
      val directMatch =
        if (canMatchExtId) {
          fetchedByExtId[extId]?.takeIf { it.provider == prior.provider }
        } else {
          null
        }
      val legacyExperianMatch =
        if (
          directMatch == null &&
            isExperianSync &&
            prior.provider == SyncProvider.MANUAL &&
            extId == null &&
            ExperianImportParser.isExperianReportUrl(prior.manualSourceUrl)
        ) {
          fetchedByExtId.values.firstOrNull { fresh ->
            val freshExtId = fresh.externalAccountId
            freshExtId != null &&
              freshExtId !in usedExtIds &&
              fresh.category == prior.category &&
              (prior.institutionId == fresh.institutionId ||
                normalizeInstitutionKey(prior.institutionName) ==
                  normalizeInstitutionKey(fresh.institutionName))
          }
        } else {
          null
        }
      val fresh = directMatch ?: legacyExperianMatch
      val matchedExtId = fresh?.externalAccountId
      if (fresh != null && matchedExtId != null && usedExtIds.add(matchedExtId)) {
        fresh.copy(
          id = prior.id,
          institutionId = fresh.institutionId,
          institutionName = prior.institutionName.ifBlank { fresh.institutionName },
          category = prior.category,
          isHidden = prior.isHidden,
          accountLabel = prior.accountLabel.ifBlank { fresh.accountLabel },
          logoBase64 = fresh.logoBase64 ?: prior.logoBase64,
          logoUrl = fresh.logoUrl ?: prior.logoUrl,
          logoAssetName = prior.logoAssetName ?: fresh.logoAssetName,
          manualSourceUrl = prior.manualSourceUrl ?: fresh.manualSourceUrl,
          balanceLocator = prior.balanceLocator ?: fresh.balanceLocator,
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
        prior
      }
    }

  val knownIds = merged.mapTo(mutableSetOf()) { it.id }
  val added =
    (fetchedByExtId.values.filter { it.externalAccountId !in usedExtIds } + fetchedWithoutExtId)
      .map { fresh ->
        val institutionSettings =
          merged.firstOrNull { prior ->
            prior.connectionId == connectionId &&
              prior.provider == fresh.provider &&
              ((fresh.institutionId != "custom" && prior.institutionId == fresh.institutionId) ||
                prior.institutionName.equals(fresh.institutionName, ignoreCase = true))
          }
        fresh.copy(
          institutionName =
            institutionSettings?.institutionName
              ?: if (fresh.provider == SyncProvider.PLAID) {
                institutionNameHint?.takeIf { it.isNotBlank() } ?: fresh.institutionName
              } else {
                fresh.institutionName
              },
          logoAssetName =
            institutionSettings?.logoAssetName
              ?: (if (fresh.provider == SyncProvider.PLAID) logoAssetNameHint else null)
              ?: fresh.logoAssetName,
          isHidden = fresh.isHidden || fresh.externalAccountId in excludedExternalAccountIds,
        )
      }
      .filter { knownIds.add(it.id) }

  return AccountMergeResult(accounts = merged + added, addedAccounts = added)
}

private fun normalizeInstitutionKey(name: String): String =
  name.lowercase(Locale.ROOT).filter { it.isLetterOrDigit() }

