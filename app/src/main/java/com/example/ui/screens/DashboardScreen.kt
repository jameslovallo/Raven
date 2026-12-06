package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.CreditCard
import androidx.compose.material.icons.rounded.HomeWork
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.AccountCategory
import com.example.data.model.AccountItem
import com.example.data.model.CategoryGroup
import com.example.data.model.formatCurrencyCents
import com.example.data.sync.PlaidProductFocus
import com.example.ui.PendingDriveAction
import com.example.ui.RavenUiState
import com.example.ui.components.InstitutionLogo
import com.example.ui.components.RavenEmblem
import kotlinx.coroutines.launch

private val SummaryRowTop =
  listOf(
    AccountCategory.CHECKING,
    AccountCategory.SAVINGS,
    AccountCategory.RETIREMENT,
  )

private val SummaryRowBottom =
  listOf(
    AccountCategory.CREDIT_CARDS,
    AccountCategory.LOANS_MORTGAGE,
  )

private val PagerCategories = SummaryRowTop + SummaryRowBottom

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(
  uiState: RavenUiState,
  onLaunchPlaidLink: (PlaidProductFocus) -> Unit,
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
  onDeleteAccount: (String) -> Unit,
  onPickLocalFolder: () -> Unit,
  onUnlinkLocalFolder: () -> Unit,
  onPushLocal: (String) -> Unit,
  onPullLocal: (String) -> Unit,
  onDriveSync: (PendingDriveAction, String) -> Unit,
  onClearMessages: () -> Unit,
) {
  val snackbarHostState = remember { SnackbarHostState() }
  val coroutineScope = rememberCoroutineScope()
  val pagerState = rememberPagerState(initialPage = 0, pageCount = { PagerCategories.size })
  val selectedPageIndex = pagerState.targetPage

  var showAddSheet by remember { mutableStateOf(false) }
  var showSyncSheet by remember { mutableStateOf(false) }
  var editingAccount by remember { mutableStateOf<AccountItem?>(null) }

  LaunchedEffect(uiState.statusMessage, uiState.errorMessage) {
    val msg = uiState.errorMessage ?: uiState.statusMessage
    if (msg != null) {
      snackbarHostState.showSnackbar(msg)
      onClearMessages()
    }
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
            containerColor = MaterialTheme.colorScheme.background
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
            text = formatCurrencyCents(uiState.netBalanceCents),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.testTag("header_net_worth"),
          )
        },
        actions = {
          FilledTonalIconButton(
            onClick = { showSyncSheet = true },
            colors =
              IconButtonDefaults.filledTonalIconButtonColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                contentColor = MaterialTheme.colorScheme.onSurface,
              ),
            modifier = Modifier.padding(end = 8.dp).testTag("sync_sheet_button"),
          ) {
            Icon(
              imageVector = Icons.Rounded.CloudSync,
              contentDescription = stringResource(R.string.cd_sync_settings),
            )
          }
        },
      )
    },
    bottomBar = {
      CapsulePagerBottomNav(
        selectedIndex = selectedPageIndex,
        onSelectCategory = { index ->
          coroutineScope.launch { pagerState.animateScrollToPage(index) }
        },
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
          onSelectCategory = { index ->
            coroutineScope.launch { pagerState.animateScrollToPage(index) }
          },
          modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
        )

        Spacer(modifier = Modifier.height(6.dp))

        HorizontalPager(
          state = pagerState,
          modifier = Modifier.fillMaxWidth().weight(1f).testTag("category_pager"),
        ) { pageIndex ->
          val category = PagerCategories[pageIndex]
          val group = groupByCategory[category]
          CategoryPagerPage(
            category = category,
            group = group,
            hasAnyAccounts = uiState.accounts.isNotEmpty(),
            isLoading = uiState.isLoading,
            onAccountClick = { account -> editingAccount = account },
            onAddClick = { showAddSheet = true },
            onImportClick = { showSyncSheet = true },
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
      onConnectSimpleFin = onConnectSimpleFin,
      onSaveManualAccount = { instId, instName, label, category, balanceCents ->
        onAddManualAccount(instId, instName, label, category, balanceCents)
        showAddSheet = false
      },
    )
  }

  editingAccount?.let { selected ->
    EditAccountSheet(
      account = selected,
      onDismiss = { editingAccount = null },
      onUpdate = { id, name, label, category, cents ->
        onUpdateAccount(id, name, label, category, cents)
        editingAccount = null
      },
      onDelete = { id ->
        onDeleteAccount(id)
        editingAccount = null
      },
    )
  }

  if (showSyncSheet) {
    SyncSheet(
      syncMetadata = uiState.syncMetadata,
      liveConnectionCount = uiState.connections.size,
      savedPassphraseHint = uiState.savedPassphraseHint,
      isSyncing = uiState.isSyncing,
      onDismiss = { showSyncSheet = false },
      onPickLocalFolder = onPickLocalFolder,
      onUnlinkLocalFolder = onUnlinkLocalFolder,
      onPushLocal = onPushLocal,
      onPullLocal = onPullLocal,
      onDriveSync = onDriveSync,
    )
  }
}

@Composable
private fun AccountTypeSummaryGrid(
  groupByCategory: Map<AccountCategory, CategoryGroup>,
  onSelectCategory: (Int) -> Unit,
  modifier: Modifier = Modifier,
) {
  Column(
    modifier = modifier.fillMaxWidth().testTag("account_type_grid"),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    // Row 1: Checking, Savings, Retirement
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      SummaryRowTop.forEach { category ->
        val pageIndex = PagerCategories.indexOf(category)
        val sumCents = groupByCategory[category]?.categorySumCents ?: 0L
        SummaryTypeCard(
          category = category,
          sumCents = sumCents,
          compact = true,
          onClick = { onSelectCategory(pageIndex) },
          modifier = Modifier.weight(1f),
        )
      }
    }

    // Row 2: Credit Cards, Loans
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      SummaryRowBottom.forEach { category ->
        val pageIndex = PagerCategories.indexOf(category)
        val sumCents = groupByCategory[category]?.categorySumCents ?: 0L
        SummaryTypeCard(
          category = category,
          sumCents = sumCents,
          compact = false,
          onClick = { onSelectCategory(pageIndex) },
          modifier = Modifier.weight(1f),
        )
      }
    }
  }
}

@Composable
private fun SummaryTypeCard(
  category: AccountCategory,
  sumCents: Long,
  compact: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val shape = RoundedCornerShape(if (compact) 18.dp else 20.dp)
  val iconSize = if (compact) 16.dp else 18.dp
  val labelStyle =
    if (compact) MaterialTheme.typography.labelMedium else MaterialTheme.typography.labelLarge
  val balanceStyle =
    if (compact) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleLarge

  Surface(
    shape = shape,
    color = MaterialTheme.colorScheme.surfaceContainerLow,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
    modifier =
      modifier
        .clip(shape)
        .clickable(onClick = onClick)
        .testTag("account_type_card_${category.name}"),
  ) {
    Column(
      modifier =
        Modifier.fillMaxWidth()
          .padding(
            horizontal = if (compact) 10.dp else 14.dp,
            vertical = if (compact) 12.dp else 14.dp,
          ),
      verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      Icon(
        imageVector = category.icon(),
        contentDescription = null,
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.size(iconSize),
      )
      Spacer(modifier = Modifier.height(2.dp))
      Text(
        text = category.shortDisplayName(),
        style = labelStyle,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      Text(
        text = formatCurrencyCents(sumCents),
        style = balanceStyle,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSurface,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.testTag("account_type_sum_${category.name}"),
      )
    }
  }
}

@Composable
private fun CategoryPagerPage(
  category: AccountCategory,
  group: CategoryGroup?,
  hasAnyAccounts: Boolean,
  isLoading: Boolean,
  onAccountClick: (AccountItem) -> Unit,
  onAddClick: () -> Unit,
  onImportClick: () -> Unit,
) {
  LazyColumn(
    modifier = Modifier.fillMaxSize().testTag("pager_page_${category.name}"),
    contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 6.dp, bottom = 16.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    if (group != null && group.accounts.isNotEmpty()) {
      item(key = "section_${category.name}") {
        CategoryGroupSection(group = group, onAccountClick = onAccountClick)
      }
    } else if (!isLoading) {
      item(key = "empty_${category.name}") {
        CategoryEmptyCard(
          category = category,
          showImportAction = !hasAnyAccounts,
          onAddClick = onAddClick,
          onImportClick = onImportClick,
        )
      }
    }
  }
}

@Composable
private fun CategoryGroupSection(
  group: CategoryGroup,
  onAccountClick: (AccountItem) -> Unit,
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
        modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = group.category.displayName,
          style = MaterialTheme.typography.titleSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.testTag("category_header_${group.category.name}"),
        )
        Text(
          text = formatCurrencyCents(group.categorySumCents),
          style = MaterialTheme.typography.titleMedium,
          color = MaterialTheme.colorScheme.onSurface,
          modifier = Modifier.testTag("category_sum_${group.category.name}"),
        )
      }

      // Extremely minimal rows: ONLY institution logo and balance
      Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(modifier = Modifier.fillMaxWidth()) {
          group.accounts.forEachIndexed { index, account ->
            val accessibleLabel =
              buildString {
                append(account.institutionName)
                if (account.accountLabel.isNotBlank()) {
                  append(" ")
                  append(account.accountLabel)
                }
              }
            Row(
              modifier =
                Modifier.fillMaxWidth()
                  .clickable { onAccountClick(account) }
                  .padding(horizontal = 16.dp, vertical = 12.dp)
                  .testTag("account_row_${account.id}"),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              InstitutionLogo(
                institutionId = account.institutionId,
                institutionName = account.institutionName,
                size = 42.dp,
                accessibilityLabel = accessibleLabel,
              )

              Text(
                text =
                  formatCurrencyCents(
                    cents = account.balanceCents,
                    currencyCode = account.currency,
                    showNegativeSign = account.category.isLiability,
                  ),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.testTag("account_balance_${account.id}"),
              )
            }

            if (index < group.accounts.lastIndex) {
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

@Composable
private fun CategoryEmptyCard(
  category: AccountCategory,
  showImportAction: Boolean,
  onAddClick: () -> Unit,
  onImportClick: () -> Unit,
) {
  Surface(
    shape = RoundedCornerShape(24.dp),
    color = MaterialTheme.colorScheme.surfaceContainerLow,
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
            imageVector = category.icon(),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.size(26.dp),
          )
        }
      }
      Spacer(modifier = Modifier.height(14.dp))
      Text(
        text = "No ${category.displayName.lowercase()} accounts",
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
  onSelectCategory: (Int) -> Unit,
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
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shadowElevation = 3.dp,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
        modifier = Modifier.weight(1f).testTag("bottom_capsule_nav"),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(4.dp),
          horizontalArrangement = Arrangement.spacedBy(2.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          PagerCategories.forEachIndexed { index, category ->
            val isSelected = selectedIndex == index
            val pillColor =
              if (isSelected) MaterialTheme.colorScheme.onSurface else Color.Transparent
            val contentColor =
              if (isSelected) {
                MaterialTheme.colorScheme.surface
              } else {
                MaterialTheme.colorScheme.onSurfaceVariant
              }

            Surface(
              shape = CircleShape,
              color = pillColor,
              modifier =
                Modifier.weight(1f)
                  .height(48.dp)
                  .clip(CircleShape)
                  .clickable { onSelectCategory(index) }
                  .testTag("nav_category_${category.name}"),
            ) {
              Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
              ) {
                Icon(
                  imageVector = category.icon(),
                  contentDescription = category.displayName,
                  tint = contentColor,
                  modifier = Modifier.size(20.dp),
                )
              }
            }
          }
        }
      }

      Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.onSurface,
        shadowElevation = 3.dp,
        modifier =
          Modifier.size(56.dp)
            .clip(CircleShape)
            .clickable(onClick = onAddClick)
            .testTag("add_account_nav_button"),
      ) {
        Box(contentAlignment = Alignment.Center) {
          Icon(
            imageVector = Icons.Rounded.Add,
            contentDescription = stringResource(R.string.cd_add_account),
            tint = MaterialTheme.colorScheme.surface,
            modifier = Modifier.size(24.dp),
          )
        }
      }
    }
  }
}

private fun AccountCategory.shortDisplayName(): String {
  return when (this) {
    AccountCategory.CHECKING -> "Checking"
    AccountCategory.SAVINGS -> "Savings"
    AccountCategory.CREDIT_CARDS -> "Credit Cards"
    AccountCategory.LOANS_MORTGAGE -> "Loans"
    AccountCategory.RETIREMENT -> "Retirement"
  }
}

private fun AccountCategory.icon(): ImageVector {
  return when (this) {
    AccountCategory.CHECKING -> Icons.Rounded.AccountBalance
    AccountCategory.SAVINGS -> Icons.Rounded.Savings
    AccountCategory.CREDIT_CARDS -> Icons.Rounded.CreditCard
    AccountCategory.LOANS_MORTGAGE -> Icons.Rounded.HomeWork
    AccountCategory.RETIREMENT -> Icons.Rounded.TrendingUp
  }
}
