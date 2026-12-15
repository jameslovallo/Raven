package com.example.core

import android.net.Uri
import com.example.data.manual.CustomAccountDraft
import com.example.data.manual.EXPERIAN_CONNECTION_ID
import com.example.data.model.AccountItem
import com.example.data.model.InstitutionCatalog
import com.example.data.model.InstitutionItem
import com.example.data.model.LinkedConnection
import com.example.data.model.ProviderAccountRecord
import com.example.data.model.SyncProvider
import com.example.data.model.customInstitutionId
import com.example.data.repository.RavenRepository
import com.example.data.sync.GoogleDriveAppDataSyncManager
import com.example.data.sync.PlaidProductFocus
import com.google.android.gms.auth.api.identity.AuthorizationResult
import java.util.UUID
import kotlinx.coroutines.flow.first

enum class PendingDriveAction {
  PUSH,
  PULL,
  CONNECT_ONLY,
  SYNC_AUTO,
}

sealed interface SyncWorkflowOutcome {
  data class Updated(
    val accounts: List<AccountItem>,
    val connections: List<LinkedConnection>,
    val statusMessage: String,
    val institutions: List<InstitutionItem>? = null,
    val shouldSyncReminders: Boolean = false,
  ) : SyncWorkflowOutcome

  data class NeedsDriveResolution(
    val resolution: AuthorizationResult,
    val action: PendingDriveAction,
    val passphrase: String,
    val partialAccounts: List<AccountItem>? = null,
    val partialConnections: List<LinkedConnection>? = null,
    val partialInstitutions: List<InstitutionItem>? = null,
  ) : SyncWorkflowOutcome

  data class Error(
    val message: String,
    val accounts: List<AccountItem>? = null,
    val connections: List<LinkedConnection>? = null,
    val institutions: List<InstitutionItem>? = null,
  ) : SyncWorkflowOutcome
}

class SyncCoordinator(private val repository: RavenRepository) {

  suspend fun createPlaidLinkToken(focus: PlaidProductFocus): Result<String> =
    repository.plaidClient.createLinkToken(focus)

  suspend fun completePlaidLink(
    publicToken: String,
    institutionId: String?,
    institutionName: String?,
    currentAccounts: List<AccountItem>,
    currentConnections: List<LinkedConnection>,
    currentInstitutions: List<InstitutionItem> = emptyList(),
  ): SyncWorkflowOutcome {
    val exchange =
      repository.plaidClient.exchangePublicToken(publicToken).getOrElse { err ->
        return SyncWorkflowOutcome.Error(err.message ?: "Plaid token exchange failed")
      }
    val visuals =
      repository.plaidClient
        .fetchInstitutionVisuals(
          accessToken = exchange.accessToken,
          plaidInstitutionIdHint = institutionId,
        )
        .getOrNull()
    val instName =
      institutionName?.takeIf { it.isNotBlank() }
        ?: visuals?.name?.takeIf { it.isNotBlank() }
        ?: "Connected Institution"
    val matched = InstitutionCatalog.matchByInstitutionName(instName)
    val resolvedInstName = matched?.name ?: instName
    val resolvedInstId = matched?.id ?: customInstitutionId(instName)
    val institution =
      InstitutionItem(
        id = resolvedInstId,
        name = resolvedInstName,
        logoBase64 = visuals?.logoBase64,
        logoUrl = visuals?.logoUrl,
      )
    val connectionId = "plaid_${exchange.itemId}"

    val newConnection =
      LinkedConnection(
        id = connectionId,
        provider = SyncProvider.PLAID,
        institutionId = resolvedInstId,
        providerInstitutionId = institutionId,
        credential = exchange.accessToken,
      )

    return repository.plaidClient
      .fetchBalances(
        accessToken = exchange.accessToken,
        connectionId = connectionId,
        institutionIdHint = resolvedInstId,
        institutionNameHint = resolvedInstName,
        logoBase64 = visuals?.logoBase64,
        logoUrl = visuals?.logoUrl,
      )
      .fold(
        onSuccess = { fetched ->
          val updatedConnections =
            currentConnections.filterNot { it.id == connectionId } + newConnection
          val merge =
            repository.mergeSyncedAccounts(
              currentAccounts,
              currentInstitutions,
              connectionId,
              fetched,
            )
          val updatedInstitutions =
            if (merge.institutions.any { it.id == institution.id }) merge.institutions
            else merge.institutions + institution
          val updatedAccounts = merge.accounts
          repository.savePayload(updatedAccounts, updatedConnections, updatedInstitutions)
          SyncWorkflowOutcome.Updated(
            accounts = updatedAccounts,
            connections = updatedConnections,
            institutions = updatedInstitutions,
            statusMessage = "Connected ${institution.name} (${fetched.size} accounts)",
          )
        },
        onFailure = { err ->
          val updatedConnections =
            currentConnections.filterNot { it.id == connectionId } + newConnection
          val updatedInstitutions =
            if (currentInstitutions.any { it.id == institution.id }) currentInstitutions
            else currentInstitutions + institution
          repository.savePayload(currentAccounts, updatedConnections, updatedInstitutions)
          SyncWorkflowOutcome.Error(
            message = err.message ?: "Linked institution, but initial balance fetch failed",
            connections = updatedConnections,
            institutions = updatedInstitutions,
          )
        },
      )
  }

  suspend fun connectSimpleFin(
    setupToken: String,
    currentAccounts: List<AccountItem>,
    currentConnections: List<LinkedConnection>,
    currentInstitutions: List<InstitutionItem> = emptyList(),
  ): SyncWorkflowOutcome {
    val accessUrl =
      repository.simpleFinClient.claimSetupToken(setupToken).getOrElse { err ->
        return SyncWorkflowOutcome.Error(err.message ?: "SimpleFIN Setup Token claim failed")
      }
    val connectionId = "sf_${UUID.randomUUID().toString().take(8)}"
    return repository.simpleFinClient
      .fetchAccounts(accessUrl, connectionId)
      .fold(
        onSuccess = { fetched ->
          val connection =
            LinkedConnection(
              id = connectionId,
              provider = SyncProvider.SIMPLEFIN,
              credential = accessUrl,
            )
          val updatedConnections = currentConnections + connection
          val merge = repository.mergeSyncedAccounts(currentAccounts, currentInstitutions, connectionId, fetched)
          val updatedAccounts = merge.accounts
          repository.savePayload(updatedAccounts, updatedConnections, merge.institutions)
          SyncWorkflowOutcome.Updated(
            accounts = updatedAccounts,
            connections = updatedConnections,
            institutions = merge.institutions,
            statusMessage = "Connected via SimpleFIN (${fetched.size} accounts)",
          )
        },
        onFailure = { err ->
          SyncWorkflowOutcome.Error(
            err.message ?: "Connected SimpleFIN, but account fetch failed"
          )
        },
      )
  }

  suspend fun syncExperianReportAccounts(
    currentAccounts: List<AccountItem>,
    currentConnections: List<LinkedConnection>,
    importedAccounts: List<ProviderAccountRecord>,
    currentInstitutions: List<InstitutionItem> = emptyList(),
  ): SyncWorkflowOutcome {
    val merge =
      repository.mergeSyncedAccounts(
        existingAccounts = currentAccounts,
        existingInstitutions = currentInstitutions,
        connectionId = EXPERIAN_CONNECTION_ID,
        fetchedRecords = importedAccounts,
      )
    repository.savePayload(merge.accounts, currentConnections, merge.institutions)

    val addedCount = merge.addedAccounts.size
    val updatedCount = (importedAccounts.size - addedCount).coerceAtLeast(0)
    val summary =
      when {
        addedCount > 0 && updatedCount > 0 ->
          "Synced ${importedAccounts.size} Experian accounts ($addedCount added, $updatedCount updated)"
        addedCount > 0 ->
          "Synced $addedCount new account${if (addedCount == 1) "" else "s"} from Experian"
        else ->
          "Updated $updatedCount Experian account${if (updatedCount == 1) "" else "s"}"
      }

    val pushResult = pushCrossDeviceTargetsIfConfigured(merge.accounts, currentConnections, merge.institutions)
    return when {
      pushResult.needsDriveResolution != null -> pushResult.needsDriveResolution
      pushResult.error != null ->
        SyncWorkflowOutcome.Error(
          message = pushResult.error,
          accounts = merge.accounts,
          connections = currentConnections,
          institutions = merge.institutions,
        )
      pushResult.syncedTargetCount > 0 ->
        SyncWorkflowOutcome.Updated(
          accounts = merge.accounts,
          connections = currentConnections,
          institutions = merge.institutions,
          statusMessage = "$summary & synced cross-device backup",
          shouldSyncReminders = true,
        )
      else ->
        SyncWorkflowOutcome.Updated(
          accounts = merge.accounts,
          connections = currentConnections,
          institutions = merge.institutions,
          statusMessage = summary,
          shouldSyncReminders = true,
        )
    }
  }

  suspend fun syncCustomScrapedAccounts(
    currentAccounts: List<AccountItem>,
    currentConnections: List<LinkedConnection>,
    currentInstitutions: List<InstitutionItem>,
    institutionIdOverride: String? = null,
    institutionName: String,
    websiteUrl: String,
    pickedImageUri: Uri? = null,
    drafts: List<CustomAccountDraft>,
  ): SyncWorkflowOutcome {
    val logoAssetName = pickedImageUri?.let { uri -> repository.savePickedAsset(uri).getOrNull() }
    val merge =
      AccountEditLogic.applyCustomAccountDrafts(
        existingAccounts = currentAccounts,
        existingInstitutions = currentInstitutions,
        institutionIdOverride = institutionIdOverride,
        institutionName = institutionName,
        websiteUrl = websiteUrl,
        logoAssetName = logoAssetName,
        drafts = drafts,
      )
    repository.savePayload(merge.accounts, currentConnections, merge.institutions)

    val addedCount = merge.addedAccounts.size
    val updatedCount = (drafts.size - addedCount).coerceAtLeast(0)
    val summary =
      when {
        addedCount > 0 && updatedCount > 0 ->
          "Saved ${drafts.size} accounts ($addedCount added, $updatedCount updated)"
        addedCount > 0 ->
          "Added $addedCount account${if (addedCount == 1) "" else "s"} from $institutionName"
        else ->
          "Updated $updatedCount account${if (updatedCount == 1) "" else "s"}"
      }

    val pushResult = pushCrossDeviceTargetsIfConfigured(merge.accounts, currentConnections, merge.institutions)
    return when {
      pushResult.needsDriveResolution != null -> pushResult.needsDriveResolution
      pushResult.error != null ->
        SyncWorkflowOutcome.Error(
          message = pushResult.error,
          accounts = merge.accounts,
          connections = currentConnections,
          institutions = merge.institutions,
        )
      pushResult.syncedTargetCount > 0 ->
        SyncWorkflowOutcome.Updated(
          accounts = merge.accounts,
          connections = currentConnections,
          institutions = merge.institutions,
          statusMessage = "$summary & synced cross-device backup",
          shouldSyncReminders = true,
        )
      else ->
        SyncWorkflowOutcome.Updated(
          accounts = merge.accounts,
          connections = currentConnections,
          institutions = merge.institutions,
          statusMessage = summary,
          shouldSyncReminders = true,
        )
    }
  }

  /**
   * Ordered full sync:
   * 1) Synchronize financial data from live Plaid / SimpleFIN connections.
   * 2) Synchronize encrypted configuration across configured cross-device targets.
   */
  suspend fun syncFinancialThenDevices(
    initialAccounts: List<AccountItem>,
    initialConnections: List<LinkedConnection>,
    initialInstitutions: List<InstitutionItem> = emptyList(),
  ): SyncWorkflowOutcome {
    val syncMeta = repository.syncMetadataFlow.first()
    val passphrase = repository.getSavedPassphrase()
    val hasCrossDeviceTarget =
      !passphrase.isNullOrBlank() &&
        (syncMeta.localFolderUri != null || syncMeta.driveAuthorized)

    if (initialConnections.isEmpty() && !hasCrossDeviceTarget) {
      return SyncWorkflowOutcome.Updated(
        accounts = initialAccounts,
        connections = initialConnections,
        institutions = initialInstitutions,
        statusMessage = "No sync sources configured",
      )
    }

    var currentAccounts = initialAccounts
    var currentConnections = initialConnections
    var currentInstitutions = initialInstitutions
    var financialRefreshedCount = 0
    var financialError: String? = null

    if (initialConnections.isNotEmpty()) {
      val outcome = repository.refreshLiveConnections(initialAccounts, initialInstitutions, initialConnections)
      currentAccounts = outcome.accounts
      currentConnections = outcome.connections
      currentInstitutions = outcome.institutions
      financialRefreshedCount = outcome.refreshedCount
      financialError = outcome.errors.firstOrNull()
    }

    val pushResult = pushCrossDeviceTargetsIfConfigured(currentAccounts, currentConnections, currentInstitutions)
    if (pushResult.needsDriveResolution != null) {
      return pushResult.needsDriveResolution
    }

    val combinedError = financialError ?: pushResult.error
    if (combinedError != null) {
      return SyncWorkflowOutcome.Error(
        message = combinedError,
        accounts = currentAccounts,
        connections = currentConnections,
        institutions = currentInstitutions,
      )
    }

    val message =
      when {
        financialRefreshedCount > 0 && pushResult.syncedTargetCount > 0 ->
          "Synced accounts & cross-device backup"
        financialRefreshedCount > 0 ->
          "Refreshed $financialRefreshedCount live connection(s)"
        pushResult.syncedTargetCount > 0 -> "Cross-device backup synced"
        else -> "Sync complete"
      }
    return SyncWorkflowOutcome.Updated(
      accounts = currentAccounts,
      connections = currentConnections,
      institutions = currentInstitutions,
      statusMessage = message,
      shouldSyncReminders = initialConnections.isNotEmpty(),
    )
  }

  private data class CrossDevicePushResult(
    val syncedTargetCount: Int = 0,
    val error: String? = null,
    val needsDriveResolution: SyncWorkflowOutcome.NeedsDriveResolution? = null,
  )

  private suspend fun pushCrossDeviceTargetsIfConfigured(
    accounts: List<AccountItem>,
    connections: List<LinkedConnection>,
    institutions: List<InstitutionItem>,
  ): CrossDevicePushResult {
    val syncMeta = repository.syncMetadataFlow.first()
    val passphrase = repository.getSavedPassphrase()
    val hasCrossDeviceTarget =
      !passphrase.isNullOrBlank() &&
        (syncMeta.localFolderUri != null || syncMeta.driveAuthorized)
    if (!hasCrossDeviceTarget || passphrase.isNullOrBlank()) {
      return CrossDevicePushResult()
    }

    var deviceSyncedCount = 0
    var deviceSyncError: String? = null
    if (syncMeta.localFolderUri != null) {
      repository
        .pushToLocalFolder(accounts, connections, passphrase, institutions = institutions)
        .onSuccess { deviceSyncedCount++ }
        .onFailure { err -> deviceSyncError = err.message ?: "Local folder sync failed" }
    }
    if (syncMeta.driveAuthorized) {
      repository.driveSyncManager
        .requestAppDataAuthorization()
        .onSuccess { outcome ->
          when (outcome) {
            is GoogleDriveAppDataSyncManager.AuthOutcome.Token -> {
              repository
                .pushToGoogleDrive(
                  outcome.accessToken,
                  accounts,
                  connections,
                  passphrase,
                  institutions = institutions,
                )
                .onSuccess { deviceSyncedCount++ }
                .onFailure { err -> deviceSyncError = err.message ?: "Drive sync failed" }
            }
            is GoogleDriveAppDataSyncManager.AuthOutcome.NeedsResolution -> {
              return CrossDevicePushResult(
                syncedTargetCount = deviceSyncedCount,
                needsDriveResolution =
                  SyncWorkflowOutcome.NeedsDriveResolution(
                    resolution = outcome.result,
                    action = PendingDriveAction.PUSH,
                    passphrase = passphrase,
                    partialAccounts = accounts,
                    partialConnections = connections,
                    partialInstitutions = institutions,
                  ),
              )
            }
          }
        }
        .onFailure { err -> deviceSyncError = err.message ?: "Drive authorization failed" }
    }
    return CrossDevicePushResult(syncedTargetCount = deviceSyncedCount, error = deviceSyncError)
  }

  suspend fun linkAndSyncLocalFolder(
    uri: Uri,
    currentAccounts: List<AccountItem>,
    currentConnections: List<LinkedConnection>,
    currentInstitutions: List<InstitutionItem> = emptyList(),
  ): SyncWorkflowOutcome {
    val folderName = repository.setLocalSyncFolder(uri)
    val passphrase = repository.getSavedPassphrase()
    if (passphrase.isNullOrBlank()) {
      return SyncWorkflowOutcome.Updated(
        accounts = currentAccounts,
        connections = currentConnections,
        institutions = currentInstitutions,
        statusMessage = "Linked folder: $folderName",
      )
    }
    val isFreshDevice = currentAccounts.isEmpty() && currentConnections.isEmpty() && currentInstitutions.isEmpty()
    if (isFreshDevice) {
      val restored = repository.pullFromLocalFolder(passphrase)
      if (restored.isSuccess) {
        val payload = restored.getOrThrow()
        return SyncWorkflowOutcome.Updated(
          accounts = payload.accounts,
          connections = payload.connections,
          institutions = payload.institutions,
          statusMessage = "Linked $folderName & restored ${payload.accounts.size} accounts",
          shouldSyncReminders = true,
        )
      }
    }
    val pushResult =
      repository.pushToLocalFolder(
        currentAccounts,
        currentConnections,
        passphrase,
        institutions = currentInstitutions,
      )
    val status =
      if (pushResult.isSuccess) "Linked & synced to $folderName" else "Linked folder: $folderName"
    return SyncWorkflowOutcome.Updated(
      accounts = currentAccounts,
      connections = currentConnections,
      institutions = currentInstitutions,
      statusMessage = status,
    )
  }

  suspend fun executeDriveAction(
    accessToken: String,
    action: PendingDriveAction,
    passphrase: String,
    currentAccounts: List<AccountItem>,
    currentConnections: List<LinkedConnection>,
    currentInstitutions: List<InstitutionItem> = emptyList(),
  ): SyncWorkflowOutcome {
    return when (action) {
      PendingDriveAction.CONNECT_ONLY -> {
        repository.markDriveAuthorized(true)
        SyncWorkflowOutcome.Updated(
          accounts = currentAccounts,
          connections = currentConnections,
          institutions = currentInstitutions,
          statusMessage = "Connected to Google Drive",
        )
      }
      PendingDriveAction.SYNC_AUTO -> {
        repository.markDriveAuthorized(true)
        val pass = passphrase.ifBlank { repository.getSavedPassphrase().orEmpty() }
        if (pass.isBlank()) {
          return SyncWorkflowOutcome.Updated(
            accounts = currentAccounts,
            connections = currentConnections,
            institutions = currentInstitutions,
            statusMessage = "Connected to Google Drive",
          )
        }
        val isFreshDevice = currentAccounts.isEmpty() && currentConnections.isEmpty() && currentInstitutions.isEmpty()
        if (isFreshDevice) {
          val restored = repository.pullFromGoogleDrive(accessToken, pass)
          if (restored.isSuccess) {
            val payload = restored.getOrThrow()
            return SyncWorkflowOutcome.Updated(
              accounts = payload.accounts,
              connections = payload.connections,
              institutions = payload.institutions,
              statusMessage = "Restored ${payload.accounts.size} accounts from Google Drive",
              shouldSyncReminders = true,
            )
          }
        }
        repository
          .pushToGoogleDrive(
            accessToken,
            currentAccounts,
            currentConnections,
            pass,
            institutions = currentInstitutions,
          )
          .fold(
            onSuccess = {
              SyncWorkflowOutcome.Updated(
                accounts = currentAccounts,
                connections = currentConnections,
                institutions = currentInstitutions,
                statusMessage = "Connected & synced to Google Drive",
              )
            },
            onFailure = { err ->
              SyncWorkflowOutcome.Error(err.message ?: "Drive sync failed")
            },
          )
      }
      PendingDriveAction.PUSH -> {
        repository
          .pushToGoogleDrive(
            accessToken,
            currentAccounts,
            currentConnections,
            passphrase,
            institutions = currentInstitutions,
          )
          .fold(
            onSuccess = {
              SyncWorkflowOutcome.Updated(
                accounts = currentAccounts,
                connections = currentConnections,
                institutions = currentInstitutions,
                statusMessage = "Encrypted YAML synced to Drive AppData",
              )
            },
            onFailure = { err ->
              SyncWorkflowOutcome.Error(err.message ?: "Drive upload failed")
            },
          )
      }
      PendingDriveAction.PULL -> {
        repository
          .pullFromGoogleDrive(accessToken, passphrase)
          .fold(
            onSuccess = { payload ->
              SyncWorkflowOutcome.Updated(
                accounts = payload.accounts,
                connections = payload.connections,
                institutions = payload.institutions,
                statusMessage = "Restored ${payload.accounts.size} accounts from Drive AppData",
                shouldSyncReminders = true,
              )
            },
            onFailure = { err ->
              SyncWorkflowOutcome.Error(
                err.message ?: "Drive restore failed (check passphrase)"
              )
            },
          )
      }
    }
  }
}
