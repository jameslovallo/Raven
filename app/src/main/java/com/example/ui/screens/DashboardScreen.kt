package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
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
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CreditCard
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
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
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
import com.example.ui.RavenUiState
import com.example.ui.components.AppInfo
import com.example.ui.components.InstitutionLogo
import com.example.ui.components.RavenEmblem
import com.example.ui.theme.RavenTonalRoles
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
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
  onConnectSimpleFin: (String) -> Unit,
  onRefreshLiveBalances: () -> Unit,
  onAddManualAccount: (
    title: String,
    category: AccountCategory,
    imageUrl: String?,
    websiteUrl: String,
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
  // Pull-to-refresh only tracks the initial pull gesture and snaps right back so the overlay
  // never lingers on screen; ongoing progress appears via ScallopedSyncIndicator in the top bar.
  var pullRefreshing by remember { mutableStateOf(false) }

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
          FilledTonalIconButton(
            onClick = { showSettingsSheet = true },
            colors =
              IconButtonDefaults.filledTonalIconButtonColors(
                containerColor = RavenTonalRoles.elevatedControl(),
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

        // Lower Google Messages-style rounded sheet extending to the bottom edge behind the capsule nav.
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
                )
              }
            }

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
      onCreateManualAccount = { title, category, imageUrl, websiteUrl ->
        onAddManualAccount(title, category, imageUrl, websiteUrl)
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
      linkedApps = uiState.linkedApps,
      onChooseLinkedApp = { accountIds, institutionName ->
        onLoadInstalledApps { apps ->
          appPickerFromSettings = true
          availableAppsForPicker = apps
          pendingAppPicker = accountIds to institutionName
        }
      },
      onOpenAccountSettings = { account -> editingAccount = account },
      onRemoveOrganization = onRemoveOrganization,
      onDismiss = { showSettingsSheet = false },
      onSetupSync = onSetupSync,
      onPickLocalFolder = onPickLocalFolder,
      onUnlinkLocalFolder = onUnlinkLocalFolder,
      onConnectDrive = onConnectDrive,
      onDisconnectDrive = onDisconnectDrive,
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
private fun ScallopedSyncIndicator(modifier: Modifier = Modifier) {
  val infiniteTransition = rememberInfiniteTransition(label = "scalloped_sync")
  val rotation by
    infiniteTransition.animateFloat(
      initialValue = 0f,
      targetValue = 360f,
      animationSpec =
        infiniteRepeatable(
          animation = tween(durationMillis = 2400, easing = LinearEasing),
          repeatMode = RepeatMode.Restart,
        ),
      label = "scalloped_rotation",
    )
  val badgeColor = MaterialTheme.colorScheme.primaryContainer
  val innerDotColor = MaterialTheme.colorScheme.onPrimaryContainer

  Box(
    modifier =
      modifier.size(40.dp).semantics { contentDescription = "Syncing" },
    contentAlignment = Alignment.Center,
  ) {
    Canvas(modifier = Modifier.size(30.dp)) {
      val radius = size.minDimension / 2f
      val center = this.center
      val lobes = 8
      val steps = 96
      val path = Path()
      for (i in 0 until steps) {
        val angle = (2.0 * PI * i) / steps
        val r = radius * (0.86f + 0.14f * cos(lobes * angle).toFloat())
        val x = center.x + r * cos(angle).toFloat()
        val y = center.y + r * sin(angle).toFloat()
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
      }
      path.close()
      rotate(degrees = rotation, pivot = center) {
        drawPath(path = path, color = badgeColor)
        drawCircle(
          color = innerDotColor.copy(alpha = 0.25f),
          radius = radius * 0.36f,
          center = center,
        )
        drawCircle(
          color = innerDotColor,
          radius = radius * 0.14f,
          center = center.copy(x = center.x + radius * 0.32f),
        )
      }
    }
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
    color = RavenTonalRoles.topBackdropCard(),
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
        modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 6.dp),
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

      // One card per institution, sorted alphabetically, so accounts from different institutions
      // never share an element. The logo and institution name appear once per card.
      val institutionGroups =
        group.accounts
          .groupBy { it.institutionId to it.institutionName }
          .values
          .sortedWith(
            compareBy({ it.first().institutionName.lowercase() }, { it.first().institutionId })
          )

      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        institutionGroups.forEach { accounts ->
          val institution = accounts.first()
          Surface(
            shape = RoundedCornerShape(22.dp),
            color = RavenTonalRoles.lowerSheetCard(),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(modifier = Modifier.fillMaxWidth()) {
              Row(
                modifier =
                  Modifier.fillMaxWidth()
                    .clickable {
                      // Manual accounts open their website instead of a linked app.
                      if (accounts.all { it.provider == SyncProvider.MANUAL }) {
                        onOpenManualBrowser(accounts.first().id)
                        return@clickable
                      }
                      val brand =
                        InstitutionCatalog.findById(institution.institutionId)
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
                    .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 10.dp),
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
                val bottomPadding = if (accountIndex == accounts.lastIndex) 16.dp else 10.dp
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
                      .padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = bottomPadding)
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
    color = RavenTonalRoles.lowerSheetCard(),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 28.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      Surface(
        shape = CircleShape,
        color = RavenTonalRoles.elevatedControl(),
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
        color = RavenTonalRoles.elevatedControl(),
        shadowElevation = 4.dp,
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
        elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 3.dp),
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
