package com.example.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import com.example.data.model.ReminderFrequency
import com.example.data.model.formatCurrencyCents
import com.example.data.manual.ExperianAccountDraft
import com.example.data.sync.PlaidProductFocus
import com.example.ui.RavenUiState
import com.example.ui.browser.ExperianImportScreen
import com.example.ui.components.AccountTypeSummaryGrid
import com.example.ui.components.AppInfo
import com.example.ui.components.appLabelFor
import com.example.ui.components.CapsulePagerBottomNav
import com.example.ui.components.CategoryEmptyCard
import com.example.ui.components.CategoryGroupSection
import com.example.ui.components.PagerSections
import com.example.ui.components.RavenEmblem
import com.example.ui.components.ScallopedSyncIndicator
import com.example.ui.theme.RavenTonalRoles
import com.example.ui.screens.EditInstitutionSheet
import java.time.LocalDate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(
  uiState: RavenUiState,
  onSelectSection: (DashboardSection) -> Unit,
  onLaunchPlaidLink: (PlaidProductFocus) -> Unit,
  onConnectSimpleFin: (String) -> Unit,
  onRefreshLiveBalances: () -> Unit,
  onAddManualAccount: (
    title: String,
    accountLabel: String,
    category: AccountCategory,
    imageUri: Uri?,
    websiteUrl: String,
    reminderDate: LocalDate?,
    reminderFrequency: ReminderFrequency?,
  ) -> Unit,
  onUpdateAccount: (
    accountId: String,
    institutionName: String,
    accountLabel: String,
    category: AccountCategory,
    balanceCents: Long,
  ) -> Unit,
  onSetAccountHidden: (accountId: String, hidden: Boolean) -> Unit,
  onRemoveOrganization: (connectionId: String?, institutionId: String, institutionName: String) -> Unit,
  onUpdateInstitutionConfiguration: (
    organization: SettingsOrganization,
    institutionName: String,
    newImageUri: Uri?,
    clearUploadedImage: Boolean,
    websiteUrl: String?,
    updateWebsite: Boolean,
  ) -> Unit,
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
  onOpenManualBrowser: (accountId: String?) -> Unit,
  onSaveManualSettings: (
    accountId: String,
    websiteUrl: String?,
    reminderDate: LocalDate?,
    reminderFrequency: ReminderFrequency?,
    resetBalanceLocation: Boolean,
    newImageUri: Uri?,
    clearUploadedImage: Boolean,
  ) -> Unit,
  onImportExperianAccounts: (
    accounts: List<ExperianAccountDraft>,
    reminderDate: LocalDate?,
    reminderFrequency: ReminderFrequency?,
  ) -> Unit = { _, _, _ -> },
) {
  val context = LocalContext.current
  val snackbarHostState = remember { SnackbarHostState() }
  val coroutineScope = rememberCoroutineScope()
  val notificationPermissionLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
  val requestNotificationPermission: () -> Unit = {
    if (
      Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
        !PaymentReminders.canPostNotifications(context)
    ) {
      notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
  }
  val selectedGlobalIndex = PagerSections.indexOf(uiState.selectedSection).coerceAtLeast(0)
  val pagerState =
    rememberPagerState(initialPage = selectedGlobalIndex, pageCount = { PagerSections.size })

  var showAddSheet by remember { mutableStateOf(false) }
  var showExperianImport by remember { mutableStateOf(false) }
  var showSettingsSheet by remember { mutableStateOf(false) }
  var editingAccount by remember { mutableStateOf<AccountItem?>(null) }
  var editingInstitution by remember { mutableStateOf<SettingsOrganization?>(null) }
  var pendingAppPicker by remember { mutableStateOf<Pair<List<String>, String>?>(null) }
  var appPickerFromSettings by remember { mutableStateOf(false) }
  var availableAppsForPicker by remember { mutableStateOf<List<AppInfo>>(emptyList()) }
  var pullRefreshing by remember { mutableStateOf(false) }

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

  LaunchedEffect(pullRefreshing) {
    if (pullRefreshing) {
      pullRefreshing = false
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

  val topBackdrop = RavenTonalRoles.topBackdrop()
  val isCurrentlySyncing = uiState.isRefreshingBalances || uiState.isSyncing

  Scaffold(
    contentWindowInsets = WindowInsets(0, 0, 0, 0),
    containerColor = topBackdrop,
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
        colors = TopAppBarDefaults.topAppBarColors(containerColor = topBackdrop),
        navigationIcon = {
          Box(
            modifier = Modifier.padding(start = 12.dp, end = 4.dp).size(48.dp),
            contentAlignment = Alignment.Center,
          ) {
            RavenEmblem(size = 24.dp, tint = MaterialTheme.colorScheme.onBackground)
          }
        },
        title = {
          Text(
            text = formatCurrencyCents(uiState.netBalanceCents, wholeDollars = true),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground,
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
              tint = MaterialTheme.colorScheme.onBackground,
            )
          }
        },
      )
    },
  ) { innerPadding ->
    PullToRefreshBox(
      isRefreshing = pullRefreshing,
      onRefresh = {
        pullRefreshing = true
        onRefreshLiveBalances()
      },
      modifier = Modifier.fillMaxSize().padding(top = innerPadding.calculateTopPadding()),
      contentAlignment = Alignment.TopCenter,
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
                  linkedApps = uiState.linkedApps,
                  hasAnyAccounts = uiState.accounts.isNotEmpty(),
                  isLoading = uiState.isLoading,
                  onAccountClick = { account -> editingAccount = account },
                  onAddClick = { showAddSheet = true },
                  onImportClick = { showSettingsSheet = true },
                  onHandleInstitutionClick = onHandleInstitutionClick,
                  onOpenManualBrowser = onOpenManualBrowser,
                  onOpenAppPicker = { accountIds, title, apps ->
                    appPickerFromSettings = false
                    availableAppsForPicker = apps
                    pendingAppPicker = accountIds to title
                  },
                  onEditInstitution = { account ->
                    editingInstitution =
                      OrganizationLogic.buildSettingsOrganizations(uiState.accounts, uiState.connections)
                        .firstOrNull { account.id in it.accountIds }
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
                onAddClick = { showAddSheet = true },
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
      onDismiss = { showAddSheet = false },
      onLaunchPlaidLink = onLaunchPlaidLink,
      onConnectSimpleFin = onConnectSimpleFin,
      onCreateManualAccount = { title, accountLabel, category, imageUri, websiteUrl, reminderDate, reminderFreq ->
        onAddManualAccount(title, accountLabel, category, imageUri, websiteUrl, reminderDate, reminderFreq)
        showAddSheet = false
      },
      onRequestNotificationPermission = requestNotificationPermission,
      onStartExperianImport = {
        showAddSheet = false
        showExperianImport = true
      },
    )
  }

  if (showExperianImport) {
    ExperianImportScreen(
      existingAccounts = uiState.accounts,
      onClose = { showExperianImport = false },
      onImport = { accounts, reminderDate, reminderFrequency ->
        if (reminderDate != null) requestNotificationPermission()
        onImportExperianAccounts(accounts, reminderDate, reminderFrequency)
        showExperianImport = false
      },
    )
  }

  editingAccount?.let { selected ->
    EditAccountSheet(
      account = selected,
      linkedPackageName = uiState.linkedApps[selected.id]?.takeIf { it.isNotBlank() },
      onDismiss = { editingAccount = null },
      onUpdate = { id, name, label, category, cents ->
        onUpdateAccount(id, name, label, category, cents)
        editingAccount = null
      },
      onSetAccountHidden = { id, hidden ->
        onSetAccountHidden(id, hidden)
        editingAccount = null
      },
      onSaveManualSettings = onSaveManualSettings,
      onOpenWebsite = { id ->
        editingAccount = null
        onOpenManualBrowser(id)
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
      connections = uiState.connections,
      syncMetadata = uiState.syncMetadata,
      savedPassphraseHint = uiState.savedPassphraseHint,
      isSyncing = isCurrentlySyncing,
      onEditInstitution = { organization ->
        showSettingsSheet = false
        editingInstitution = organization
      },
      onEditAccount = { account ->
        showSettingsSheet = false
        editingAccount = account
      },
      onSetAccountHidden = onSetAccountHidden,
      onRemoveOrganization = onRemoveOrganization,
      onDismiss = { showSettingsSheet = false },
      onSetupSync = onSetupSync,
      onPickLocalFolder = onPickLocalFolder,
      onUnlinkLocalFolder = onUnlinkLocalFolder,
      onConnectDrive = onConnectDrive,
      onDisconnectDrive = onDisconnectDrive,
    )
  }

  editingInstitution?.let { organization ->
    val organizationAccounts = uiState.accounts.filter { it.id in organization.accountIds }
    val linkedPackage =
      organization.accountIds.firstNotNullOfOrNull {
        uiState.linkedApps[it]?.takeIf { packageName -> packageName.isNotBlank() }
      }
    EditInstitutionSheet(
      organization = organization,
      accounts = organizationAccounts,
      linkedAppName = linkedPackage?.let { appLabelFor(context, it) ?: it },
      onDismiss = { editingInstitution = null },
      onUpdate = { updatedOrganization, name, imageUri, clearImage, websiteUrl, updateWebsite ->
        onUpdateInstitutionConfiguration(
          updatedOrganization,
          name,
          imageUri,
          clearImage,
          websiteUrl,
          updateWebsite,
        )
        editingInstitution = null
      },
      onLinkApp = {
        if (organization.accountIds.isNotEmpty()) {
          onLoadInstalledApps { apps ->
            appPickerFromSettings = true
            availableAppsForPicker = apps
            pendingAppPicker = organization.accountIds to organization.institutionName
          }
        }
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
      },
      onClearApp = {
        onClearLinkedApp(accountIds)
        pendingAppPicker = null
      },
      onDismiss = { pendingAppPicker = null },
    )
  }
}

@Composable
private fun CategoryPagerPage(
  section: DashboardSection,
  groupByCategory: Map<AccountCategory, CategoryGroup>,
  linkedApps: Map<String, String>,
  hasAnyAccounts: Boolean,
  isLoading: Boolean,
  onAccountClick: (AccountItem) -> Unit,
  onAddClick: () -> Unit,
  onImportClick: () -> Unit,
  onHandleInstitutionClick: (List<String>, String, String?, (List<AppInfo>) -> Unit) -> Unit,
  onOpenManualBrowser: (String?) -> Unit,
  onOpenAppPicker: (List<String>, String, List<AppInfo>) -> Unit,
  onEditInstitution: (AccountItem) -> Unit,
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
          linkedApps = linkedApps,
          onAccountClick = onAccountClick,
          onHandleInstitutionClick = onHandleInstitutionClick,
          onOpenManualBrowser = onOpenManualBrowser,
          onOpenAppPicker = onOpenAppPicker,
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
