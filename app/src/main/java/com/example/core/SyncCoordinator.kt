package com.example.core

import android.net.Uri
import com.example.data.model.AccountItem
import com.example.data.model.InstitutionCatalog
import com.example.data.model.LinkedConnection
import com.example.data.model.SyncProvider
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
    val shouldSyncReminders: Boolean = false,
  ) : SyncWorkflowOutcome

  data class NeedsDriveResolution(
    val resolution: AuthorizationResult,
    val action: PendingDriveAction,
    val passphrase: String,
    val partialAccounts: List<AccountItem>? = null,
    val partialConnections: List<LinkedConnection>? = null,
  ) : SyncWorkflowOutcome

  data class Error(
    val message: String,
    val accounts: List<AccountItem>? = null,
    val connections: List<LinkedConnection>? = null,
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
    val resolvedInstId = matched?.id ?: institutionId?.takeIf { it.isNotBlank() } ?: "custom"
    val connectionId = "plaid_${exchange.itemId}"

    val newConnection =
      LinkedConnection(
        id = connectionId,
        provider = SyncProvider.PLAID,
        institutionId = resolvedInstId,
        institutionName = matched?.name ?: instName,
        credential = exchange.accessToken,
        logoBase64 = visuals?.logoBase64,
        logoUrl = visuals?.logoUrl,
      )

    return repository.plaidClient
      .fetchBalances(
        accessToken = exchange.accessToken,
        connectionId = connectionId,
        institutionIdHint = resolvedInstId,
        institutionNameHint = instName,
        logoBase64 = visuals?.logoBase64,
        logoUrl = visuals?.logoUrl,
      )
      .fold(
        onSuccess = { fetched ->
          val updatedConnections =
            currentConnections.filterNot { it.id == connectionId } + newConnection
          val updatedAccounts =
            repository.mergeSyncedAccounts(
              currentAccounts,
              connectionId,
              fetched,
              institutionNameHint = newConnection.institutionName,
              logoAssetNameHint = newConnection.logoAssetName,
            ).accounts
          repository.savePayload(updatedAccounts, updatedConnections)
          SyncWorkflowOutcome.Updated(
            accounts = updatedAccounts,
            connections = updatedConnections,
            statusMessage = "Connected ${newConnection.institutionName} (${fetched.size} accounts)",
          )
        },
        onFailure = { err ->
          val updatedConnections =
            currentConnections.filterNot { it.id == connectionId } + newConnection
          repository.savePayload(currentAccounts, updatedConnections)
          SyncWorkflowOutcome.Error(
            message = err.message ?: "Linked institution, but initial balance fetch failed",
            connections = updatedConnections,
          )
        },
      )
  }

  suspend fun connectSimpleFin(
    setupToken: String,
    currentAccounts: List<AccountItem>,
    currentConnections: List<LinkedConnection>,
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
          val instName = fetched.firstOrNull()?.institutionName ?: "SimpleFIN Bridge"
          val instId = fetched.firstOrNull()?.institutionId ?: "custom"
          val connection =
            LinkedConnection(
              id = connectionId,
              provider = SyncProvider.SIMPLEFIN,
              institutionId = instId,
              institutionName = instName,
              credential = accessUrl,
            )
          val updatedConnections = currentConnections + connection
          val updatedAccounts =
            repository.mergeSyncedAccounts(currentAccounts, connectionId, fetched).accounts
          repository.savePayload(updatedAccounts, updatedConnections)
          SyncWorkflowOutcome.Updated(
            accounts = updatedAccounts,
            connections = updatedConnections,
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

  /**
   * Ordered full sync:
   * 1) Synchronize financial data from live Plaid / SimpleFIN connections.
   * 2) Synchronize encrypted configuration across configured cross-device targets.
   */
  suspend fun syncFinancialThenDevices(
    initialAccounts: List<AccountItem>,
    initialConnections: List<LinkedConnection>,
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
        statusMessage = "No sync sources configured",
      )
    }

    var currentAccounts = initialAccounts
    var currentConnections = initialConnections
    var financialRefreshedCount = 0
    var financialError: String? = null

    if (initialConnections.isNotEmpty()) {
      val outcome = repository.refreshLiveConnections(initialAccounts, initialConnections)
      currentAccounts = outcome.accounts
      currentConnections = outcome.connections
      financialRefreshedCount = outcome.refreshedCount
      financialError = outcome.errors.firstOrNull()
    }

    var deviceSyncedCount = 0
    var deviceSyncError: String? = null
    if (hasCrossDeviceTarget && !passphrase.isNullOrBlank()) {
      val linkedApps = repository.linkedAppsFlow.first()
      if (syncMeta.localFolderUri != null) {
        repository
          .pushToLocalFolder(currentAccounts, currentConnections, passphrase, linkedApps)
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
                    currentAccounts,
                    currentConnections,
                    passphrase,
                    linkedApps,
                  )
                  .onSuccess { deviceSyncedCount++ }
                  .onFailure { err -> deviceSyncError = err.message ?: "Drive sync failed" }
              }
              is GoogleDriveAppDataSyncManager.AuthOutcome.NeedsResolution -> {
                return SyncWorkflowOutcome.NeedsDriveResolution(
                  resolution = outcome.result,
                  action = PendingDriveAction.PUSH,
                  passphrase = passphrase,
                  partialAccounts = currentAccounts,
                  partialConnections = currentConnections,
                )
              }
            }
          }
          .onFailure { err -> deviceSyncError = err.message ?: "Drive authorization failed" }
      }
    }

    val combinedError = financialError ?: deviceSyncError
    if (combinedError != null) {
      return SyncWorkflowOutcome.Error(
        message = combinedError,
        accounts = currentAccounts,
        connections = currentConnections,
      )
    }

    val message =
      when {
        financialRefreshedCount > 0 && deviceSyncedCount > 0 ->
          "Synced accounts & cross-device backup"
        financialRefreshedCount > 0 ->
          "Refreshed $financialRefreshedCount live connection(s)"
        deviceSyncedCount > 0 -> "Cross-device backup synced"
        else -> "Sync complete"
      }
    return SyncWorkflowOutcome.Updated(
      accounts = currentAccounts,
      connections = currentConnections,
      statusMessage = message,
      shouldSyncReminders = initialConnections.isNotEmpty(),
    )
  }

  suspend fun linkAndSyncLocalFolder(
    uri: Uri,
    currentAccounts: List<AccountItem>,
    currentConnections: List<LinkedConnection>,
  ): SyncWorkflowOutcome {
    val folderName = repository.setLocalSyncFolder(uri)
    val passphrase = repository.getSavedPassphrase()
    if (passphrase.isNullOrBlank()) {
      return SyncWorkflowOutcome.Updated(
        accounts = currentAccounts,
        connections = currentConnections,
        statusMessage = "Linked folder: $folderName",
      )
    }
    val isFreshDevice = currentAccounts.isEmpty() && currentConnections.isEmpty()
    if (isFreshDevice) {
      val restored = repository.pullFromLocalFolder(passphrase)
      if (restored.isSuccess) {
        val payload = restored.getOrThrow()
        return SyncWorkflowOutcome.Updated(
          accounts = payload.accounts,
          connections = payload.connections,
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
        repository.linkedAppsFlow.first(),
      )
    val status =
      if (pushResult.isSuccess) "Linked & synced to $folderName" else "Linked folder: $folderName"
    return SyncWorkflowOutcome.Updated(
      accounts = currentAccounts,
      connections = currentConnections,
      statusMessage = status,
    )
  }

  suspend fun executeDriveAction(
    accessToken: String,
    action: PendingDriveAction,
    passphrase: String,
    currentAccounts: List<AccountItem>,
    currentConnections: List<LinkedConnection>,
  ): SyncWorkflowOutcome {
    return when (action) {
      PendingDriveAction.CONNECT_ONLY -> {
        repository.markDriveAuthorized(true)
        SyncWorkflowOutcome.Updated(
          accounts = currentAccounts,
          connections = currentConnections,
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
            statusMessage = "Connected to Google Drive",
          )
        }
        val isFreshDevice = currentAccounts.isEmpty() && currentConnections.isEmpty()
        if (isFreshDevice) {
          val restored = repository.pullFromGoogleDrive(accessToken, pass)
          if (restored.isSuccess) {
            val payload = restored.getOrThrow()
            return SyncWorkflowOutcome.Updated(
              accounts = payload.accounts,
              connections = payload.connections,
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
            repository.linkedAppsFlow.first(),
          )
          .fold(
            onSuccess = {
              SyncWorkflowOutcome.Updated(
                accounts = currentAccounts,
                connections = currentConnections,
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
            repository.linkedAppsFlow.first(),
          )
          .fold(
            onSuccess = {
              SyncWorkflowOutcome.Updated(
                accounts = currentAccounts,
                connections = currentConnections,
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
