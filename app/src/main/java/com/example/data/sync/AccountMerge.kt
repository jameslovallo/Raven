package com.example.data.sync

import com.example.data.model.AccountItem
import com.example.data.model.SyncProvider

/** Result of folding a fresh provider account list into the locally stored accounts. */
data class AccountMergeResult(
  val accounts: List<AccountItem>,
  /** Accounts that were not known locally before this merge. */
  val addedAccounts: List<AccountItem>,
)

/**
 * Merges the accounts a provider (SimpleFIN, Plaid) just returned for [connectionId] into
 * [existingAccounts].
 *
 * - Accounts are matched by provider account id (`externalAccountId`). A match keeps the local id,
 *   the user's category choice and any custom label, and takes the fresh balance. An account that was
 *   previously stored under a different connection (for example after re-claiming a SimpleFIN setup
 *   token) is adopted by this connection instead of being duplicated.
 * - Accounts the provider returns that are not known yet are added, except those in
 *   [excludedExternalAccountIds]: the user removed those, so they are never brought back.
 * - Accounts of this connection that the provider did not return are left untouched. A provider can
 *   omit accounts temporarily (an institution needing re-authentication) or permanently; either way
 *   we never delete user data here. Their balances simply stop updating.
 */
fun mergeProviderAccounts(
  existingAccounts: List<AccountItem>,
  connectionId: String,
  fetchedAccounts: List<AccountItem>,
  excludedExternalAccountIds: Set<String> = emptySet(),
): AccountMergeResult {
  val fetchedByExtId = LinkedHashMap<String, AccountItem>()
  val fetchedWithoutExtId = mutableListOf<AccountItem>()
  for (fresh in fetchedAccounts) {
    val extId = fresh.externalAccountId
    when {
      extId == null -> fetchedWithoutExtId += fresh
      extId in excludedExternalAccountIds -> Unit
      else -> fetchedByExtId[extId] = fresh
    }
  }

  val usedExtIds = mutableSetOf<String>()
  val merged =
    existingAccounts.map { prior ->
      val extId = prior.externalAccountId
      val fresh =
        if (extId != null && prior.provider != SyncProvider.MANUAL) {
          fetchedByExtId[extId]?.takeIf { it.provider == prior.provider }
        } else {
          null
        }
      if (fresh != null && usedExtIds.add(extId!!)) {
        fresh.copy(
          id = prior.id,
          category = prior.category,
          accountLabel = prior.accountLabel.ifBlank { fresh.accountLabel },
          logoBase64 = fresh.logoBase64 ?: prior.logoBase64,
          logoUrl = fresh.logoUrl ?: prior.logoUrl,
        )
      } else {
        prior
      }
    }

  val knownIds = merged.mapTo(mutableSetOf()) { it.id }
  val added =
    (fetchedByExtId.values.filter { it.externalAccountId !in usedExtIds } + fetchedWithoutExtId)
      .filter { knownIds.add(it.id) }

  return AccountMergeResult(accounts = merged + added, addedAccounts = added)
}
