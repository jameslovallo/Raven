package com.example.core

import com.example.data.model.AccountItem
import com.example.data.model.LinkedConnection
import com.example.data.model.SyncProvider
import com.example.data.model.institutionIconUrl
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class SettingsOrganization(
  val key: String,
  val connectionId: String?,
  val institutionId: String,
  val institutionName: String,
  val provider: SyncProvider,
  val logoBase64: String?,
  val logoUrl: String?,
  val logoAssetName: String? = null,
  val accountIds: List<String>,
)

data class OrganizationRemovalResult(
  val remainingAccounts: List<AccountItem>,
  val remainingConnections: List<LinkedConnection>,
  val removedAccountIds: Set<String>,
)

data class OrganizationRenameResult(
  val updatedAccounts: List<AccountItem>,
  val updatedConnections: List<LinkedConnection>,
)

data class InstitutionConfigurationResult(
  val updatedAccounts: List<AccountItem>,
  val updatedConnections: List<LinkedConnection>,
)

object OrganizationLogic {

  fun matchesOrganization(
    account: AccountItem,
    connectionId: String?,
    institutionId: String,
    institutionName: String,
    connectionProvider: SyncProvider?,
  ): Boolean {
    return if (connectionId != null) {
      if (connectionProvider == SyncProvider.PLAID) {
        account.connectionId == connectionId
      } else {
        account.connectionId == connectionId &&
          account.institutionId == institutionId &&
          account.institutionName.equals(institutionName, ignoreCase = true)
      }
    } else {
      account.connectionId == null &&
        account.institutionId == institutionId &&
        account.institutionName.equals(institutionName, ignoreCase = true)
    }
  }

  fun buildSettingsOrganizations(
    accounts: List<AccountItem>,
    connections: List<LinkedConnection>,
  ): List<SettingsOrganization> {
    val connById = connections.associateBy { it.id }
    val fromAccounts =
      accounts
        .groupBy { account ->
          val conn = account.connectionId?.let { connById[it] }
          when {
            account.connectionId != null && conn?.provider == SyncProvider.PLAID ->
              "conn:${account.connectionId}"
            account.connectionId != null ->
              "org:${account.connectionId}:${account.institutionId}:${account.institutionName.lowercase()}"
            else ->
              "manual:${account.institutionId}:${account.institutionName.lowercase()}"
          }
        }
        .entries
        .map { (key, orgAccounts) ->
          val first = orgAccounts.first()
          val conn = first.connectionId?.let { connById[it] }
          SettingsOrganization(
            key = key,
            connectionId = first.connectionId,
            institutionId = conn?.institutionId ?: first.institutionId,
            institutionName =
              conn?.institutionName?.takeIf { conn.provider == SyncProvider.PLAID }
                ?: first.institutionName,
            provider = conn?.provider ?: first.provider,
            logoBase64 = conn?.logoBase64 ?: orgAccounts.firstNotNullOfOrNull { it.logoBase64 },
            logoUrl = conn?.logoUrl ?: orgAccounts.firstNotNullOfOrNull { it.logoUrl },
            logoAssetName = conn?.logoAssetName ?: orgAccounts.firstNotNullOfOrNull { it.logoAssetName },
            accountIds = orgAccounts.map { it.id },
          )
        }

    val representedConnIds = fromAccounts.mapNotNull { it.connectionId }.toSet()
    val orphanConnections =
      connections
        .filterNot { it.id in representedConnIds }
        .map { conn ->
          SettingsOrganization(
            key = "conn:${conn.id}",
            connectionId = conn.id,
            institutionId = conn.institutionId,
            institutionName = conn.institutionName,
            provider = conn.provider,
            logoBase64 = conn.logoBase64,
            logoUrl = conn.logoUrl,
            logoAssetName = conn.logoAssetName,
            accountIds = emptyList(),
          )
        }

    return (fromAccounts + orphanConnections).sortedBy { it.institutionName.lowercase() }
  }

  /**
   * Groups category accounts by institution, keeping custom manual accounts separate from synced
   * accounts even when they share a brand name so tapping the header opens the right destination.
   */
  fun groupCategoryAccountsByInstitution(accounts: List<AccountItem>): List<List<AccountItem>> {
    return accounts
      .groupBy { Triple(it.institutionId, it.institutionName, it.provider == SyncProvider.MANUAL) }
      .values
      .sortedWith(
        compareBy(
          { it.first().institutionName.lowercase() },
          { it.first().institutionId },
          { it.first().provider != SyncProvider.MANUAL },
        )
      )
  }

  fun renameOrganization(
    accounts: List<AccountItem>,
    connections: List<LinkedConnection>,
    connectionId: String?,
    institutionId: String,
    oldInstitutionName: String,
    newInstitutionName: String,
    nowEpochMs: Long = System.currentTimeMillis(),
  ): OrganizationRenameResult {
    val trimmed = newInstitutionName.trim()
    if (trimmed.isEmpty()) return OrganizationRenameResult(accounts, connections)
    val conn = connectionId?.let { id -> connections.firstOrNull { it.id == id } }
    val updatedAccounts =
      accounts.map { account ->
        if (matchesOrganization(account, connectionId, institutionId, oldInstitutionName, conn?.provider)) {
          account.copy(institutionName = trimmed, updatedAtEpochMs = nowEpochMs)
        } else {
          account
        }
      }
    val updatedConnections =
      if (connectionId == null) {
        connections
      } else {
        connections.map { existingConn ->
          val shouldUpdate =
            existingConn.id == connectionId &&
              (existingConn.provider == SyncProvider.PLAID ||
                existingConn.institutionName.equals(oldInstitutionName, ignoreCase = true))
          if (shouldUpdate) existingConn.copy(institutionName = trimmed) else existingConn
        }
      }
    return OrganizationRenameResult(updatedAccounts, updatedConnections)
  }

  fun updateInstitutionConfiguration(
    accounts: List<AccountItem>,
    connections: List<LinkedConnection>,
    organization: SettingsOrganization,
    newInstitutionName: String,
    newLogoAssetName: String?,
    updateLogo: Boolean,
    updateWebsite: Boolean,
    websiteUrl: String?,
  ): InstitutionConfigurationResult {
    val trimmedName = newInstitutionName.trim().ifBlank { organization.institutionName }
    val cleanWebsite = websiteUrl?.trim()?.takeIf { it.isNotEmpty() }
    val accountIds = organization.accountIds.toSet()
    val isCustom = organization.provider == SyncProvider.MANUAL && updateWebsite
    val updatedAccounts =
      accounts.map { account ->
        if (account.id !in accountIds) return@map account
        val nextAssetName = if (updateLogo) newLogoAssetName else account.logoAssetName
        val websiteChanged = isCustom && account.manualSourceUrl != cleanWebsite
        account.copy(
          institutionName = trimmedName,
          logoAssetName = nextAssetName,
          logoUrl =
            if (isCustom && nextAssetName.isNullOrBlank() && (updateLogo || websiteChanged)) {
              institutionIconUrl(cleanWebsite)
            } else {
              account.logoUrl
            },
          manualSourceUrl = if (isCustom) cleanWebsite else account.manualSourceUrl,
          balanceLocator = if (websiteChanged) null else account.balanceLocator,
        )
      }
    val updatedConnections =
      if (organization.provider == SyncProvider.PLAID && organization.connectionId != null) {
        connections.map { connection ->
          if (connection.id != organization.connectionId) connection
          else {
            connection.copy(
              institutionName = trimmedName,
              logoAssetName = if (updateLogo) newLogoAssetName else connection.logoAssetName,
            )
          }
        }
      } else {
        connections
      }
    return InstitutionConfigurationResult(updatedAccounts, updatedConnections)
  }

  fun removeOrganization(
    accounts: List<AccountItem>,
    connections: List<LinkedConnection>,
    connectionId: String?,
    institutionId: String,
    institutionName: String,
  ): OrganizationRemovalResult {
    val conn = connectionId?.let { id -> connections.firstOrNull { it.id == id } }
    val targetAccounts =
      accounts.filter { account ->
        matchesOrganization(account, connectionId, institutionId, institutionName, conn?.provider)
      }
    val removedAccountIds = targetAccounts.mapTo(mutableSetOf()) { it.id }
    val removedExternalIds = targetAccounts.mapNotNull { it.externalAccountId }.toSet()

    val remainingAccounts = accounts.filterNot { it.id in removedAccountIds }
    val remainingConnections =
      if (connectionId == null) {
        connections
      } else {
        val stillHasAccountsForConn = remainingAccounts.any { it.connectionId == connectionId }
        if (!stillHasAccountsForConn) {
          connections.filterNot { it.id == connectionId }
        } else {
          connections.map { existingConn ->
            if (existingConn.id == connectionId) {
              existingConn.copy(
                permanentlyRemovedExternalAccountIds =
                  (existingConn.permanentlyRemovedExternalAccountIds + removedExternalIds).distinct()
              )
            } else {
              existingConn
            }
          }
        }
      }
    return OrganizationRemovalResult(
      remainingAccounts = remainingAccounts,
      remainingConnections = remainingConnections,
      removedAccountIds = removedAccountIds,
    )
  }

  fun formatLastSyncTimestamp(
    epochMs: Long?,
    nowMs: Long = System.currentTimeMillis(),
  ): String {
    if (epochMs == null || epochMs <= 0L) return "Never"
    if (nowMs - epochMs < 60_000L) return "Just now"
    return SimpleDateFormat("MMM d, h:mm a", Locale.getDefault()).format(Date(epochMs))
  }
}
