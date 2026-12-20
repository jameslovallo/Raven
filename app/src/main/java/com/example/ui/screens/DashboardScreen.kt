package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshState
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import android.net.Uri
import com.example.reminders.PaymentReminders
import com.example.core.OrganizationLogic
import com.example.core.SettingsOrganization
import com.example.data.model.AccountCategory
import com.example.data.model.AccountItem
import com.example.data.model.CategoryGroup
import com.example.data.model.DashboardSection
import com.example.data.model.InstitutionItem
import com.example.data.model.InstitutionDestination
import com.example.data.model.ReminderFrequency
import com.example.data.model.SyncProvider
import com.example.data.model.formatCurrencyCents
import com.example.data.manual.CustomAccountDraft
import com.example.data.manual.ExperianAccountDraft
import com.example.data.sync.PlaidProductFocus
import com.example.ui.RavenUiState
import com.example.ui.browser.CustomScrapeScreen
import com.example.ui.browser.ExperianImportScreen
import com.example.ui.components.AccountTypeSummaryGrid
import com.example.ui.components.AppInfo
import com.example.ui.components.appLabelFor
import com.example.ui.components.launchApp
import com.example.ui.components.CapsulePagerBottomNav
import com.example.ui.components.CategoryEmptyCard
import com.example.ui.components.CategoryGroupSection
import com.example.ui.components.PagerSections
import com.example.ui.components.RavenEmblem
import com.example.ui.components.ScallopedSyncIndicator
import com.example.ui.theme.RavenTonalRoles
import com.example.ui.screens.EditInstitutionSheet
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import java.time.LocalDate

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(
  uiState: RavenUiState,
  onSelectSection: (DashboardSection) -> Unit,
  onLaunchPlaidLink: (PlaidProductFocus) -> Unit,
  onConnectSimpleFin: (String) -> Unit,
  onRefreshLiveBalances: () -> Unit,
  onUpdateAccount: (
    accountId: String,
    institutionName: String,
    accountLabel: String,
    category: AccountCategory,
  ) -> Unit,
  onSetAccountHidden: (accountId: String, hidden: Boolean) -> Unit,
  onRemoveOrganization: (connectionId: String?, institutionId: String, institutionName: String) -> Unit,
  onRenameInstitution: (
    connectionId: String?,
    institutionId: String,
    oldInstitutionName: String,
    newInstitutionName: String,
  ) -> Unit = { _, _, _, _ -> },
  onUpdateInstitutionImage: (
    institutionId: String,
    newImageUri: Uri?,
    clearUploadedImage: Boolean,
  ) -> Unit = { _, _, _ -> },
  onSetInstitutionDestination: (
    institutionId: String,
    destination: InstitutionDestination,
  ) -> Unit = { _, _ -> },
  onSetupSync: (String) -> Unit,
  onPickLocalFolder: () -> Unit,
  onUnlinkLocalFolder: () -> Unit,
  onConnectDrive: (String) -> Unit,
  onDisconnectDrive: () -> Unit,
  onClearMessages: () -> Unit,
  onHandleInstitutionClick: (List<String>, String, String?, (List<AppInfo>) -> Unit) -> Unit,
  onLinkApp: (accountIds: List<String>, packageName: String, launch: Boolean) -> Unit,
  onClearLinkedApp: (accountIds: List<String>) -> Unit,
  onLoadInstalledApps: ((List<AppInfo>) -> Unit) -> Unit,
  onOpenWebsite: (url: String) -> Unit,
  onSaveAccountReminder: (
    accountId: String,
    reminderDate: LocalDate?,
    reminderFrequency: ReminderFrequency?,
  ) -> Unit,
  onImportExperianAccounts: (accounts: List<ExperianAccountDraft>) -> Unit = { _ -> },
  onSaveCustomAccounts: (
    institutionIdOverride: String?,
    institutionName: String,
    websiteUrl: String,
    logoUri: Uri?,
    drafts: List<CustomAccountDraft>,
  ) -> Unit = { _, _, _, _, _ -> },
) {
  val context = LocalContext.current
  val snackbarHostState = remember { SnackbarHostState() }
  val coroutineScope = rememberCoroutineScope()
  val selectedGlobalIndex = PagerSections.indexOf(uiState.selectedSection).coerceAtLeast(0)
  val pagerState =
    rememberPagerState(initialPage = selectedGlobalIndex, pageCount = { PagerSections.size })

  var showAddSheet by remember { mutableStateOf(false) }
  var startAddSheetOnSimpleFin by remember { mutableStateOf(false) }
  var showExperianImport by remember { mutableStateOf(false) }
  var showCustomSetupSheet by remember { mutableStateOf(false) }
  var customScrapeSession by remember { mutableStateOf<Pair<CustomInstitutionConfig, AccountItem?>?>(null) }
  var showSettingsSheet by remember { mutableStateOf(false) }
  var editingAccountId by remember { mutableStateOf<String?>(null) }
  var editingInstitutionId by remember { mutableStateOf<String?>(null) }
  var reopenInstitutionIdOnPickerClose by remember { mutableStateOf<String?>(null) }
  var pendingAppPicker by remember { mutableStateOf<Pair<List<String>, String>?>(null) }
  var appPickerFromSettings by remember { mutableStateOf(false) }
  var availableAppsForPicker by remember { mutableStateOf<List<AppInfo>>(emptyList()) }
  val pullToRefreshState = rememberPullToRefreshState()

  val activeOrganizations =
    remember(uiState.accounts, uiState.connections, uiState.institutions) {
      OrganizationLogic.buildSettingsOrganizations(
        uiState.accounts,
        uiState.connections,
        uiState.institutions,
      )
    }
  val editingAccount = editingAccountId?.let { id -> uiState.accounts.firstOrNull { it.id == id } }
  val editingInstitution =
    editingInstitutionId?.let { id -> activeOrganizations.firstOrNull { it.institutionId == id } }
  val openProviderFlow: (SyncProvider) -> Unit = { provider ->
    when (provider) {
      SyncProvider.PLAID -> onLaunchPlaidLink(PlaidProductFocus.ALL)
      SyncProvider.EXPERIAN -> showExperianImport = true
      SyncProvider.SIMPLEFIN -> {
        startAddSheetOnSimpleFin = true
        showAddSheet = true
      }
      SyncProvider.CUSTOM -> showCustomSetupSheet = true
      SyncProvider.MANUAL -> Unit
    }
  }

  val currentSelectedSection by rememberUpdatedState(uiState.selectedSection)

  LaunchedEffect(pagerState) {
    snapshotFlow { pagerState.settledPage }
      .distinctUntilChanged()
      .collect { settled ->
        val settledSection = PagerSections[settled]
        if (currentSelectedSection != settledSection) {
          onSelectSection(settledSection)
        }
      }
  }

  LaunchedEffect(selectedGlobalIndex) {
    if (pagerState.targetPage != selectedGlobalIndex) {
      pagerState.animateScrollToPage(selectedGlobalIndex)
    }
  }

  LaunchedEffect(uiState.statusMessage, uiState.errorMessage) {
    val msg = uiState.errorMessage ?: uiState.statusMessage
    if (msg != null) {
      snackbarHostState.showSnackbar(msg)
      onClearMessages()
    }
  }

  val selectAndScroll: (Int) -> Unit = { index ->
    onSelectSection(PagerSections[index])
    coroutineScope.launch { pagerState.animateScrollToPage(index) }
  }

  val groupByCategory =
    remember(uiState.categoryGroups) { uiState.categoryGroups.associateBy { it.category } }

  val appBackground = RavenTonalRoles.topBackdrop()
  val topBarColor = RavenTonalRoles.topAppBar()
  val isCurrentlySyncing = uiState.isRefreshingBalances || uiState.isSyncing
  val isPullRefreshing = uiState.isRefreshingBalances

  Scaffold(
    contentWindowInsets = WindowInsets(0, 0, 0, 0),
    containerColor = appBackground,
    snackbarHost = {
      Box(
        modifier =
          Modifier.windowInsetsPadding(WindowInsets.navigationBars)
            .padding(bottom = 84.dp)
      ) {
        SnackbarHost(hostState = snackbarHostState)
      }
    },
    topBar = {
      TopAppBar(
        colors = TopAppBarDefaults.topAppBarColors(containerColor = topBarColor),
        navigationIcon = {
          Box(
            modifier = Modifier.padding(start = 12.dp, end = 4.dp).size(48.dp),
            contentAlignment = Alignment.Center,
          ) {
            RavenEmblem(size = 24.dp, tint = MaterialTheme.colorScheme.onSurface)
          }
        },
        title = {
          Text(
            text = formatCurrencyCents(uiState.netBalanceCents, wholeDollars = true),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.testTag("header_net_worth"),
          )
        },
        actions = {
          AnimatedVisibility(
            visible = isCurrentlySyncing,
            enter = fadeIn(tween(180)) + scaleIn(tween(180)),
            exit = fadeOut(tween(180)) + scaleOut(tween(180)),
          ) {
            ScallopedSyncIndicator(
              modifier = Modifier.padding(end = 6.dp).testTag("sync_scalloped_indicator"),
            )
          }
          IconButton(
            onClick = { showSettingsSheet = true },
            modifier = Modifier.padding(end = 4.dp).testTag("settings_button"),
          ) {
            Icon(
              imageVector = Icons.Outlined.Settings,
              contentDescription = "Settings",
              tint = MaterialTheme.colorScheme.onSurface,
            )
          }
        },
      )
    },
  ) { innerPadding ->
    PullToRefreshBox(
      isRefreshing = isPullRefreshing,
      onRefresh = onRefreshLiveBalances,
      state = pullToRefreshState,
      modifier = Modifier.fillMaxSize().padding(top = innerPadding.calculateTopPadding()),
      contentAlignment = Alignment.TopCenter,
      indicator = {
        PullToRefreshSyncIndicator(
          state = pullToRefreshState,
          isRefreshing = isPullRefreshing,
          modifier = Modifier.align(Alignment.TopCenter),
        )
      },
    ) {
      Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
      ) {
        AccountTypeSummaryGrid(
          groupByCategory = groupByCategory,
          onSelectSection = selectAndScroll,
          modifier =
            Modifier.widthIn(max = 600.dp)
              .padding(horizontal = 20.dp, vertical = 10.dp),
        )

        Spacer(modifier = Modifier.height(6.dp))

        Surface(
          shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
          color = RavenTonalRoles.lowerSheet(),
          modifier = Modifier.fillMaxWidth().weight(1f),
        ) {
          Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            HorizontalPager(
              state = pagerState,
              modifier = Modifier.fillMaxSize().testTag("category_pager"),
            ) { pageIndex ->
              val section = PagerSections[pageIndex]
              Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                CategoryPagerPage(
                  section = section,
                  groupByCategory = groupByCategory,
                  institutions = uiState.institutions,
                  hasAnyAccounts = uiState.accounts.isNotEmpty(),
                  isLoading = uiState.isLoading,
                  onAccountClick = { account -> editingAccountId = account.id },
                  onAddClick = {
                    startAddSheetOnSimpleFin = false
                    showAddSheet = true
                  },
                  onImportClick = { showSettingsSheet = true },
                  onEditInstitution = { institution ->
                    editingInstitutionId = institution.id
                  },
                )
              }
            }

            Box(
              modifier =
                Modifier.align(Alignment.BottomCenter)
                  .fillMaxWidth()
                  .height(140.dp)
                  .background(
                    Brush.verticalGradient(
                      colors = listOf(Color.Transparent, RavenTonalRoles.lowerSheet()),
                    ),
                  ),
            )

            Box(modifier = Modifier.align(Alignment.BottomCenter)) {
              CapsulePagerBottomNav(
                selectedIndex = selectedGlobalIndex,
                pagerState = pagerState,
                onSelectSection = selectAndScroll,
                onAddClick = {
                  startAddSheetOnSimpleFin = false
                  showAddSheet = true
                },
              )
            }
          }
        }
      }
    }
  }

  if (showAddSheet) {
    AddAccountSheet(
      isSyncing = uiState.isSyncing,
      startOnSimpleFin = startAddSheetOnSimpleFin,
      onDismiss = {
        showAddSheet = false
        startAddSheetOnSimpleFin = false
      },
      onLaunchPlaidLink = onLaunchPlaidLink,
      onConnectSimpleFin = onConnectSimpleFin,
      onStartExperianImport = {
        showAddSheet = false
        startAddSheetOnSimpleFin = false
        showExperianImport = true
      },
      onStartCustomSetup = {
        showAddSheet = false
        startAddSheetOnSimpleFin = false
        showCustomSetupSheet = true
      },
    )
  }

  if (showCustomSetupSheet) {
    CustomInstitutionSetupSheet(
      onDismiss = { showCustomSetupSheet = false },
      onProceed = { config ->
        showCustomSetupSheet = false
        customScrapeSession = config to null
      },
    )
  }

  if (showExperianImport) {
    ExperianImportScreen(
      existingAccounts = uiState.accounts,
      institutions = uiState.institutions,
      onClose = { showExperianImport = false },
      onImport = { accounts ->
        onImportExperianAccounts(accounts)
        showExperianImport = false
      },
    )
  }

  customScrapeSession?.let { (config, targetAccount) ->
    CustomScrapeScreen(
      institutionConfig = config,
      existingTargetAccount = targetAccount,
      onClose = { customScrapeSession = null },
      onSaveAccounts = { resolvedInstitutionName, drafts ->
        onSaveCustomAccounts(
          config.institutionIdOverride,
          resolvedInstitutionName,
          config.websiteUrl,
          config.logoUri,
          drafts,
        )
        customScrapeSession = null
      },
    )
  }

  editingAccount?.let { selected ->
    val selectedInstitution =
      uiState.institutions.firstOrNull { it.id == selected.institutionId }
        ?: InstitutionItem(id = selected.institutionId, name = "Institution")
    EditAccountSheet(
      account = selected,
      institution = selectedInstitution,
      linkedPackageName =
        (selectedInstitution.destination as? InstitutionDestination.App)
          ?.packageName
          ?.takeIf { it.isNotBlank() }
          ?: uiState.linkedApps[selected.id]?.takeIf { it.isNotBlank() },
      onDismiss = { editingAccountId = null },
      onUpdate = { id, name, label, category ->
        onUpdateAccount(id, name, label, category)
        editingAccountId = null
      },
      onSaveAccountReminder = onSaveAccountReminder,
      onUpdateInstitutionImage = onUpdateInstitutionImage,
      onSyncAccount = { account ->
        editingAccountId = null
        if (account.provider == SyncProvider.CUSTOM) {
          val websiteUrl =
            (selectedInstitution.destination as? InstitutionDestination.Website)?.url
              ?: account.customScrape?.balance?.pageUrl
              ?: account.customScrape?.dueDate?.pageUrl
              ?: ""
          if (websiteUrl.isNotBlank()) {
            customScrapeSession =
              CustomInstitutionConfig(
                institutionIdOverride = selectedInstitution.id,
                institutionName = selectedInstitution.name,
                websiteUrl = websiteUrl,
              ) to account
          } else {
            showCustomSetupSheet = true
          }
        } else {
          openProviderFlow(account.provider)
        }
      },
    )
  }

  AnimatedVisibility(
    visible = showSettingsSheet,
    enter =
      slideInVertically(animationSpec = spring(stiffness = Spring.StiffnessMediumLow)) { it / 10 } +
        fadeIn(animationSpec = tween(220)),
    exit =
      slideOutVertically(animationSpec = tween(180)) { it / 10 } +
        fadeOut(animationSpec = tween(180)),
  ) {
    SettingsScreen(
      accounts = uiState.accounts,
      institutions = uiState.institutions,
      connections = uiState.connections,
      syncMetadata = uiState.syncMetadata,
      savedPassphraseHint = uiState.savedPassphraseHint,
      isSyncing = isCurrentlySyncing,
      onEditInstitution = { organization ->
        showSettingsSheet = false
        editingInstitutionId = organization.institutionId
      },
      onEditAccount = { account ->
        showSettingsSheet = false
        editingAccountId = account.id
      },
      onSetAccountHidden = onSetAccountHidden,
      onRemoveOrganization = onRemoveOrganization,
      onDismiss = { showSettingsSheet = false },
      onSetupSync = onSetupSync,
      onPickLocalFolder = onPickLocalFolder,
      onUnlinkLocalFolder = onUnlinkLocalFolder,
      onConnectDrive = onConnectDrive,
      onDisconnectDrive = onDisconnectDrive,
      onOpenProviderFlow = { provider ->
        showSettingsSheet = false
        openProviderFlow(provider)
      },
    )
  }

  editingInstitution?.let { organization ->
    val linkedPackage =
      organization.accountIds.firstNotNullOfOrNull {
        uiState.linkedApps[it]?.takeIf { packageName -> packageName.isNotBlank() }
      }
    EditInstitutionSheet(
      organization = organization,
      linkedAppName =
        (organization.destination as? InstitutionDestination.App)?.packageName?.let {
          appLabelFor(context, it) ?: it
        } ?: linkedPackage?.let { appLabelFor(context, it) ?: it },
      onDismiss = { editingInstitutionId = null },
      onRenameInstitution = { org, newName ->
        onRenameInstitution(org.connectionId, org.institutionId, org.institutionName, newName)
      },
      onUpdateInstitutionImage = onUpdateInstitutionImage,
      onSaveDestination = { org, destination ->
        onSetInstitutionDestination(org.institutionId, destination)
      },
      onLinkApp = {
        if (organization.accountIds.isNotEmpty()) {
          reopenInstitutionIdOnPickerClose = organization.institutionId
          editingInstitutionId = null
          onLoadInstalledApps { apps ->
            appPickerFromSettings = true
            availableAppsForPicker = apps
            pendingAppPicker = organization.accountIds to organization.institutionName
          }
        }
      },
      onOpenApp = { packageName ->
        if (launchApp(context, packageName)) {
          editingInstitutionId = null
        } else {
          reopenInstitutionIdOnPickerClose = organization.institutionId
          editingInstitutionId = null
          onLoadInstalledApps { apps ->
            appPickerFromSettings = true
            availableAppsForPicker = apps
            pendingAppPicker = organization.accountIds to organization.institutionName
          }
        }
      },
      onOpenWebsite = { org ->
        editingInstitutionId = null
        (org.destination as? InstitutionDestination.Website)?.url?.let(onOpenWebsite)
      },
    )
  }

  pendingAppPicker?.let { (accountIds, title) ->
    AppPickerSheet(
      institutionName = title,
      installedApps = availableAppsForPicker,
      currentPackageName =
        accountIds.firstNotNullOfOrNull { uiState.linkedApps[it]?.takeIf { pkg -> pkg.isNotBlank() } },
      onSelectApp = { pkg ->
        onLinkApp(accountIds, pkg, !appPickerFromSettings)
        pendingAppPicker = null
        reopenInstitutionIdOnPickerClose?.let { id ->
          editingInstitutionId = id
          reopenInstitutionIdOnPickerClose = null
        }
      },
      onClearApp = {
        onClearLinkedApp(accountIds)
        pendingAppPicker = null
        reopenInstitutionIdOnPickerClose?.let { id ->
          editingInstitutionId = id
          reopenInstitutionIdOnPickerClose = null
        }
      },
      onDismiss = {
        pendingAppPicker = null
        reopenInstitutionIdOnPickerClose?.let { id ->
          editingInstitutionId = id
          reopenInstitutionIdOnPickerClose = null
        }
      },
    )
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PullToRefreshSyncIndicator(
  state: PullToRefreshState,
  isRefreshing: Boolean,
  modifier: Modifier = Modifier,
) {
  val isVisible by remember(state, isRefreshing) {
    derivedStateOf { isRefreshing || state.distanceFraction > 0f }
  }
  if (isVisible) {
    Box(
      modifier =
        modifier
          .graphicsLayer {
            val growth = state.distanceFraction.coerceIn(0f, 1f)
            scaleX = growth
            scaleY = growth
            alpha = growth
          }
          .testTag("pull_to_refresh_indicator"),
      contentAlignment = Alignment.Center,
    ) {
      ScallopedSyncIndicator(modifier = Modifier.testTag("sync_scalloped_indicator"))
    }
  }
}

@Composable
private fun CategoryPagerPage(
  section: DashboardSection,
  groupByCategory: Map<AccountCategory, CategoryGroup>,
  institutions: List<InstitutionItem>,
  hasAnyAccounts: Boolean,
  isLoading: Boolean,
  onAccountClick: (AccountItem) -> Unit,
  onAddClick: () -> Unit,
  onImportClick: () -> Unit,
  onEditInstitution: (InstitutionItem) -> Unit,
) {
  val populatedGroups =
    section.categories
      .asSequence()
      .mapNotNull { groupByCategory[it] }
      .filter { it.accounts.isNotEmpty() }
      .toList()
  val navBarBottomPadding = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

  LazyColumn(
    modifier = Modifier.fillMaxSize().widthIn(max = 600.dp).testTag("pager_page_${section.name}"),
    contentPadding =
      PaddingValues(
        start = 20.dp,
        end = 20.dp,
        top = 16.dp,
        bottom = 96.dp + navBarBottomPadding,
      ),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    if (populatedGroups.isNotEmpty()) {
      items(populatedGroups, key = { "section_${it.category.name}" }) { group ->
        CategoryGroupSection(
          group = group,
          institutions = institutions,
          onAccountClick = onAccountClick,
          onEditInstitution = onEditInstitution,
        )
      }
    } else if (!isLoading) {
      item(key = "empty_${section.name}") {
        CategoryEmptyCard(
          section = section,
          showImportAction = !hasAnyAccounts,
          onAddClick = onAddClick,
          onImportClick = onImportClick,
        )
      }
    }
  }
}
