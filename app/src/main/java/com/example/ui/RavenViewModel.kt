package com.example.ui

import android.app.Application
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.AccountEditLogic
import com.example.core.OrganizationLogic
import com.example.core.PendingDriveAction
import com.example.core.SettingsOrganization
import com.example.core.SyncCoordinator
import com.example.core.SyncWorkflowOutcome
import com.example.data.model.AccountCategory
import com.example.data.model.AccountItem
import com.example.data.model.CategoryGroup
import com.example.data.model.DashboardSection
import com.example.data.model.InstitutionDestination
import com.example.data.model.InstitutionItem
import com.example.data.model.LinkedConnection
import com.example.data.model.ReminderFrequency
import com.example.data.model.SyncMetadata
import com.example.data.model.computeNetBalanceCents
import com.example.data.model.computeTotalAssetsCents
import com.example.data.model.computeTotalDebtsCents
import com.example.data.model.groupAccountsByCategory
import com.example.data.model.visibleOnly
import com.example.data.manual.CustomAccountDraft
import com.example.data.manual.ExperianAccountDraft
import com.example.data.repository.RavenRepository
import com.example.data.sync.GoogleDriveAppDataSyncManager
import com.example.data.sync.PlaidProductFocus
import com.example.reminders.PaymentReminders
import com.example.ui.browser.openUrlInChromeBottomSheet
import com.example.ui.components.AppInfo
import com.example.ui.components.getInstalledLauncherApps
import com.example.ui.components.inferAppForInstitution
import com.example.ui.components.launchApp
import com.google.android.gms.auth.api.identity.AuthorizationResult
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

data class RavenUiState(
  val isLoading: Boolean = true,
  val accounts: List<AccountItem> = emptyList(),
  val institutions: List<InstitutionItem> = emptyList(),
  val connections: List<LinkedConnection> = emptyList(),
  val categoryGroups: List<CategoryGroup> = emptyList(),
  val selectedSection: DashboardSection = DashboardSection.BANKING,
  val totalAssetsCents: Long = 0L,
  val totalDebtsCents: Long = 0L,
  val netBalanceCents: Long = 0L,
  val syncMetadata: SyncMetadata = SyncMetadata(),
  val isSyncing: Boolean = false,
  val isRefreshingBalances: Boolean = false,
  val isPlaidConfigured: Boolean = false,
  val statusMessage: String? = null,
  val errorMessage: String? = null,
  val pendingDriveResolution: AuthorizationResult? = null,
  val pendingPlaidLinkToken: String? = null,
  val savedPassphraseHint: String = "",
  val linkedApps: Map<String, String> = emptyMap(),
)

class RavenViewModel(application: Application) : AndroidViewModel(application) {

  private val repository = RavenRepository(application.applicationContext)
  private val syncCoordinator = SyncCoordinator(repository)
  private val accountWriteMutex = Mutex()

  private val accountsFlow = MutableStateFlow<List<AccountItem>>(emptyList())
  private val institutionsFlow = MutableStateFlow<List<InstitutionItem>>(emptyList())
  private val connectionsFlow = MutableStateFlow<List<LinkedConnection>>(emptyList())
  private val loadingFlow = MutableStateFlow(true)
  private val syncingFlow = MutableStateFlow(false)
  private val refreshingFlow = MutableStateFlow(false)
  private val statusFlow = MutableStateFlow<String?>(null)
  private val errorFlow = MutableStateFlow<String?>(null)
  private val resolutionFlow = MutableStateFlow<AuthorizationResult?>(null)
  private val plaidLinkTokenFlow = MutableStateFlow<String?>(null)
  private val passphraseHintFlow = MutableStateFlow("")
  private val selectedSectionFlow = MutableStateFlow(DashboardSection.BANKING)

  private var pendingDriveAction: PendingDriveAction = PendingDriveAction.CONNECT_ONLY
  private var pendingDrivePassphrase: String = ""

  val uiState: StateFlow<RavenUiState> =
    combine(
        loadingFlow,
        accountsFlow,
        institutionsFlow,
        connectionsFlow,
        repository.syncMetadataFlow,
        syncingFlow,
        refreshingFlow,
        statusFlow,
        errorFlow,
        resolutionFlow,
        plaidLinkTokenFlow,
        passphraseHintFlow,
        selectedSectionFlow,
      ) { values ->
        val loading = values[0] as Boolean
        @Suppress("UNCHECKED_CAST")
        val accounts = values[1] as List<AccountItem>
        @Suppress("UNCHECKED_CAST")
        val institutions = values[2] as List<InstitutionItem>
        @Suppress("UNCHECKED_CAST")
        val connections = values[3] as List<LinkedConnection>
        val syncMeta = values[4] as SyncMetadata
        val syncing = values[5] as Boolean
        val refreshing = values[6] as Boolean
        val status = values[7] as String?
        val error = values[8] as String?
        val resolution = values[9] as AuthorizationResult?
        val plaidToken = values[10] as String?
        val passphrase = values[11] as String
        val selectedSection = values[12] as DashboardSection
        val linkedApps =
          institutions.flatMap { institution ->
            val packageName =
              (institution.destination as? InstitutionDestination.App)?.packageName
                ?: return@flatMap emptyList()
            accounts.filter { it.institutionId == institution.id }.map { it.id to packageName }
          }.toMap()

        val visibleAccounts = accounts.visibleOnly()

        RavenUiState(
          isLoading = loading,
          accounts = accounts,
          institutions = institutions,
          connections = connections,
          categoryGroups = groupAccountsByCategory(visibleAccounts),
          selectedSection = selectedSection,
          totalAssetsCents = computeTotalAssetsCents(visibleAccounts),
          totalDebtsCents = computeTotalDebtsCents(visibleAccounts),
          netBalanceCents = computeNetBalanceCents(visibleAccounts),
          syncMetadata = syncMeta,
          isSyncing = syncing,
          isRefreshingBalances = refreshing,
          isPlaidConfigured = repository.plaidClient.isConfigured(),
          statusMessage = status,
          errorMessage = error,
          pendingDriveResolution = resolution,
          pendingPlaidLinkToken = plaidToken,
          savedPassphraseHint = passphrase,
          linkedApps = linkedApps,
        )
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = RavenUiState(),
      )

  init {
    viewModelScope.launch {
      val payload = repository.loadPayload()
      val savedPass = repository.getSavedPassphrase().orEmpty()
      repository.migrateLinkedAppsToAccounts(payload.accounts)
      accountsFlow.value = payload.accounts
      val legacyLinks = repository.linkedAppsFlow.first()
      institutionsFlow.value =
        payload.institutions.map { institution ->
          if (institution.destination != InstitutionDestination.None) return@map institution
          val packageName =
            legacyLinks[institution.id]
              ?: payload.linkedApps[institution.id]
              ?: payload.accounts
                .filter { it.institutionId == institution.id }
                .firstNotNullOfOrNull { legacyLinks[it.id] }
              ?: payload.accounts
                .filter { it.institutionId == institution.id }
                .firstNotNullOfOrNull { payload.linkedApps[it.id] }
          if (packageName.isNullOrBlank()) institution
          else institution.copy(destination = InstitutionDestination.App(packageName))
        }
      connectionsFlow.value = payload.connections
      if (payload.wasLegacySchema || institutionsFlow.value != payload.institutions) {
        repository.savePayload(payload.accounts, payload.connections, institutionsFlow.value)
      }
      repository.saveLinkedApps(emptyMap())
      passphraseHintFlow.value = savedPass
      loadingFlow.value = false
      PaymentReminders.syncAll(getApplication(), payload.accounts, institutionsFlow.value)
    }
  }

  fun selectSection(section: DashboardSection) {
    selectedSectionFlow.value = section
  }

  fun clearMessages() {
    statusFlow.value = null
    errorFlow.value = null
  }

  fun consumeDriveResolution() {
    resolutionFlow.value = null
  }

  fun consumePlaidLinkToken() {
    plaidLinkTokenFlow.value = null
  }

  fun handleInstitutionClick(
    context: Context,
    accountIds: List<String>,
    institutionName: String,
    domain: String?,
    onShowAppPicker: (List<AppInfo>) -> Unit,
  ) {
    viewModelScope.launch {
      val institutionId = accountsFlow.value.firstOrNull { it.id in accountIds }?.institutionId ?: return@launch
      val currentInstitution = institutionsFlow.value.firstOrNull { it.id == institutionId }
      when (val destination = currentInstitution?.destination) {
        is InstitutionDestination.App -> {
          if (launchApp(context, destination.packageName)) return@launch
          statusFlow.value = "The app linked to $institutionName isn't available anymore. Pick another."
        }
        InstitutionDestination.None, null -> {
          val inferred =
            withContext(Dispatchers.Default) {
              inferAppForInstitution(context, institutionName, domain)
            }
          if (inferred != null) {
            saveInstitutionDestination(institutionId, InstitutionDestination.App(inferred))
            if (launchApp(context, inferred)) return@launch
          }
        }
        is InstitutionDestination.Website -> {
          if (openUrlInChromeBottomSheet(context, destination.url)) return@launch
          errorFlow.value = "Unable to open website in Chrome"
          return@launch
        }
      }
      onShowAppPicker(withContext(Dispatchers.Default) { getInstalledLauncherApps(context) })
    }
  }

  fun loadInstalledApps(context: Context, onLoaded: (List<AppInfo>) -> Unit) {
    viewModelScope.launch {
      onLoaded(withContext(Dispatchers.Default) { getInstalledLauncherApps(context) })
    }
  }

  fun linkAppToAccounts(
    accountIds: List<String>,
    packageName: String,
    context: Context,
    launch: Boolean = true,
  ) {
    viewModelScope.launch {
      val institutionId = accountsFlow.value.firstOrNull { it.id in accountIds }?.institutionId ?: return@launch
      saveInstitutionDestination(institutionId, InstitutionDestination.App(packageName))
      if (launch) launchApp(context, packageName)
    }
  }

  fun clearLinkedApps(accountIds: List<String>) {
    viewModelScope.launch {
      val institutionId = accountsFlow.value.firstOrNull { it.id in accountIds }?.institutionId ?: return@launch
      saveInstitutionDestination(institutionId, InstitutionDestination.None)
    }
  }

  private suspend fun saveInstitutionDestination(
    institutionId: String,
    destination: InstitutionDestination,
  ) {
    accountWriteMutex.withLock {
      val updated =
        institutionsFlow.value.map { institution ->
          if (institution.id == institutionId) institution.copy(destination = destination) else institution
        }
      institutionsFlow.value = updated
      repository.savePayload(accountsFlow.value, connectionsFlow.value, updated)
    }
  }

  fun setInstitutionDestination(
    institutionId: String,
    destination: InstitutionDestination,
  ) {
    viewModelScope.launch {
      saveInstitutionDestination(institutionId, destination)
    }
  }

  fun updateInstitutionImage(
    institutionId: String,
    newImageUri: Uri?,
    clearUploadedImage: Boolean,
  ) {
    if (newImageUri == null && !clearUploadedImage) return
    viewModelScope.launch {
      accountWriteMutex.withLock {
        val assetSaveResult = newImageUri?.let { uri -> repository.savePickedAsset(uri) }
        val uploadedAsset = assetSaveResult?.getOrNull()
        if (newImageUri != null && uploadedAsset == null) {
          statusFlow.value =
            assetSaveResult?.exceptionOrNull()?.message ?: "Unable to save institution image"
          return@withLock
        }
        val nextAsset = if (clearUploadedImage) null else uploadedAsset
        val updatedInstitutions =
          institutionsFlow.value.map { institution ->
            if (institution.id == institutionId) {
              institution.copy(logoAssetName = nextAsset)
            } else {
              institution
            }
          }
        institutionsFlow.value = updatedInstitutions
        repository.savePayload(accountsFlow.value, connectionsFlow.value, updatedInstitutions)
        statusFlow.value =
          if (clearUploadedImage) "Removed custom image" else "Updated institution image"
      }
    }
  }


  fun addExperianAccounts(drafts: List<ExperianAccountDraft>) {
    val validDrafts = drafts.filter { it.institutionName.isNotBlank() && it.balanceCents >= 0L }
    if (validDrafts.isEmpty()) return
    viewModelScope.launch {
      syncingFlow.value = true
      clearMessages()
      try {
        accountWriteMutex.withLock {
          val nowEpochMs = System.currentTimeMillis()
          val imported =
            validDrafts.map { draft ->
              AccountEditLogic.createExperianAccount(
                draft = draft,
                nowEpochMs = nowEpochMs,
              )
            }
          applyOutcome(
            syncCoordinator.syncExperianReportAccounts(
              currentAccounts = accountsFlow.value,
              currentConnections = connectionsFlow.value,
              currentInstitutions = institutionsFlow.value,
              importedAccounts = imported,
            )
          )
        }
      } finally {
        syncingFlow.value = false
      }
    }
  }

  fun saveCustomScrapedAccounts(
    institutionIdOverride: String? = null,
    institutionName: String,
    websiteUrl: String,
    pickedImageUri: Uri? = null,
    drafts: List<CustomAccountDraft>,
  ) {
    val validDrafts = drafts.filter { it.accountLabel.isNotBlank() && it.balanceCents >= 0L }
    if (validDrafts.isEmpty()) return
    viewModelScope.launch {
      syncingFlow.value = true
      clearMessages()
      try {
        accountWriteMutex.withLock {
          applyOutcome(
            syncCoordinator.syncCustomScrapedAccounts(
              currentAccounts = accountsFlow.value,
              currentConnections = connectionsFlow.value,
              currentInstitutions = institutionsFlow.value,
              institutionIdOverride = institutionIdOverride,
              institutionName = institutionName,
              websiteUrl = websiteUrl,
              pickedImageUri = pickedImageUri,
              drafts = validDrafts,
            )
          )
        }
      } finally {
        syncingFlow.value = false
      }
    }
  }

  fun updateAccount(
    accountId: String,
    institutionName: String,
    accountLabel: String,
    category: AccountCategory,
  ) {
    viewModelScope.launch {
      accountWriteMutex.withLock {
        val updated =
          AccountEditLogic.updateAccountDetails(
            accounts = accountsFlow.value,
            accountId = accountId,
            accountLabel = accountLabel,
            category = category,
          )
        val updatedInstitutions =
          institutionsFlow.value.map { institution ->
            if (institution.id == accountsFlow.value.firstOrNull { it.id == accountId }?.institutionId) {
              institution.copy(name = institutionName.trim().ifBlank { institution.name })
            } else {
              institution
            }
          }
        accountsFlow.value = updated
        institutionsFlow.value = updatedInstitutions
        repository.savePayload(updated, connectionsFlow.value, updatedInstitutions)
        statusFlow.value = "Updated account"
      }
    }
  }

  fun setAccountHidden(accountId: String, hidden: Boolean) {
    viewModelScope.launch {
      accountWriteMutex.withLock {
        val updated =
          accountsFlow.value.map { item ->
            if (item.id == accountId) item.copy(isHidden = hidden) else item
          }
        accountsFlow.value = updated
        repository.savePayload(updated, connectionsFlow.value, institutionsFlow.value)
        statusFlow.value = if (hidden) "Account hidden from overview" else "Account shown on overview"
      }
    }
  }

  fun removeOrganization(
    connectionId: String?,
    institutionId: String,
    institutionName: String,
  ) {
    viewModelScope.launch {
      val result =
        OrganizationLogic.removeOrganization(
          accounts = accountsFlow.value,
          institutions = institutionsFlow.value,
          connections = connectionsFlow.value,
          connectionId = connectionId,
          institutionId = institutionId,
          institutionName = institutionName,
        )
      result.removedAccountIds.forEach { PaymentReminders.cancel(getApplication(), it) }
      accountsFlow.value = result.remainingAccounts
      connectionsFlow.value = result.remainingConnections
      institutionsFlow.value = result.remainingInstitutions
      repository.savePayload(result.remainingAccounts, result.remainingConnections, result.remainingInstitutions)
      statusFlow.value = "Removed $institutionName"
    }
  }

  fun renameOrganization(
    connectionId: String?,
    institutionId: String,
    oldInstitutionName: String,
    newInstitutionName: String,
  ) {
    val trimmed = newInstitutionName.trim()
    if (trimmed.isEmpty()) return
    viewModelScope.launch {
      accountWriteMutex.withLock {
        val result =
          OrganizationLogic.renameOrganization(
            accounts = accountsFlow.value,
            connections = connectionsFlow.value,
            institutions = institutionsFlow.value,
            connectionId = connectionId,
            institutionId = institutionId,
            oldInstitutionName = oldInstitutionName,
            newInstitutionName = trimmed,
          )
        accountsFlow.value = result.updatedAccounts
        connectionsFlow.value = result.updatedConnections
        institutionsFlow.value = result.updatedInstitutions
        repository.savePayload(result.updatedAccounts, result.updatedConnections, result.updatedInstitutions)
        statusFlow.value = "Renamed to $trimmed"
      }
    }
  }

  fun updateInstitutionConfiguration(
    organization: SettingsOrganization,
    institutionName: String,
    newImageUri: Uri?,
    clearUploadedImage: Boolean,
    destination: InstitutionDestination,
  ) {
    val trimmedName = institutionName.trim()
    if (trimmedName.isEmpty()) return
    viewModelScope.launch {
      accountWriteMutex.withLock {
        val assetSaveResult = newImageUri?.let { uri -> repository.savePickedAsset(uri) }
        val uploadedAsset = assetSaveResult?.getOrNull()
        if (newImageUri != null && uploadedAsset == null) {
          statusFlow.value = assetSaveResult?.exceptionOrNull()?.message ?: "Unable to save institution image"
          return@withLock
        }
        val updateLogo = uploadedAsset != null || clearUploadedImage
        val result =
          OrganizationLogic.updateInstitutionConfiguration(
            accounts = accountsFlow.value,
            connections = connectionsFlow.value,
            institutions = institutionsFlow.value,
            organization = organization,
            newInstitutionName = trimmedName,
            newLogoAssetName = uploadedAsset,
            updateLogo = updateLogo,
            destination = destination,
          )
        institutionsFlow.value = result.updatedInstitutions
        connectionsFlow.value = result.updatedConnections
        repository.savePayload(result.updatedAccounts, result.updatedConnections, result.updatedInstitutions)
        statusFlow.value = "Updated $trimmedName"
      }
    }
  }


  fun updateAccountReminder(
    accountId: String,
    reminderDate: LocalDate?,
    reminderFrequency: ReminderFrequency?,
  ) {
    viewModelScope.launch {
      accountWriteMutex.withLock {
        val effectiveFrequency =
          if (reminderDate != null) reminderFrequency ?: ReminderFrequency.MONTHLY else null

        val account = accountsFlow.value.firstOrNull { it.id == accountId } ?: return@withLock
        val updated =
          accountsFlow.value.map { item ->
            if (item.id == accountId) {
              item.copy(
                paymentDayOfMonth =
                  reminderDate?.dayOfMonth?.takeIf { effectiveFrequency == ReminderFrequency.MONTHLY },
                reminderAnchorDate = reminderDate?.toString(),
                reminderFrequency = effectiveFrequency,
              )
            } else {
              item
            }
          }
        accountsFlow.value = updated
        repository.savePayload(updated, connectionsFlow.value, institutionsFlow.value)
        val changed = updated.first { it.id == accountId }
        val institutionName = institutionsFlow.value.firstOrNull { it.id == changed.institutionId }?.name ?: "Account"
        PaymentReminders.schedule(getApplication(), changed, institutionName)
      }
    }
  }


  fun launchPlaidLink(focus: PlaidProductFocus) {
    viewModelScope.launch {
      syncingFlow.value = true
      clearMessages()
      syncCoordinator
        .createPlaidLinkToken(focus)
        .onSuccess { plaidLinkTokenFlow.value = it }
        .onFailure { errorFlow.value = it.message ?: "Unable to initialize Plaid Link" }
      syncingFlow.value = false
    }
  }

  fun onPlaidLinkSuccess(
    publicToken: String,
    institutionId: String?,
    institutionName: String?,
  ) {
    viewModelScope.launch {
      syncingFlow.value = true
      clearMessages()
      applyOutcome(
        syncCoordinator.completePlaidLink(
          publicToken = publicToken,
          institutionId = institutionId,
          institutionName = institutionName,
          currentAccounts = accountsFlow.value,
          currentConnections = connectionsFlow.value,
          currentInstitutions = institutionsFlow.value,
        )
      )
      syncingFlow.value = false
    }
  }

  fun onPlaidLinkExit(errorMessage: String?) {
    if (!errorMessage.isNullOrBlank()) {
      errorFlow.value = errorMessage
    }
  }

  fun connectSimpleFin(setupToken: String) {
    if (setupToken.isBlank()) {
      errorFlow.value = "Paste your SimpleFIN Setup Token"
      return
    }
    viewModelScope.launch {
      syncingFlow.value = true
      clearMessages()
      applyOutcome(
        syncCoordinator.connectSimpleFin(
          setupToken = setupToken,
          currentAccounts = accountsFlow.value,
          currentConnections = connectionsFlow.value,
          currentInstitutions = institutionsFlow.value,
        )
      )
      syncingFlow.value = false
    }
  }

  fun refreshLiveBalances() {
    if (refreshingFlow.value || syncingFlow.value) return
    viewModelScope.launch {
      refreshingFlow.value = true
      clearMessages()
      try {
        applyOutcome(
          syncCoordinator.syncFinancialThenDevices(
            initialAccounts = accountsFlow.value,
            initialConnections = connectionsFlow.value,
            initialInstitutions = institutionsFlow.value,
          )
        )
      } finally {
        refreshingFlow.value = false
      }
    }
  }

  fun setupCrossDeviceSync(passphrase: String) {
    if (passphrase.isBlank()) {
      errorFlow.value = "Enter an encryption passphrase"
      return
    }
    viewModelScope.launch {
      syncingFlow.value = true
      clearMessages()
      repository.setPassphrase(passphrase)
      passphraseHintFlow.value = passphrase

      val syncMeta = repository.syncMetadataFlow.first()
      when {
        syncMeta.localFolderUri != null -> {
          val isFresh =
            accountsFlow.value.isEmpty() && connectionsFlow.value.isEmpty() && institutionsFlow.value.isEmpty()
          if (isFresh) {
            val restored = repository.pullFromLocalFolder(passphrase)
            if (restored.isSuccess) {
              val payload = restored.getOrThrow()
              accountsFlow.value = payload.accounts
              institutionsFlow.value = payload.institutions
              connectionsFlow.value = payload.connections
              PaymentReminders.syncAll(getApplication(), payload.accounts, payload.institutions)
              statusFlow.value = "Restored ${payload.accounts.size} accounts"
              syncingFlow.value = false
              return@launch
            }
          }
          repository
            .pushToLocalFolder(
              accountsFlow.value,
              connectionsFlow.value,
              passphrase,
              institutions = institutionsFlow.value,
            )
            .onSuccess { statusFlow.value = "Sync configured" }
            .onFailure { err -> errorFlow.value = err.message ?: "Sync setup failed" }
        }
        syncMeta.driveAuthorized -> {
          syncingFlow.value = false
          startDriveSync(PendingDriveAction.SYNC_AUTO, passphrase)
          return@launch
        }
        else -> statusFlow.value = "Sync passphrase saved"
      }
      syncingFlow.value = false
    }
  }

  fun onLocalFolderPicked(uri: Uri) {
    viewModelScope.launch {
      syncingFlow.value = true
      applyOutcome(
        syncCoordinator.linkAndSyncLocalFolder(
          uri = uri,
          currentAccounts = accountsFlow.value,
          currentConnections = connectionsFlow.value,
          currentInstitutions = institutionsFlow.value,
        )
      )
      syncingFlow.value = false
    }
  }

  fun disconnectLocalFolder() {
    viewModelScope.launch {
      repository.clearLocalSyncFolder()
      statusFlow.value = "Local folder disconnected"
    }
  }

  fun disconnectGoogleDrive() {
    viewModelScope.launch {
      repository.clearDriveSync()
      resolutionFlow.value = null
      statusFlow.value = "Google Drive disconnected"
    }
  }

  fun startDriveSync(action: PendingDriveAction, passphrase: String = "") {
    if (action != PendingDriveAction.CONNECT_ONLY &&
      action != PendingDriveAction.SYNC_AUTO &&
      passphrase.isBlank()
    ) {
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
              applyOutcome(
                syncCoordinator.executeDriveAction(
                  accessToken = outcome.accessToken,
                  action = pendingDriveAction,
                  passphrase = pendingDrivePassphrase,
                  currentAccounts = accountsFlow.value,
                  currentConnections = connectionsFlow.value,
                  currentInstitutions = institutionsFlow.value,
                )
              )
              syncingFlow.value = false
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
        .onSuccess { token ->
          applyOutcome(
            syncCoordinator.executeDriveAction(
              accessToken = token,
              action = pendingDriveAction,
              passphrase = pendingDrivePassphrase,
              currentAccounts = accountsFlow.value,
              currentConnections = connectionsFlow.value,
              currentInstitutions = institutionsFlow.value,
            )
          )
        }
        .onFailure { err ->
          errorFlow.value = err.message ?: "Drive authorization cancelled"
        }
      syncingFlow.value = false
    }
  }

  private fun applyOutcome(outcome: SyncWorkflowOutcome) {
    when (outcome) {
      is SyncWorkflowOutcome.Updated -> {
        accountsFlow.value = outcome.accounts
        outcome.institutions?.let { institutionsFlow.value = it }
        connectionsFlow.value = outcome.connections
        if (outcome.shouldSyncReminders) {
          PaymentReminders.syncAll(getApplication(), outcome.accounts, institutionsFlow.value)
        }
        statusFlow.value = outcome.statusMessage
      }
      is SyncWorkflowOutcome.NeedsDriveResolution -> {
        outcome.partialInstitutions?.let { institutionsFlow.value = it }
        outcome.partialAccounts?.let {
          accountsFlow.value = it
          PaymentReminders.syncAll(getApplication(), it, institutionsFlow.value)
        }
        outcome.partialConnections?.let { connectionsFlow.value = it }
        pendingDriveAction = outcome.action
        pendingDrivePassphrase = outcome.passphrase
        resolutionFlow.value = outcome.resolution
      }
      is SyncWorkflowOutcome.Error -> {
        outcome.institutions?.let { institutionsFlow.value = it }
        outcome.accounts?.let {
          accountsFlow.value = it
          PaymentReminders.syncAll(getApplication(), it, institutionsFlow.value)
        }
        outcome.connections?.let { connectionsFlow.value = it }
        errorFlow.value = outcome.message
      }
    }
  }
}
