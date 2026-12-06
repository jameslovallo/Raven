package com.example.ui

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.AccountCategory
import com.example.data.model.AccountItem
import com.example.data.model.CategoryGroup
import com.example.data.model.SyncMetadata
import com.example.data.model.computeNetBalanceCents
import com.example.data.model.groupAccountsByCategory
import com.example.data.repository.RavenRepository
import com.example.data.sync.GoogleDriveAppDataSyncManager
import com.google.android.gms.auth.api.identity.AuthorizationResult
import java.util.UUID
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class PendingDriveAction {
  PUSH,
  PULL,
  CONNECT_ONLY,
}

data class RavenUiState(
  val isLoading: Boolean = true,
  val accounts: List<AccountItem> = emptyList(),
  val categoryGroups: List<CategoryGroup> = emptyList(),
  val netBalanceCents: Long = 0L,
  val syncMetadata: SyncMetadata = SyncMetadata(),
  val isSyncing: Boolean = false,
  val statusMessage: String? = null,
  val errorMessage: String? = null,
  val pendingDriveResolution: AuthorizationResult? = null,
  val savedPassphraseHint: String = "",
)

class RavenViewModel(application: Application) : AndroidViewModel(application) {

  private val repository = RavenRepository(application.applicationContext)

  private val accountsFlow = MutableStateFlow<List<AccountItem>>(emptyList())
  private val loadingFlow = MutableStateFlow(true)
  private val syncingFlow = MutableStateFlow(false)
  private val statusFlow = MutableStateFlow<String?>(null)
  private val errorFlow = MutableStateFlow<String?>(null)
  private val resolutionFlow = MutableStateFlow<AuthorizationResult?>(null)
  private val passphraseHintFlow = MutableStateFlow("")

  private var pendingDriveAction: PendingDriveAction = PendingDriveAction.CONNECT_ONLY
  private var pendingDrivePassphrase: String = ""

  val uiState: StateFlow<RavenUiState> =
    combine(
        loadingFlow,
        accountsFlow,
        repository.syncMetadataFlow,
        syncingFlow,
        statusFlow,
        errorFlow,
        resolutionFlow,
        passphraseHintFlow,
      ) { values ->
        val loading = values[0] as Boolean
        @Suppress("UNCHECKED_CAST")
        val accounts = values[1] as List<AccountItem>
        val syncMeta = values[2] as SyncMetadata
        val syncing = values[3] as Boolean
        val status = values[4] as String?
        val error = values[5] as String?
        val resolution = values[6] as AuthorizationResult?
        val passphrase = values[7] as String

        RavenUiState(
          isLoading = loading,
          accounts = accounts,
          categoryGroups = groupAccountsByCategory(accounts),
          netBalanceCents = computeNetBalanceCents(accounts),
          syncMetadata = syncMeta,
          isSyncing = syncing,
          statusMessage = status,
          errorMessage = error,
          pendingDriveResolution = resolution,
          savedPassphraseHint = passphrase,
        )
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = RavenUiState(),
      )

  init {
    viewModelScope.launch {
      val loaded = repository.loadAccounts()
      val savedPass = repository.getSavedPassphrase().orEmpty()
      accountsFlow.value = loaded
      passphraseHintFlow.value = savedPass
      loadingFlow.value = false
    }
  }

  fun clearMessages() {
    statusFlow.value = null
    errorFlow.value = null
  }

  fun consumeDriveResolution() {
    resolutionFlow.value = null
  }

  fun addAccount(
    institutionId: String,
    institutionName: String,
    accountLabel: String,
    category: AccountCategory,
    balanceCents: Long,
  ) {
    viewModelScope.launch {
      val newAccount =
        AccountItem(
          id = UUID.randomUUID().toString(),
          institutionId = institutionId,
          institutionName = institutionName.trim().ifEmpty { "Institution" },
          accountLabel = accountLabel.trim(),
          category = category,
          balanceCents = kotlin.math.abs(balanceCents),
          updatedAtEpochMs = System.currentTimeMillis(),
        )
      val updated = accountsFlow.value + newAccount
      accountsFlow.value = updated
      repository.saveAccounts(updated)
      statusFlow.value = "Added ${newAccount.institutionName}"
    }
  }

  fun updateAccount(
    accountId: String,
    institutionName: String,
    accountLabel: String,
    category: AccountCategory,
    balanceCents: Long,
  ) {
    viewModelScope.launch {
      val updated =
        accountsFlow.value.map { item ->
          if (item.id == accountId) {
            item.copy(
              institutionName = institutionName.trim().ifEmpty { item.institutionName },
              accountLabel = accountLabel.trim(),
              category = category,
              balanceCents = kotlin.math.abs(balanceCents),
              updatedAtEpochMs = System.currentTimeMillis(),
            )
          } else {
            item
          }
        }
      accountsFlow.value = updated
      repository.saveAccounts(updated)
      statusFlow.value = "Updated balance"
    }
  }

  fun deleteAccount(accountId: String) {
    viewModelScope.launch {
      val updated = accountsFlow.value.filterNot { it.id == accountId }
      accountsFlow.value = updated
      repository.saveAccounts(updated)
      statusFlow.value = "Account removed"
    }
  }

  fun onLocalFolderPicked(uri: Uri) {
    viewModelScope.launch {
      val folderName = repository.setLocalSyncFolder(uri)
      statusFlow.value = "Linked folder: $folderName"
    }
  }

  fun disconnectLocalFolder() {
    viewModelScope.launch {
      repository.clearLocalSyncFolder()
      statusFlow.value = "Local folder unlinked"
    }
  }

  fun pushLocalEncryptedYaml(passphrase: String) {
    if (passphrase.isBlank()) {
      errorFlow.value = "Enter an encryption passphrase first"
      return
    }
    viewModelScope.launch {
      syncingFlow.value = true
      clearMessages()
      repository.setPassphrase(passphrase)
      passphraseHintFlow.value = passphrase
      repository
        .pushToLocalFolder(accountsFlow.value, passphrase)
        .onSuccess { statusFlow.value = "Encrypted YAML exported to local folder" }
        .onFailure { err -> errorFlow.value = err.message ?: "Local export failed" }
      syncingFlow.value = false
    }
  }

  fun pullLocalEncryptedYaml(passphrase: String) {
    if (passphrase.isBlank()) {
      errorFlow.value = "Enter your decryption passphrase"
      return
    }
    viewModelScope.launch {
      syncingFlow.value = true
      clearMessages()
      repository.setPassphrase(passphrase)
      passphraseHintFlow.value = passphrase
      repository
        .pullFromLocalFolder(passphrase)
        .onSuccess { imported ->
          accountsFlow.value = imported
          statusFlow.value = "Imported ${imported.size} accounts from encrypted YAML"
        }
        .onFailure { err ->
          errorFlow.value = err.message ?: "Could not decrypt YAML (check passphrase)"
        }
      syncingFlow.value = false
    }
  }

  fun startDriveSync(action: PendingDriveAction, passphrase: String = "") {
    if (action != PendingDriveAction.CONNECT_ONLY && passphrase.isBlank()) {
      errorFlow.value = "Enter an encryption passphrase first"
      return
    }
    pendingDriveAction = action
    pendingDrivePassphrase = passphrase

    viewModelScope.launch {
      syncingFlow.value = true
      clearMessages()
      if (passphrase.isNotBlank()) {
        repository.setPassphrase(passphrase)
        passphraseHintFlow.value = passphrase
      }
      repository.driveSyncManager
        .requestAppDataAuthorization()
        .onSuccess { outcome ->
          when (outcome) {
            is GoogleDriveAppDataSyncManager.AuthOutcome.Token -> {
              executeDriveActionWithToken(outcome.accessToken)
            }
            is GoogleDriveAppDataSyncManager.AuthOutcome.NeedsResolution -> {
              syncingFlow.value = false
              resolutionFlow.value = outcome.result
            }
          }
        }
        .onFailure { err ->
          syncingFlow.value = false
          errorFlow.value =
            err.message ?: "Google Drive AppData authorization unavailable on this device"
        }
    }
  }

  fun onDriveAuthorizationIntentResult(data: Intent?) {
    viewModelScope.launch {
      syncingFlow.value = true
      repository.driveSyncManager
        .extractTokenFromIntent(data)
        .onSuccess { token -> executeDriveActionWithToken(token) }
        .onFailure { err ->
          syncingFlow.value = false
          errorFlow.value = err.message ?: "Drive authorization cancelled"
        }
    }
  }

  private suspend fun executeDriveActionWithToken(accessToken: String) {
    when (pendingDriveAction) {
      PendingDriveAction.CONNECT_ONLY -> {
        repository.markDriveAuthorized(true)
        statusFlow.value = "Connected to Google Drive AppData folder"
      }
      PendingDriveAction.PUSH -> {
        repository
          .pushToGoogleDrive(accessToken, accountsFlow.value, pendingDrivePassphrase)
          .onSuccess { statusFlow.value = "Encrypted YAML synced to Drive AppData" }
          .onFailure { err -> errorFlow.value = err.message ?: "Drive upload failed" }
      }
      PendingDriveAction.PULL -> {
        repository
          .pullFromGoogleDrive(accessToken, pendingDrivePassphrase)
          .onSuccess { imported ->
            accountsFlow.value = imported
            statusFlow.value = "Restored ${imported.size} accounts from Drive AppData"
          }
          .onFailure { err ->
            errorFlow.value = err.message ?: "Drive restore failed (check passphrase)"
          }
      }
    }
    syncingFlow.value = false
  }
}
