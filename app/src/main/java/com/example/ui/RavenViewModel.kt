package com.example.ui

import android.app.Application
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.AccountCategory
import com.example.data.model.AccountItem
import com.example.data.model.CategoryGroup
import com.example.data.model.DashboardSection
import com.example.data.model.InstitutionCatalog
import com.example.data.model.LinkedConnection
import com.example.data.model.SyncMetadata
import com.example.data.model.SyncProvider
import com.example.data.model.computeNetBalanceCents
import com.example.data.model.computeTotalAssetsCents
import com.example.data.model.computeTotalDebtsCents
import com.example.data.model.groupAccountsByCategory
import com.example.data.model.institutionIconUrl
import com.example.data.model.visibleOnly
import com.example.data.repository.RavenRepository
import com.example.data.sync.GoogleDriveAppDataSyncManager
import com.example.data.sync.PlaidProductFocus
import com.example.reminders.PaymentReminders
import com.example.ui.browser.ManualCapture
import com.example.ui.browser.ManualCaptureTarget
import com.example.ui.components.AppInfo
import com.example.ui.components.NO_LINKED_APP
import com.example.ui.components.getInstalledLauncherApps
import com.example.ui.components.inferAppForInstitution
import com.example.ui.components.launchApp
import com.google.android.gms.auth.api.identity.AuthorizationResult
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class PendingDriveAction {
  PUSH,
  PULL,
  CONNECT_ONLY,
  SYNC_AUTO,
}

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

  /** The manual-account browser to show, if any. */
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

        // Hidden accounts stay in `accounts` (or restored via backup) but are excluded from the overview,
        // category sums and totals so the numbers match what is shown.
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

  /**
   * Handles a tap on an institution header (which groups [accountIds]): launches the first linked
   * app of those accounts. If none is linked yet we try to guess one from the institution name; if
   * there is no usable app (never linked, cleared, or uninstalled) the app picker is shown instead.
   */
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
        // Explicitly cleared by the user: don't auto-guess again, just offer the picker.
        allCleared -> Unit
        else -> {
          val inferred = withContext(Dispatchers.Default) {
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

  /** Loads the installed-app list off the main thread (used by the Settings app picker). */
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

  /** Unassigns the app for these accounts. Tapping the header will show the picker again. */
  fun clearLinkedApps(accountIds: List<String>) {
    viewModelScope.launch {
      repository.saveLinkedApps(
        uiState.value.linkedApps + accountIds.associateWith { NO_LINKED_APP }
      )
    }
  }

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

  /**
   * Creates a manual account from the title, image and website the user entered, then opens the
   * embedded browser so they can sign in and capture the balance. The balance stays at zero until
   * the magic wand reads it.
   */
  fun addManualAccount(
    title: String,
    category: AccountCategory,
    imageUrl: String? = null,
    websiteUrl: String? = null,
  ) {
    viewModelScope.launch {
      val cleanTitle = title.trim().ifBlank { "Manual account" }
      val brand = InstitutionCatalog.matchByInstitutionName(cleanTitle)
      val cleanUrl = websiteUrl?.trim()?.takeIf { it.isNotEmpty() }
      val cleanImage = imageUrl?.trim()?.takeIf { it.isNotEmpty() } ?: institutionIconUrl(cleanUrl)
      val newAccount =
        AccountItem(
          id = UUID.randomUUID().toString(),
          institutionId = brand?.id ?: "custom",
          institutionName = brand?.name ?: cleanTitle,
          accountLabel = cleanTitle.takeIf { brand != null && !brand.name.equals(cleanTitle, true) }.orEmpty(),
          category = category,
          balanceCents = 0L,
          updatedAtEpochMs = System.currentTimeMillis(),
          provider = SyncProvider.MANUAL,
          logoUrl = cleanImage,
          manualSourceUrl = cleanUrl,
        )
      val updated = accountsFlow.value + newAccount
      accountsFlow.value = updated
      repository.savePayload(updated, connectionsFlow.value)
      statusFlow.value = "Added ${newAccount.institutionName}. Sign in to read the balance."
      manualBrowserFlow.value = ManualBrowserRequest(newAccount.id)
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
              balanceCents =
                if (item.provider == SyncProvider.MANUAL) kotlin.math.abs(balanceCents)
                else item.balanceCents,
              updatedAtEpochMs = System.currentTimeMillis(),
            )
          } else {
            item
          }
        }
      accountsFlow.value = updated
      repository.savePayload(updated, connectionsFlow.value)
      statusFlow.value = "Updated account"
    }
  }

  /**
   * Hides or shows an account on the overview. Hidden accounts are kept, keep syncing, and can be
   * shown again from Settings; nothing is deleted.
   */
  fun setAccountHidden(accountId: String, hidden: Boolean) {
    viewModelScope.launch {
      val updated =
        accountsFlow.value.map { item ->
          if (item.id == accountId) item.copy(isHidden = hidden) else item
        }
      accountsFlow.value = updated
      repository.savePayload(updated, connectionsFlow.value)
      statusFlow.value = if (hidden) "Account hidden from overview" else "Account shown on overview"
    }
  }

  /**
   * Permanently removes an institution/organization and all of its accounts from Raven and sync.
   */
  fun removeOrganization(
    connectionId: String?,
    institutionId: String,
    institutionName: String,
  ) {
    viewModelScope.launch {
      val conn = connectionId?.let { id -> connectionsFlow.value.firstOrNull { it.id == id } }
      val targetAccounts =
        accountsFlow.value.filter { account ->
          if (connectionId != null) {
            if (conn?.provider == SyncProvider.PLAID) {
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
      val removedAccountIds = targetAccounts.mapTo(mutableSetOf()) { it.id }
      val removedExternalIds = targetAccounts.mapNotNull { it.externalAccountId }.toSet()

      val remainingAccounts = accountsFlow.value.filterNot { it.id in removedAccountIds }
      val remainingConnections =
        if (connectionId == null) {
          connectionsFlow.value
        } else {
          val stillHasAccountsForConn = remainingAccounts.any { it.connectionId == connectionId }
          if (!stillHasAccountsForConn) {
            connectionsFlow.value.filterNot { it.id == connectionId }
          } else {
            connectionsFlow.value.map { existingConn ->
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

      removedAccountIds.forEach { PaymentReminders.cancel(getApplication(), it) }
      val currentLinks = uiState.value.linkedApps
      val updatedLinks = currentLinks.filterKeys { it !in removedAccountIds }
      if (updatedLinks != currentLinks) {
        repository.saveLinkedApps(updatedLinks)
      }

      accountsFlow.value = remainingAccounts
      connectionsFlow.value = remainingConnections
      repository.savePayload(remainingAccounts, remainingConnections)
      statusFlow.value = "Removed $institutionName"
    }
  }

  /** Renames an account (its nickname). A blank name falls back to the category name. */
  fun renameAccount(accountId: String, newName: String) {
    viewModelScope.launch {
      val updated =
        accountsFlow.value.map { item ->
          if (item.id == accountId) item.copy(accountLabel = newName.trim()) else item
        }
      accountsFlow.value = updated
      repository.savePayload(updated, connectionsFlow.value)
    }
  }

  fun openManualBrowser(accountId: String?) {
    manualBrowserFlow.value = ManualBrowserRequest(accountId)
  }

  fun closeManualBrowser() {
    manualBrowserFlow.value = null
  }

  /** Saves a balance captured with the magic wand, creating a manual account or updating one. */
  fun saveManualCapture(capture: ManualCapture) {
    viewModelScope.launch {
      val now = System.currentTimeMillis()
      val locatorJson = capture.locator?.toJson()
      val updated =
        when (val target = capture.target) {
          is ManualCaptureTarget.Existing ->
            accountsFlow.value.map { item ->
              if (item.id == target.accountId) {
                item.copy(
                  balanceCents = kotlin.math.abs(capture.balanceCents),
                  updatedAtEpochMs = now,
                  manualSourceUrl = capture.pageUrl,
                  balanceLocator = locatorJson ?: item.balanceLocator,
                )
              } else {
                item
              }
            }
          is ManualCaptureTarget.NewAccount -> {
            val brand = InstitutionCatalog.matchByInstitutionName(target.institutionName)
            accountsFlow.value +
              AccountItem(
                id = UUID.randomUUID().toString(),
                institutionId = brand?.id ?: "custom",
                institutionName = brand?.name ?: target.institutionName.ifBlank { "Institution" },
                accountLabel = target.accountLabel,
                category = target.category,
                balanceCents = kotlin.math.abs(capture.balanceCents),
                updatedAtEpochMs = now,
                provider = SyncProvider.MANUAL,
                manualSourceUrl = capture.pageUrl,
                balanceLocator = locatorJson,
              )
          }
        }
      accountsFlow.value = updated
      repository.savePayload(updated, connectionsFlow.value)
      statusFlow.value = "Balance saved"
    }
  }

  /** Balance read automatically from a manual account's website. */
  fun applyDetectedBalance(accountId: String, cents: Long) {
    val current = accountsFlow.value.firstOrNull { it.id == accountId } ?: return
    val newCents = kotlin.math.abs(cents)
    viewModelScope.launch {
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

  /** Website, payment-day reminder, and (optionally) forgetting the saved balance location. */
  fun updateManualAccountSettings(
    accountId: String,
    websiteUrl: String?,
    paymentDayOfMonth: Int?,
    resetBalanceLocation: Boolean = false,
  ) {
    viewModelScope.launch {
      var changed: AccountItem? = null
      val updated =
        accountsFlow.value.map { item ->
          if (item.id == accountId) {
            item
              .copy(
                manualSourceUrl = websiteUrl?.trim()?.takeIf { it.isNotEmpty() },
                paymentDayOfMonth = paymentDayOfMonth?.takeIf { it in 1..31 },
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

  fun launchPlaidLink(focus: PlaidProductFocus) {
    viewModelScope.launch {
      syncingFlow.value = true
      clearMessages()
      repository.plaidClient
        .createLinkToken(focus)
        .onSuccess { token ->
          syncingFlow.value = false
          plaidLinkTokenFlow.value = token
        }
        .onFailure { err ->
          syncingFlow.value = false
          errorFlow.value = err.message ?: "Unable to initialize Plaid Link"
        }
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
      repository.plaidClient
        .exchangePublicToken(publicToken)
        .onSuccess { exchange ->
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

          repository.plaidClient
            .fetchBalances(
              accessToken = exchange.accessToken,
              connectionId = connectionId,
              institutionIdHint = resolvedInstId,
              institutionNameHint = instName,
              logoBase64 = visuals?.logoBase64,
              logoUrl = visuals?.logoUrl,
            )
            .onSuccess { fetched ->
              val updatedConnections =
                connectionsFlow.value.filterNot { it.id == connectionId } + newConnection
              val updatedAccounts =
                repository.mergeSyncedAccounts(accountsFlow.value, connectionId, fetched).accounts
              connectionsFlow.value = updatedConnections
              accountsFlow.value = updatedAccounts
              repository.savePayload(updatedAccounts, updatedConnections)
              statusFlow.value =
                "Connected ${newConnection.institutionName} (${fetched.size} accounts)"
            }
            .onFailure { err ->
              val updatedConnections =
                connectionsFlow.value.filterNot { it.id == connectionId } + newConnection
              connectionsFlow.value = updatedConnections
              repository.savePayload(accountsFlow.value, updatedConnections)
              errorFlow.value = err.message ?: "Linked institution, but initial balance fetch failed"
            }
        }
        .onFailure { err ->
          errorFlow.value = err.message ?: "Plaid token exchange failed"
        }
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
      repository.simpleFinClient
        .claimSetupToken(setupToken)
        .onSuccess { accessUrl ->
          val connectionId = "sf_${UUID.randomUUID().toString().take(8)}"
          repository.simpleFinClient
            .fetchAccounts(accessUrl, connectionId)
            .onSuccess { fetched ->
              val instName =
                fetched.firstOrNull()?.institutionName ?: "SimpleFIN Bridge"
              val instId = fetched.firstOrNull()?.institutionId ?: "custom"
              val connection =
                LinkedConnection(
                  id = connectionId,
                  provider = SyncProvider.SIMPLEFIN,
                  institutionId = instId,
                  institutionName = instName,
                  credential = accessUrl,
                )
              val updatedConnections = connectionsFlow.value + connection
              val updatedAccounts =
                repository.mergeSyncedAccounts(accountsFlow.value, connectionId, fetched).accounts
              connectionsFlow.value = updatedConnections
              accountsFlow.value = updatedAccounts
              repository.savePayload(updatedAccounts, updatedConnections)
              statusFlow.value = "Connected via SimpleFIN (${fetched.size} accounts)"
            }
            .onFailure { err ->
              errorFlow.value = err.message ?: "Connected SimpleFIN, but account fetch failed"
            }
        }
        .onFailure { err ->
          errorFlow.value = err.message ?: "SimpleFIN Setup Token claim failed"
        }
      syncingFlow.value = false
    }
  }

  /**
   * Ordered full sync:
   * 1) Synchronize financial data from live Plaid / SimpleFIN connections.
   * 2) Synchronize encrypted configuration across configured cross-device targets (local folder / Google Drive).
   */
  fun refreshLiveBalances() {
    if (refreshingFlow.value || syncingFlow.value) return
    viewModelScope.launch {
      refreshingFlow.value = true
      clearMessages()
      try {
        val activeConnections = connectionsFlow.value
        val syncMeta = repository.syncMetadataFlow.first()
        val passphrase = repository.getSavedPassphrase()
        val hasCrossDeviceTarget =
          !passphrase.isNullOrBlank() &&
            (syncMeta.localFolderUri != null || syncMeta.driveAuthorized)

        if (activeConnections.isEmpty() && !hasCrossDeviceTarget) {
          statusFlow.value = "No sync sources configured"
          return@launch
        }

        // Step 1: Synchronize financial data first
        var financialRefreshedCount = 0
        var financialError: String? = null
        if (activeConnections.isNotEmpty()) {
          val outcome = repository.refreshLiveConnections(accountsFlow.value, activeConnections)
          accountsFlow.value = outcome.accounts
          connectionsFlow.value = outcome.connections
          PaymentReminders.syncAll(getApplication(), outcome.accounts)
          financialRefreshedCount = outcome.refreshedCount
          financialError = outcome.errors.firstOrNull()
        }

        // Step 2: Synchronize across devices second
        var deviceSyncedCount = 0
        var deviceSyncError: String? = null
        if (hasCrossDeviceTarget && !passphrase.isNullOrBlank()) {
          val currentAccounts = accountsFlow.value
          val currentConnections = connectionsFlow.value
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
                    pendingDriveAction = PendingDriveAction.PUSH
                    pendingDrivePassphrase = passphrase
                    resolutionFlow.value = outcome.result
                  }
                }
              }
              .onFailure { err -> deviceSyncError = err.message ?: "Drive authorization failed" }
          }
        }

        val combinedError = financialError ?: deviceSyncError
        if (combinedError != null) {
          errorFlow.value = combinedError
        } else {
          statusFlow.value =
            when {
              financialRefreshedCount > 0 && deviceSyncedCount > 0 ->
                "Synced accounts & cross-device backup"
              financialRefreshedCount > 0 ->
                "Refreshed $financialRefreshedCount live connection(s)"
              deviceSyncedCount > 0 -> "Cross-device backup synced"
              else -> "Sync complete"
            }
        }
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
      val isFreshDevice = accountsFlow.value.isEmpty() && connectionsFlow.value.isEmpty()

      if (syncMeta.localFolderUri != null) {
        if (isFreshDevice) {
          val pullResult = repository.pullFromLocalFolder(passphrase)
          if (pullResult.isSuccess) {
            val payload = pullResult.getOrThrow()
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
      } else if (syncMeta.driveAuthorized) {
        pendingDriveAction = PendingDriveAction.SYNC_AUTO
        pendingDrivePassphrase = passphrase
        syncingFlow.value = false
        startDriveSync(PendingDriveAction.SYNC_AUTO, passphrase)
        return@launch
      } else {
        statusFlow.value = "Sync passphrase saved"
      }
      syncingFlow.value = false
    }
  }

  fun onLocalFolderPicked(uri: Uri) {
    viewModelScope.launch {
      val folderName = repository.setLocalSyncFolder(uri)
      val passphrase = repository.getSavedPassphrase()
      if (!passphrase.isNullOrBlank()) {
        syncingFlow.value = true
        val isFreshDevice = accountsFlow.value.isEmpty() && connectionsFlow.value.isEmpty()
        if (isFreshDevice) {
          val restored = repository.pullFromLocalFolder(passphrase)
          if (restored.isSuccess) {
            val payload = restored.getOrThrow()
            accountsFlow.value = payload.accounts
            connectionsFlow.value = payload.connections
            PaymentReminders.syncAll(getApplication(), payload.accounts)
            statusFlow.value = "Linked $folderName & restored ${payload.accounts.size} accounts"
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
          .onSuccess { statusFlow.value = "Linked & synced to $folderName" }
          .onFailure { statusFlow.value = "Linked folder: $folderName" }
        syncingFlow.value = false
      } else {
        statusFlow.value = "Linked folder: $folderName"
      }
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
        .pushToLocalFolder(
          accountsFlow.value,
          connectionsFlow.value,
          passphrase,
          repository.linkedAppsFlow.first(),
        )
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
        .onSuccess { payload ->
          accountsFlow.value = payload.accounts
          connectionsFlow.value = payload.connections
          PaymentReminders.syncAll(getApplication(), payload.accounts)
          statusFlow.value = "Imported ${payload.accounts.size} accounts from encrypted YAML"
        }
        .onFailure { err ->
          errorFlow.value = err.message ?: "Could not decrypt YAML (check passphrase)"
        }
      syncingFlow.value = false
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
        statusFlow.value = "Connected to Google Drive"
      }
      PendingDriveAction.SYNC_AUTO -> {
        repository.markDriveAuthorized(true)
        val pass = pendingDrivePassphrase.ifBlank { repository.getSavedPassphrase().orEmpty() }
        if (pass.isBlank()) {
          statusFlow.value = "Connected to Google Drive"
        } else {
          val isFreshDevice = accountsFlow.value.isEmpty() && connectionsFlow.value.isEmpty()
          if (isFreshDevice) {
            val restored = repository.pullFromGoogleDrive(accessToken, pass)
            if (restored.isSuccess) {
              val payload = restored.getOrThrow()
              accountsFlow.value = payload.accounts
              connectionsFlow.value = payload.connections
              PaymentReminders.syncAll(getApplication(), payload.accounts)
              statusFlow.value = "Restored ${payload.accounts.size} accounts from Google Drive"
              syncingFlow.value = false
              return
            }
          }
          repository
            .pushToGoogleDrive(
              accessToken,
              accountsFlow.value,
              connectionsFlow.value,
              pass,
              repository.linkedAppsFlow.first(),
            )
            .onSuccess { statusFlow.value = "Connected & synced to Google Drive" }
            .onFailure { err -> errorFlow.value = err.message ?: "Drive sync failed" }
        }
      }
      PendingDriveAction.PUSH -> {
        repository
          .pushToGoogleDrive(
            accessToken,
            accountsFlow.value,
            connectionsFlow.value,
            pendingDrivePassphrase,
            repository.linkedAppsFlow.first(),
          )
          .onSuccess { statusFlow.value = "Encrypted YAML synced to Drive AppData" }
          .onFailure { err -> errorFlow.value = err.message ?: "Drive upload failed" }
      }
      PendingDriveAction.PULL -> {
        repository
          .pullFromGoogleDrive(accessToken, pendingDrivePassphrase)
          .onSuccess { payload ->
            accountsFlow.value = payload.accounts
            connectionsFlow.value = payload.connections
            PaymentReminders.syncAll(getApplication(), payload.accounts)
            statusFlow.value = "Restored ${payload.accounts.size} accounts from Drive AppData"
          }
          .onFailure { err ->
            errorFlow.value = err.message ?: "Drive restore failed (check passphrase)"
          }
      }
    }
    syncingFlow.value = false
  }
}
