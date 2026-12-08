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
import com.example.data.model.InstitutionCatalog
import com.example.data.model.LinkedConnection
import com.example.data.model.ReminderFrequency
import com.example.data.model.SyncMetadata
import com.example.data.model.computeNetBalanceCents
import com.example.data.model.computeTotalAssetsCents
import com.example.data.model.computeTotalDebtsCents
import com.example.data.model.groupAccountsByCategory
import com.example.data.model.institutionIconUrl
import com.example.data.model.visibleOnly
import com.example.data.manual.ExperianAccountDraft
import com.example.data.repository.RavenRepository
import com.example.data.sync.GoogleDriveAppDataSyncManager
import com.example.data.sync.PlaidProductFocus
import com.example.reminders.PaymentReminders
import com.example.ui.browser.ManualCapture
import com.example.ui.components.AppInfo
import com.example.ui.components.NO_LINKED_APP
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

/** Request to show the manual-account browser. [accountId] null = set up a new manual account. */
data class ManualBrowserRequest(val accountId: String?)

class RavenViewModel(application: Application) : AndroidViewModel(application) {

  private val repository = RavenRepository(application.applicationContext)
  private val syncCoordinator = SyncCoordinator(repository)
  private val accountWriteMutex = Mutex()

  private val accountsFlow = MutableStateFlow<List<AccountItem>>(emptyList())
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
  private val manualBrowserFlow = MutableStateFlow<ManualBrowserRequest?>(null)

  val manualBrowserRequest: StateFlow<ManualBrowserRequest?> = manualBrowserFlow

  private var pendingDriveAction: PendingDriveAction = PendingDriveAction.CONNECT_ONLY
  private var pendingDrivePassphrase: String = ""

  val uiState: StateFlow<RavenUiState> =
    combine(
        loadingFlow,
        accountsFlow,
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
        repository.linkedAppsFlow,
      ) { values ->
        val loading = values[0] as Boolean
        @Suppress("UNCHECKED_CAST")
        val accounts = values[1] as List<AccountItem>
        @Suppress("UNCHECKED_CAST")
        val connections = values[2] as List<LinkedConnection>
        val syncMeta = values[3] as SyncMetadata
        val syncing = values[4] as Boolean
        val refreshing = values[5] as Boolean
        val status = values[6] as String?
        val error = values[7] as String?
        val resolution = values[8] as AuthorizationResult?
        val plaidToken = values[9] as String?
        val passphrase = values[10] as String
        val selectedSection = values[11] as DashboardSection
        @Suppress("UNCHECKED_CAST")
        val linkedApps = values[12] as Map<String, String>

        val visibleAccounts = accounts.visibleOnly()

        RavenUiState(
          isLoading = loading,
          accounts = accounts,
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
      connectionsFlow.value = payload.connections
      passphraseHintFlow.value = savedPass
      loadingFlow.value = false
      PaymentReminders.syncAll(getApplication(), payload.accounts)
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

  fun openManualBrowser(accountId: String?) {
    manualBrowserFlow.value = ManualBrowserRequest(accountId)
  }

  fun closeManualBrowser() {
    manualBrowserFlow.value = null
  }

  fun handleInstitutionClick(
    context: Context,
    accountIds: List<String>,
    institutionName: String,
    domain: String?,
    onShowAppPicker: (List<AppInfo>) -> Unit,
  ) {
    viewModelScope.launch {
      val links = uiState.value.linkedApps
      val linked = accountIds.mapNotNull { links[it]?.takeIf { pkg -> pkg.isNotBlank() } }.distinct()
      val allCleared = accountIds.all { links[it] == NO_LINKED_APP }
      when {
        linked.isNotEmpty() -> {
          if (linked.any { launchApp(context, it) }) return@launch
          statusFlow.value = "The app linked to $institutionName isn't available anymore. Pick another."
        }
        allCleared -> Unit
        else -> {
          val inferred =
            withContext(Dispatchers.Default) {
              inferAppForInstitution(context, institutionName, domain)
            }
          if (inferred != null) {
            val unset = accountIds.filter { links[it] == null }
            repository.saveLinkedApps(links + unset.associateWith { inferred })
            if (launchApp(context, inferred)) return@launch
          }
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
      repository.saveLinkedApps(
        uiState.value.linkedApps + accountIds.associateWith { packageName }
      )
      if (launch) launchApp(context, packageName)
    }
  }

  fun clearLinkedApps(accountIds: List<String>) {
    viewModelScope.launch {
      repository.saveLinkedApps(
        uiState.value.linkedApps + accountIds.associateWith { NO_LINKED_APP }
      )
    }
  }

  fun addManualAccount(
    title: String,
    accountLabel: String,
    category: AccountCategory,
    imageUri: Uri? = null,
    websiteUrl: String? = null,
    reminderDate: LocalDate? = null,
    reminderFrequency: ReminderFrequency? = null,
  ) {
    viewModelScope.launch {
      val assetSaveResult = imageUri?.let { uri -> repository.savePickedAsset(uri) }
      val savedAssetName = assetSaveResult?.getOrNull()
      if (imageUri != null && savedAssetName == null) {
        statusFlow.value = assetSaveResult?.exceptionOrNull()?.message ?: "Unable to save institution image"
        return@launch
      }
      val newAccount =
        AccountEditLogic.createManualAccount(
          title = title,
          category = category,
          accountLabel = accountLabel,
          logoAssetName = savedAssetName,
          websiteUrl = websiteUrl,
          reminderDate = reminderDate,
          reminderFrequency = reminderFrequency,
        )
      val updated = accountsFlow.value + newAccount
      accountsFlow.value = updated
      repository.savePayload(updated, connectionsFlow.value)
      PaymentReminders.schedule(getApplication(), newAccount)
      statusFlow.value = "Added ${newAccount.institutionName}. Sign in to read the balance."
      manualBrowserFlow.value = ManualBrowserRequest(newAccount.id)
    }
  }

  fun addExperianAccounts(
    drafts: List<ExperianAccountDraft>,
    reminderDate: LocalDate?,
    reminderFrequency: ReminderFrequency?,
  ) {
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
                reminderDate = reminderDate,
                reminderFrequency = reminderFrequency,
                nowEpochMs = nowEpochMs,
              )
            }
          applyOutcome(
            syncCoordinator.syncExperianReportAccounts(
              currentAccounts = accountsFlow.value,
              currentConnections = connectionsFlow.value,
              importedAccounts = imported,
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
    balanceCents: Long,
  ) {
    viewModelScope.launch {
      accountWriteMutex.withLock {
        val updated =
          AccountEditLogic.updateAccountDetails(
            accounts = accountsFlow.value,
            accountId = accountId,
            institutionName = institutionName,
            accountLabel = accountLabel,
            category = category,
            balanceCents = balanceCents,
          )
        accountsFlow.value = updated
        repository.savePayload(updated, connectionsFlow.value)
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
        repository.savePayload(updated, connectionsFlow.value)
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
          connections = connectionsFlow.value,
          connectionId = connectionId,
          institutionId = institutionId,
          institutionName = institutionName,
        )
      result.removedAccountIds.forEach { PaymentReminders.cancel(getApplication(), it) }
      val currentLinks = uiState.value.linkedApps
      val updatedLinks = currentLinks.filterKeys { it !in result.removedAccountIds }
      if (updatedLinks != currentLinks) {
        repository.saveLinkedApps(updatedLinks)
      }
      accountsFlow.value = result.remainingAccounts
      connectionsFlow.value = result.remainingConnections
      repository.savePayload(result.remainingAccounts, result.remainingConnections)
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
      val result =
        OrganizationLogic.renameOrganization(
          accounts = accountsFlow.value,
          connections = connectionsFlow.value,
          connectionId = connectionId,
          institutionId = institutionId,
          oldInstitutionName = oldInstitutionName,
          newInstitutionName = trimmed,
        )
      accountsFlow.value = result.updatedAccounts
      connectionsFlow.value = result.updatedConnections
      repository.savePayload(result.updatedAccounts, result.updatedConnections)
      statusFlow.value = "Renamed to $trimmed"
    }
  }

  fun updateInstitutionConfiguration(
    organization: SettingsOrganization,
    institutionName: String,
    newImageUri: Uri?,
    clearUploadedImage: Boolean,
    websiteUrl: String?,
    updateWebsite: Boolean,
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
            organization = organization,
            newInstitutionName = trimmedName,
            newLogoAssetName = uploadedAsset,
            updateLogo = updateLogo,
            updateWebsite = updateWebsite,
            websiteUrl = websiteUrl,
          )
        accountsFlow.value = result.updatedAccounts
        connectionsFlow.value = result.updatedConnections
        repository.savePayload(result.updatedAccounts, result.updatedConnections)
        statusFlow.value = "Updated $trimmedName"
      }
    }
  }

  fun saveManualCapture(capture: ManualCapture) {
    viewModelScope.launch {
      accountWriteMutex.withLock {
        val updated = AccountEditLogic.applyManualCapture(accountsFlow.value, capture)
        accountsFlow.value = updated
        repository.savePayload(updated, connectionsFlow.value)
        statusFlow.value = "Balance saved"
      }
    }
  }

  fun applyDetectedBalance(accountId: String, cents: Long) {
    val newCents = kotlin.math.abs(cents)
    viewModelScope.launch {
      accountWriteMutex.withLock {
        val current = accountsFlow.value.firstOrNull { it.id == accountId } ?: return@withLock
        val updated =
          accountsFlow.value.map { item ->
            if (item.id == accountId) {
              item.copy(balanceCents = newCents, updatedAtEpochMs = System.currentTimeMillis())
            } else {
              item
            }
          }
        accountsFlow.value = updated
        repository.savePayload(updated, connectionsFlow.value)
        if (current.balanceCents != newCents) statusFlow.value = "Balance updated"
      }
    }
  }

  fun updateManualAccountSettings(
    accountId: String,
    websiteUrl: String?,
    reminderDate: LocalDate?,
    reminderFrequency: ReminderFrequency?,
    resetBalanceLocation: Boolean = false,
    newImageUri: Uri? = null,
    clearUploadedImage: Boolean = false,
  ) {
    viewModelScope.launch {
      accountWriteMutex.withLock {
        val uploadedAsset =
          newImageUri?.let { uri -> repository.savePickedAsset(uri).getOrNull() }
        val cleanWebsite = websiteUrl?.trim()?.takeIf { it.isNotEmpty() }
        val effectiveFrequency =
          if (reminderDate != null) reminderFrequency ?: ReminderFrequency.MONTHLY else null

        var changed: AccountItem? = null
        val updated =
          accountsFlow.value.map { item ->
            if (item.id == accountId) {
              val nextAssetName =
                when {
                  uploadedAsset != null -> uploadedAsset
                  clearUploadedImage -> null
                  else -> item.logoAssetName
                }
              val nextLogoUrl =
                when {
                  uploadedAsset != null -> null
                  clearUploadedImage -> institutionIconUrl(cleanWebsite)
                  else -> item.logoUrl
                }
              item
                .copy(
                  manualSourceUrl = cleanWebsite,
                  logoAssetName = nextAssetName,
                  logoUrl = nextLogoUrl,
                  paymentDayOfMonth =
                    reminderDate?.dayOfMonth?.takeIf { effectiveFrequency == ReminderFrequency.MONTHLY },
                  reminderAnchorDate = reminderDate?.toString(),
                  reminderFrequency = effectiveFrequency,
                  balanceLocator = if (resetBalanceLocation) null else item.balanceLocator,
                )
                .also { changed = it }
            } else {
              item
            }
          }
        accountsFlow.value = updated
        repository.savePayload(updated, connectionsFlow.value)
        changed?.let { PaymentReminders.schedule(getApplication(), it) }
      }
    }
  }

  fun customizeManualAccount(
    accountId: String,
    orgAccountIds: List<String>,
    title: String,
    category: AccountCategory,
    newImageUri: Uri? = null,
    clearUploadedImage: Boolean = false,
    websiteUrl: String? = null,
    reminderDate: LocalDate? = null,
    reminderFrequency: ReminderFrequency? = null,
    openWebsiteAfter: Boolean = false,
  ) {
    val trimmedTitle = title.trim()
    if (trimmedTitle.isEmpty()) return
    viewModelScope.launch {
      accountWriteMutex.withLock {
        val uploadedAsset =
          newImageUri?.let { uri -> repository.savePickedAsset(uri).getOrNull() }
        val cleanWebsite = websiteUrl?.trim()?.takeIf { it.isNotEmpty() }
        val effectiveFrequency =
          if (reminderDate != null) reminderFrequency ?: ReminderFrequency.MONTHLY else null
        val matchedBrand = InstitutionCatalog.matchByInstitutionName(trimmedTitle)
        val groupIds = (orgAccountIds + accountId).toSet()

        var changed: AccountItem? = null
        val updated =
          accountsFlow.value.map { item ->
            when {
              item.id == accountId -> {
                val nextInstitutionId =
                  when {
                    matchedBrand != null -> matchedBrand.id
                    item.institutionName.equals(trimmedTitle, ignoreCase = true) -> item.institutionId
                    else -> "custom"
                  }
                val nextAssetName =
                  when {
                    uploadedAsset != null -> uploadedAsset
                    clearUploadedImage -> null
                    else -> item.logoAssetName
                  }
                val nextLogoUrl =
                  when {
                    uploadedAsset != null -> null
                    !nextAssetName.isNullOrBlank() -> null
                    else -> institutionIconUrl(cleanWebsite)
                  }
                val resetLocator = item.manualSourceUrl != cleanWebsite && cleanWebsite != null
                item
                  .copy(
                    institutionId = nextInstitutionId,
                    institutionName = trimmedTitle,
                    category = category,
                    manualSourceUrl = cleanWebsite,
                    logoAssetName = nextAssetName,
                    logoUrl = nextLogoUrl,
                    paymentDayOfMonth =
                      reminderDate?.dayOfMonth?.takeIf {
                        effectiveFrequency == ReminderFrequency.MONTHLY
                      },
                    reminderAnchorDate = reminderDate?.toString(),
                    reminderFrequency = effectiveFrequency,
                    balanceLocator = if (resetLocator) null else item.balanceLocator,
                    updatedAtEpochMs = System.currentTimeMillis(),
                  )
                  .also { changed = it }
              }
              item.id in groupIds -> {
                val nextInstitutionId =
                  when {
                    matchedBrand != null -> matchedBrand.id
                    item.institutionName.equals(trimmedTitle, ignoreCase = true) -> item.institutionId
                    else -> "custom"
                  }
                item.copy(
                  institutionId = nextInstitutionId,
                  institutionName = trimmedTitle,
                  updatedAtEpochMs = System.currentTimeMillis(),
                )
              }
              else -> item
            }
          }
        accountsFlow.value = updated
        repository.savePayload(updated, connectionsFlow.value)
        changed?.let { PaymentReminders.schedule(getApplication(), it) }
        statusFlow.value = "Updated $trimmedTitle"
        if (openWebsiteAfter) {
          manualBrowserFlow.value = ManualBrowserRequest(accountId)
        }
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
          val isFresh = accountsFlow.value.isEmpty() && connectionsFlow.value.isEmpty()
          if (isFresh) {
            val restored = repository.pullFromLocalFolder(passphrase)
            if (restored.isSuccess) {
              val payload = restored.getOrThrow()
              accountsFlow.value = payload.accounts
              connectionsFlow.value = payload.connections
              PaymentReminders.syncAll(getApplication(), payload.accounts)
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
              repository.linkedAppsFlow.first(),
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
        connectionsFlow.value = outcome.connections
        if (outcome.shouldSyncReminders) {
          PaymentReminders.syncAll(getApplication(), outcome.accounts)
        }
        statusFlow.value = outcome.statusMessage
      }
      is SyncWorkflowOutcome.NeedsDriveResolution -> {
        outcome.partialAccounts?.let {
          accountsFlow.value = it
          PaymentReminders.syncAll(getApplication(), it)
        }
        outcome.partialConnections?.let { connectionsFlow.value = it }
        pendingDriveAction = outcome.action
        pendingDrivePassphrase = outcome.passphrase
        resolutionFlow.value = outcome.resolution
      }
      is SyncWorkflowOutcome.Error -> {
        outcome.accounts?.let {
          accountsFlow.value = it
          PaymentReminders.syncAll(getApplication(), it)
        }
        outcome.connections?.let { connectionsFlow.value = it }
        errorFlow.value = outcome.message
      }
    }
  }
}
