package com.example.core

import com.example.data.model.AccountItem
import com.example.data.model.InstitutionDestination
import com.example.data.model.InstitutionItem
import com.example.data.model.LinkedConnection
import com.example.data.model.SyncProvider
import java.text.SimpleDateFormat
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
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
  val destination: InstitutionDestination = InstitutionDestination.None,
  val accountIds: List<String>,
  val lastUpdatedEpochMs: Long? = null,
)

data class OrganizationRemovalResult(
  val remainingAccounts: List<AccountItem>,
  val remainingConnections: List<LinkedConnection>,
  val remainingInstitutions: List<InstitutionItem>,
  val removedAccountIds: Set<String>,
)

data class OrganizationRenameResult(
  val updatedAccounts: List<AccountItem>,
  val updatedConnections: List<LinkedConnection>,
  val updatedInstitutions: List<InstitutionItem>,
)

data class InstitutionConfigurationResult(
  val updatedAccounts: List<AccountItem>,
  val updatedConnections: List<LinkedConnection>,
  val updatedInstitutions: List<InstitutionItem>,
)

object OrganizationLogic {

  fun buildSettingsOrganizations(
    accounts: List<AccountItem>,
    connections: List<LinkedConnection>,
    institutions: List<InstitutionItem>,
  ): List<SettingsOrganization> {
    val institutionById = institutions.associateBy { it.id }
    val connectionById = connections.associateBy { it.id }
    val fromAccounts =
      accounts
        .groupBy { account -> account.institutionId }
        .entries
        .map { (key, orgAccounts) ->
          val first = orgAccounts.first()
          val institution = institutionById[key]
          val conn = first.connectionId?.let { connectionById[it] }
          val lastUpdatedEpochMs =
            (orgAccounts.mapNotNull { it.updatedAtEpochMs.takeIf { ts -> ts > 0L } } +
                listOfNotNull(conn?.lastSyncedEpochMs?.takeIf { it > 0L }))
              .maxOrNull()
          SettingsOrganization(
            key = "institution:$key",
            connectionId = first.connectionId,
            institutionId = key,
            institutionName = institution?.name ?: key,
            provider = conn?.provider ?: first.provider,
            logoBase64 = institution?.logoBase64,
            logoUrl = institution?.logoUrl,
            logoAssetName = institution?.logoAssetName,
            destination = institution?.destination ?: InstitutionDestination.None,
            accountIds = orgAccounts.map { it.id },
            lastUpdatedEpochMs = lastUpdatedEpochMs,
          )
        }

    return fromAccounts.sortedBy { it.institutionName.lowercase() }
  }

  /** Groups category accounts by the shared institution identity. */
  fun groupCategoryAccountsByInstitution(
    accounts: List<AccountItem>,
    institutions: List<InstitutionItem>,
  ): List<List<AccountItem>> {
    val nameById = institutions.associate { it.id to it.name }
    return accounts
      .groupBy { it.institutionId }
      .values
      .sortedWith(
        compareBy(
          { nameById[it.first().institutionId]?.lowercase().orEmpty() },
          { it.first().institutionId },
        )
      )
  }

  fun renameOrganization(
    accounts: List<AccountItem>,
    connections: List<LinkedConnection>,
    institutions: List<InstitutionItem>,
    connectionId: String?,
    institutionId: String,
    oldInstitutionName: String,
    newInstitutionName: String,
    nowEpochMs: Long = System.currentTimeMillis(),
  ): OrganizationRenameResult {
    val trimmed = newInstitutionName.trim()
    if (trimmed.isEmpty()) return OrganizationRenameResult(accounts, connections, institutions)
    val updatedInstitutions =
      institutions.map { institution ->
        if (institution.id == institutionId) institution.copy(name = trimmed) else institution
      }
    return OrganizationRenameResult(accounts, connections, updatedInstitutions)
  }

  fun updateInstitutionConfiguration(
    accounts: List<AccountItem>,
    connections: List<LinkedConnection>,
    institutions: List<InstitutionItem>,
    organization: SettingsOrganization,
    newInstitutionName: String,
    newLogoAssetName: String?,
    updateLogo: Boolean,
    destination: InstitutionDestination,
  ): InstitutionConfigurationResult {
    val trimmedName = newInstitutionName.trim().ifBlank { organization.institutionName }
    val updatedInstitutions =
      institutions.map { institution ->
        if (institution.id != organization.institutionId) return@map institution
        institution.copy(
          name = trimmedName,
          logoBase64 = institution.logoBase64,
          logoUrl = institution.logoUrl,
          logoAssetName = if (updateLogo) newLogoAssetName else institution.logoAssetName,
          destination = destination,
        )
      }
    return InstitutionConfigurationResult(accounts, connections, updatedInstitutions)
  }

  fun removeOrganization(
    accounts: List<AccountItem>,
    connections: List<LinkedConnection>,
    institutions: List<InstitutionItem>,
    connectionId: String?,
    institutionId: String,
    institutionName: String,
  ): OrganizationRemovalResult {
    val targetAccounts =
      accounts.filter { account ->
        account.institutionId == institutionId
      }
    val removedAccountIds = targetAccounts.mapTo(mutableSetOf()) { it.id }
    val removedExternalIdsByConnection =
      targetAccounts
        .filter { it.connectionId != null && it.externalAccountId != null }
        .groupBy { it.connectionId!! }
        .mapValues { (_, groupedAccounts) -> groupedAccounts.mapNotNull { it.externalAccountId }.toSet() }

    val remainingAccounts = accounts.filterNot { it.id in removedAccountIds }
    val remainingConnections =
      connections.mapNotNull { existingConn ->
        val removedIds = removedExternalIdsByConnection[existingConn.id].orEmpty()
        val stillHasAccountsForConn = remainingAccounts.any { it.connectionId == existingConn.id }
        if (existingConn.provider == SyncProvider.PLAID && !stillHasAccountsForConn) {
          null
        } else if (removedIds.isNotEmpty()) {
          existingConn.copy(
            permanentlyRemovedExternalAccountIds =
              (existingConn.permanentlyRemovedExternalAccountIds + removedIds).distinct()
          )
        } else {
          existingConn
        }
      }
    return OrganizationRemovalResult(
      remainingAccounts = remainingAccounts,
      remainingConnections = remainingConnections,
      remainingInstitutions = institutions.filterNot { it.id == institutionId },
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

  fun formatOrganizationUpdatedDate(epochMs: Long?): String? {
    if (epochMs == null || epochMs <= 0L) return null
    val localDate = Instant.ofEpochMilli(epochMs).atZone(ZoneId.systemDefault()).toLocalDate()
    return localDate.format(DateTimeFormatter.ofPattern("M/d", Locale.getDefault()))
  }
}
