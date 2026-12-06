package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CreditCard
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.HomeWork
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.AccountCategory
import com.example.data.model.AccountItem
import com.example.data.model.CategoryGroup
import com.example.data.model.DashboardSection
import com.example.data.model.InstitutionCatalog
import com.example.data.model.SyncProvider
import com.example.data.model.formatCurrencyCents
import com.example.data.sync.PlaidProductFocus
import com.example.ui.PendingDriveAction
import com.example.ui.RavenUiState
import com.example.ui.components.AppInfo
import com.example.ui.components.InstitutionLogo
import com.example.ui.components.RavenEmblem
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

private val SummaryRowTop =
  listOf(
    DashboardSection.BANKING,
    DashboardSection.RETIREMENT,
  )

private val SummaryRowBottom =
  listOf(
    DashboardSection.CREDIT_CARDS,
    DashboardSection.LOANS_MORTGAGE,
  )

private val PagerSections = SummaryRowTop + SummaryRowBottom

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(
  uiState: RavenUiState,
  onSelectSection: (DashboardSection) -> Unit,
  onLaunchPlaidLink: (PlaidProductFocus) -> Unit,
  onStartHostedPlaid: (
    focus: PlaidProductFocus,
    onReady: (String) -> Unit,
    onUnavailable: () -> Unit,
    onFinished: () -> Unit,
  ) -> Unit,
  onCancelHostedPlaid: () -> Unit,
  onConnectSimpleFin: (String) -> Unit,
  onRefreshLiveBalances: () -> Unit,
  onAddManualAccount: (
    institutionId: String,
    institutionName: String,
    accountLabel: String,
    category: AccountCategory,
    balanceCents: Long,
  ) -> Unit,
  onUpdateAccount: (
    accountId: String,
    institutionName: String,
    accountLabel: String,
    category: AccountCategory,
    balanceCents: Long,
  ) -> Unit,
  onRenameAccount: (accountId: String, newName: String) -> Unit,
  onSetAccountHidden: (accountId: String, hidden: Boolean) -> Unit,
  onPickLocalFolder: () -> Unit,
  onUnlinkLocalFolder: () -> Unit,
  onPushLocal: (String) -> Unit,
  onPullLocal: (String) -> Unit,
  onDriveSync: (PendingDriveAction, String) -> Unit,
  onClearMessages: () -> Unit,
  onHandleInstitutionClick: (List<String>, String, String?, (List<AppInfo>) -> Unit) -> Unit,
  onLinkApp: (accountIds: List<String>, packageName: String, launch: Boolean) -> Unit,
  onClearLinkedApp: (accountIds: List<String>) -> Unit,
  onLoadInstalledApps: ((List<AppInfo>) -> Unit) -> Unit,
  onOpenManualBrowser: (accountId: String?) -> Unit,
  onSaveManualSettings: (
    accountId: String,
    websiteUrl: String?,
    paymentDayOfMonth: Int?,
    resetBalanceLocation: Boolean,
  ) -> Unit,
) {
  val snackbarHostState = remember { SnackbarHostState() }
  val coroutineScope = rememberCoroutineScope()
  val selectedGlobalIndex = PagerSections.indexOf(uiState.selectedSection).coerceAtLeast(0)
  val pagerState =
    rememberPagerState(initialPage = selectedGlobalIndex, pageCount = { PagerSections.size })

  var showAddSheet by remember { mutableStateOf(false) }
  var showSettingsSheet by remember { mutableStateOf(false) }
  var editingAccount by remember { mutableStateOf<AccountItem?>(null) }
  // Account ids the picker will assign to, plus the name shown in its title.
  var pendingAppPicker by remember { mutableStateOf<Pair<List<String>, String>?>(null) }
  // True when the picker was opened from Settings (assign only) rather than by tapping a header.
  var appPickerFromSettings by remember { mutableStateOf(false) }
  var availableAppsForPicker by remember { mutableStateOf<List<AppInfo>>(emptyList()) }

  val currentSelectedSection by rememberUpdatedState(uiState.selectedSection)

  // Sync user horizontal swipe back into global display state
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

  // Sync global display state changes to pager position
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

  Scaffold(
    contentWindowInsets = WindowInsets.safeDrawing,
    containerColor = MaterialTheme.colorScheme.background,
    snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
    topBar = {
      TopAppBar(
        colors =
          TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.background,
          ),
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
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.testTag("header_net_worth"),
          )
        },
        actions = {
          FilledTonalIconButton(
            onClick = { showSettingsSheet = true },
            colors =
              IconButtonDefaults.filledTonalIconButtonColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                contentColor = MaterialTheme.colorScheme.onSurface,
              ),
            modifier = Modifier.padding(end = 8.dp).testTag("settings_button"),
          ) {
            Icon(
              imageVector = Icons.Outlined.Settings,
              contentDescription = "Settings",
            )
          }
        },
      )
    },
    bottomBar = {
      CapsulePagerBottomNav(
        selectedIndex = selectedGlobalIndex,
        pagerState = pagerState,
        onSelectSection = selectAndScroll,
        onAddClick = { showAddSheet = true },
      )
    },
  ) { innerPadding ->
    PullToRefreshBox(
      isRefreshing = uiState.isRefreshingBalances,
      onRefresh = onRefreshLiveBalances,
      modifier = Modifier.fillMaxSize().padding(innerPadding),
      contentAlignment = Alignment.TopCenter,
    ) {
      Column(
        modifier = Modifier.fillMaxSize().widthIn(max = 600.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
      ) {
        AccountTypeSummaryGrid(
          groupByCategory = groupByCategory,
          onSelectSection = selectAndScroll,
          modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
        )

        Spacer(modifier = Modifier.height(6.dp))

        HorizontalPager(
          state = pagerState,
          modifier = Modifier.fillMaxWidth().weight(1f).testTag("category_pager"),
        ) { pageIndex ->
          val section = PagerSections[pageIndex]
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
          )
        }
      }
    }
  }

  if (showAddSheet) {
    AddAccountSheet(
      isPlaidConfigured = uiState.isPlaidConfigured,
      isSyncing = uiState.isSyncing,
      onDismiss = { showAddSheet = false },
      onLaunchPlaidLink = onLaunchPlaidLink,
      onStartHostedPlaid = onStartHostedPlaid,
      onCancelHostedPlaid = onCancelHostedPlaid,
      onConnectSimpleFin = onConnectSimpleFin,
      onOpenManualBrowser = { onOpenManualBrowser(null) },
      onSaveManualAccount = { instId, instName, label, category, balanceCents ->
        onAddManualAccount(instId, instName, label, category, balanceCents)
        showAddSheet = false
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
      onHide = { id ->
        onSetAccountHidden(id, true)
        editingAccount = null
      },
      onSaveManualSettings = onSaveManualSettings,
      onOpenWebsite = { id ->
        editingAccount = null
        onOpenManualBrowser(id)
      },
    )
  }

  if (showSettingsSheet) {
    SettingsSheet(
      accounts = uiState.accounts,
      syncMetadata = uiState.syncMetadata,
      liveConnectionCount = uiState.connections.size,
      savedPassphraseHint = uiState.savedPassphraseHint,
      isSyncing = uiState.isSyncing,
      linkedApps = uiState.linkedApps,
      onChooseLinkedApp = { accountId, accountName ->
        onLoadInstalledApps { apps ->
          appPickerFromSettings = true
          availableAppsForPicker = apps
          pendingAppPicker = listOf(accountId) to accountName
        }
      },
      onRenameAccount = onRenameAccount,
      onOpenAccountSettings = { account -> editingAccount = account },
      onSetAccountHidden = onSetAccountHidden,
      onDismiss = { showSettingsSheet = false },
      onPickLocalFolder = onPickLocalFolder,
      onUnlinkLocalFolder = onUnlinkLocalFolder,
      onPushLocal = onPushLocal,
      onPullLocal = onPullLocal,
      onDriveSync = onDriveSync,
    )
  }

  pendingAppPicker?.let { (accountIds, title) ->
    AppPickerSheet(
      institutionName = title,
      installedApps = availableAppsForPicker,
      currentPackageName =
        accountIds.firstNotNullOfOrNull { uiState.linkedApps[it]?.takeIf { pkg -> pkg.isNotBlank() } },
      onSelectApp = { pkg ->
        // From Settings we only assign; from a header tap we assign and open the app.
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
private fun AccountTypeSummaryGrid(
  groupByCategory: Map<AccountCategory, CategoryGroup>,
  onSelectSection: (Int) -> Unit,
  modifier: Modifier = Modifier,
) {
  Column(
    modifier = modifier.fillMaxWidth().testTag("account_type_grid"),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    // Row 1: Banking, Retirement
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      SummaryRowTop.forEach { section ->
        val pageIndex = PagerSections.indexOf(section)
        SummaryTypeCard(
          section = section,
          sumCents = section.totalCents(groupByCategory),
          onClick = { onSelectSection(pageIndex) },
          modifier = Modifier.weight(1f),
        )
      }
    }

    // Row 2: Credit Cards, Loans
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      SummaryRowBottom.forEach { section ->
        val pageIndex = PagerSections.indexOf(section)
        SummaryTypeCard(
          section = section,
          sumCents = section.totalCents(groupByCategory),
          onClick = { onSelectSection(pageIndex) },
          modifier = Modifier.weight(1f),
        )
      }
    }
  }
}

@Composable
private fun SummaryTypeCard(
  section: DashboardSection,
  sumCents: Long,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val shape = RoundedCornerShape(20.dp)

  Surface(
    shape = shape,
    color = MaterialTheme.colorScheme.surfaceContainerLow,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
    modifier =
      modifier
        .clip(shape)
        .clickable(onClick = onClick)
        .testTag("account_type_card_${section.name}"),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 14.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Icon(
          imageVector = section.icon(),
          contentDescription = null,
          tint = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.size(24.dp),
        )
        Text(
          text = section.shortDisplayName,
          style = MaterialTheme.typography.titleMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
      Text(
        text = formatCurrencyCents(sumCents, wholeDollars = true),
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSurface,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.testTag("account_type_sum_${section.name}"),
      )
    }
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
) {
  val populatedGroups =
    section.categories
      .asSequence()
      .mapNotNull { groupByCategory[it] }
      .filter { it.accounts.isNotEmpty() }
      .toList()

  LazyColumn(
    modifier = Modifier.fillMaxSize().testTag("pager_page_${section.name}"),
    contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 6.dp, bottom = 16.dp),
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

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CategoryGroupSection(
  group: CategoryGroup,
  linkedApps: Map<String, String>,
  onAccountClick: (AccountItem) -> Unit,
  onHandleInstitutionClick: (List<String>, String, String?, (List<AppInfo>) -> Unit) -> Unit,
  onOpenManualBrowser: (String?) -> Unit,
  onOpenAppPicker: (List<String>, String, List<AppInfo>) -> Unit,
) {
  AnimatedVisibility(
    visible = true,
    enter =
      fadeIn(animationSpec = spring(stiffness = Spring.StiffnessMediumLow)) +
        slideInVertically(
          animationSpec = spring(dampingRatio = Spring.DampingRatioLowBouncy)
        ) { it / 6 },
  ) {
    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Text(
          text = group.category.displayName,
          style = MaterialTheme.typography.titleLarge,
          fontWeight = FontWeight.Bold,
          color = MaterialTheme.colorScheme.onSurface,
          modifier = Modifier.alignByBaseline().testTag("category_header_${group.category.name}"),
        )
        Text(
          text = formatCurrencyCents(group.categorySumCents, wholeDollars = true),
          style = MaterialTheme.typography.titleMedium,
          color = MaterialTheme.colorScheme.onSurface,
          modifier = Modifier.alignByBaseline().testTag("category_sum_${group.category.name}"),
        )
      }

      // Group accounts by institution so the logo and institution name appear only once.
      val institutionGroups =
        group.accounts.groupBy { it.institutionId to it.institutionName }.values.toList()

      Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(modifier = Modifier.fillMaxWidth()) {
          institutionGroups.forEachIndexed { institutionIndex, accounts ->
            val institution = accounts.first()
            Row(
              modifier =
                Modifier.fillMaxWidth()
                  .clickable {
                    // Manual accounts open their website instead of a linked app.
                    if (accounts.all { it.provider == SyncProvider.MANUAL }) {
                      onOpenManualBrowser(accounts.first().id)
                      return@clickable
                    }
                    val brand = InstitutionCatalog.findById(institution.institutionId)
                      ?: InstitutionCatalog.matchByInstitutionName(institution.institutionName)
                    val accountIds = accounts.map { it.id }
                    onHandleInstitutionClick(
                      accountIds,
                      institution.institutionName,
                      brand?.domain,
                    ) { apps ->
                      onOpenAppPicker(accountIds, institution.institutionName, apps)
                    }
                  }
                  .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 12.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              InstitutionLogo(
                institutionId = institution.institutionId,
                institutionName = institution.institutionName,
                linkedPackageName =
                  accounts.firstNotNullOfOrNull { linkedApps[it.id]?.takeIf { pkg -> pkg.isNotBlank() } },
                size = 30.dp,
                logoBase64 = institution.logoBase64,
                logoUrl = institution.logoUrl,
              )
              Spacer(modifier = Modifier.width(10.dp))
              Text(
                text = institution.institutionName,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
              )
            }

            accounts.forEachIndexed { accountIndex, account ->
              val isLastItem =
                institutionIndex == institutionGroups.lastIndex &&
                  accountIndex == accounts.lastIndex
              val bottomPadding = if (isLastItem) 24.dp else 10.dp
              Row(
                modifier =
                  Modifier.fillMaxWidth()
                    .combinedClickable(
                      onClick = {
                        if (account.provider == SyncProvider.MANUAL) onOpenManualBrowser(account.id)
                        else onAccountClick(account)
                      },
                      onLongClick = { onAccountClick(account) },
                    )
                    .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = bottomPadding)
                    .testTag("account_row_${account.id}"),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Text(
                  text = account.accountLabel.ifBlank { account.category.displayName },
                  style = MaterialTheme.typography.bodyLarge,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                  modifier = Modifier.weight(1f),
                )
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                  text =
                    formatCurrencyCents(
                      cents = account.balanceCents,
                      currencyCode = account.currency,
                      showNegativeSign = account.category.isLiability,
                    ),
                  style = MaterialTheme.typography.titleMedium,
                  fontWeight = FontWeight.SemiBold,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                  modifier = Modifier.testTag("account_balance_${account.id}"),
                )
              }

              if (accountIndex < accounts.lastIndex) {
                HorizontalDivider(
                  modifier = Modifier.padding(horizontal = 16.dp),
                  color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
                )
              }
            }

            if (institutionIndex < institutionGroups.lastIndex) {
              HorizontalDivider(
                modifier = Modifier.padding(horizontal = 16.dp),
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
              )
            }
          }
        }
      }
    }
  }
}

@Composable
private fun CategoryEmptyCard(
  section: DashboardSection,
  showImportAction: Boolean,
  onAddClick: () -> Unit,
  onImportClick: () -> Unit,
) {
  Surface(
    shape = RoundedCornerShape(24.dp),
    color = MaterialTheme.colorScheme.surfaceContainerLow,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 28.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.size(56.dp),
      ) {
        Box(contentAlignment = Alignment.Center) {
          Icon(
            imageVector = section.icon(),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.size(26.dp),
          )
        }
      }
      Spacer(modifier = Modifier.height(14.dp))
      Text(
        text = "No accounts in ${section.displayName}",
        style = MaterialTheme.typography.titleMedium,
        textAlign = TextAlign.Center,
      )
      Spacer(modifier = Modifier.height(6.dp))
      Text(
        text = "Connect via Plaid or SimpleFIN, or add a balance manually.",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
      )
      Spacer(modifier = Modifier.height(18.dp))
      Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Button(
          onClick = onAddClick,
          shape = RoundedCornerShape(16.dp),
          modifier = Modifier.testTag("empty_add_button"),
        ) {
          Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(modifier = Modifier.width(6.dp))
          Text(stringResource(R.string.add_account_action))
        }
        if (showImportAction) {
          FilledTonalButton(
            onClick = onImportClick,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.testTag("empty_import_button"),
          ) {
            Text(stringResource(R.string.import_config_action))
          }
        }
      }
    }
  }
}

@Composable
private fun CapsulePagerBottomNav(
  selectedIndex: Int,
  pagerState: PagerState,
  onSelectSection: (Int) -> Unit,
  onAddClick: () -> Unit,
) {
  Box(
    modifier =
      Modifier.fillMaxWidth()
        .windowInsetsPadding(WindowInsets.navigationBars)
        .padding(horizontal = 14.dp, vertical = 10.dp),
    contentAlignment = Alignment.Center,
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().widthIn(max = 600.dp),
      horizontalArrangement = Arrangement.spacedBy(10.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shadowElevation = 3.dp,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
        modifier = Modifier.weight(1f).testTag("bottom_capsule_nav"),
      ) {
        BoxWithConstraints(modifier = Modifier.fillMaxWidth().padding(4.dp)) {
          val tabCount = PagerSections.size
          val slotWidth = maxWidth / tabCount
          val slotWidthPx = with(LocalDensity.current) { slotWidth.toPx() }

          // Continuous sliding pill synced to pagerState offset in the layout phase (zero recomposition lag)
          Box(
            modifier =
              Modifier.offset {
                  val fractionalPage =
                    (pagerState.currentPage + pagerState.currentPageOffsetFraction)
                      .coerceIn(0f, (tabCount - 1).toFloat())
                  IntOffset((slotWidthPx * fractionalPage).roundToInt(), 0)
                }
                .width(slotWidth)
                .height(48.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.secondaryContainer)
          )

          // Official Material 3 TabRow + Tab synced to global selectedIndex
          TabRow(
            selectedTabIndex = selectedIndex,
            containerColor = Color.Transparent,
            contentColor = MaterialTheme.colorScheme.onSurface,
            indicator = {},
            divider = {},
            modifier = Modifier.fillMaxWidth(),
          ) {
            PagerSections.forEachIndexed { index, section ->
              Tab(
                selected = selectedIndex == index,
                onClick = { onSelectSection(index) },
                modifier =
                  Modifier.height(48.dp)
                    .clip(CircleShape)
                    .testTag("nav_category_${section.name}"),
              ) {
                PagerTabIcon(
                  section = section,
                  index = index,
                  pagerState = pagerState,
                )
              }
            }
          }
        }
      }

      FloatingActionButton(
        onClick = onAddClick,
        shape = CircleShape,
        containerColor = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 2.dp),
        modifier = Modifier.size(56.dp).testTag("add_account_nav_button"),
      ) {
        Icon(
          imageVector = Icons.Rounded.Add,
          contentDescription = stringResource(R.string.cd_add_account),
          modifier = Modifier.size(24.dp),
        )
      }
    }
  }
}

@Composable
private fun PagerTabIcon(
  section: DashboardSection,
  index: Int,
  pagerState: PagerState,
) {
  val fractionalPage =
    (pagerState.currentPage + pagerState.currentPageOffsetFraction)
      .coerceIn(0f, (PagerSections.size - 1).toFloat())
  val distance = abs(fractionalPage - index).coerceIn(0f, 1f)
  val tint =
    lerp(
      MaterialTheme.colorScheme.onSecondaryContainer,
      MaterialTheme.colorScheme.onSurfaceVariant,
      distance,
    )

  Icon(
    imageVector = section.icon(),
    contentDescription = section.displayName,
    tint = tint,
    modifier = Modifier.size(20.dp),
  )
}

private fun DashboardSection.icon(): ImageVector {
  return when (this) {
    DashboardSection.BANKING -> Icons.Rounded.AccountBalance
    DashboardSection.RETIREMENT -> Icons.Rounded.Savings
    DashboardSection.CREDIT_CARDS -> Icons.Rounded.CreditCard
    DashboardSection.LOANS_MORTGAGE -> Icons.Rounded.HomeWork
  }
}
