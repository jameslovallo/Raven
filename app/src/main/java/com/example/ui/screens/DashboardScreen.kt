package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.material3.FloatingActionButton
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
          Column(verticalArrangement = Arrangement.Center) {
            Text(
              text = formatCurrencyCents(uiState.totalAssetsCents),
              style = MaterialTheme.typography.titleMedium,
              color = MaterialTheme.colorScheme.onBackground,
              modifier = Modifier.testTag("header_assets_amount"),
            )
            Text(
              text = "-${formatCurrencyCents(uiState.totalDebtsCents)}",
              style = MaterialTheme.typography.labelMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.testTag("header_debts_amount"),
            )
          }
        },
        actions = {
          FilledTonalIconButton(
            onClick = { showSyncSheet = true },
            colors =
              IconButtonDefaults.filledTonalIconButtonColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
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
    floatingActionButton = {
      FloatingActionButton(
        onClick = { showAddSheet = true },
        shape = RoundedCornerShape(20.dp),
        containerColor = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        modifier = Modifier.testTag("add_account_fab"),
      ) {
        Icon(
          imageVector = Icons.Rounded.Add,
          contentDescription = stringResource(R.string.cd_add_account),
        )
      }
    },
  ) { innerPadding ->
    PullToRefreshBox(
      isRefreshing = uiState.isRefreshingBalances,
      onRefresh = onRefreshLiveBalances,
      modifier = Modifier.fillMaxSize().padding(innerPadding),
      contentAlignment = Alignment.TopCenter,
    ) {
      LazyColumn(
        modifier = Modifier.fillMaxSize().widthIn(max = 600.dp),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
      ) {
        // Grid of account type cards with combined balances
        item(key = "account_type_grid") {
          AccountTypeGrid(
            categoryGroups = uiState.categoryGroups,
            onCategoryClick = { showAddSheet = true },
          )
        }

        if (!uiState.isLoading && uiState.categoryGroups.isEmpty()) {
          item(key = "empty_state") {
            EmptyDashboardCard(
              onAddClick = { showAddSheet = true },
              onImportClick = { showSyncSheet = true },
            )
          }
        } else {
          items(uiState.categoryGroups, key = { it.category.name }) { group ->
            CategoryGroupSection(
              group = group,
              onAccountClick = { account -> editingAccount = account },
            )
          }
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
private fun AccountTypeGrid(
  categoryGroups: List<CategoryGroup>,
  onCategoryClick: (AccountCategory) -> Unit,
) {
  val sumByCategory = remember(categoryGroups) {
    categoryGroups.associate { it.category to it.categorySumCents }
  }
  val rows = remember { AccountCategory.entries.chunked(2) }

  Column(
    modifier = Modifier.fillMaxWidth().testTag("account_type_grid"),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    rows.forEach { rowCategories ->
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        rowCategories.forEach { category ->
          val sumCents = sumByCategory[category] ?: 0L
          AccountTypeCard(
            category = category,
            sumCents = sumCents,
            onClick = { onCategoryClick(category) },
            modifier = Modifier.weight(1f),
          )
        }
      }
    }
  }
}

@Composable
private fun AccountTypeCard(
  category: AccountCategory,
  sumCents: Long,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val hasBalance = sumCents != 0L
  val containerColor =
    when {
      !hasBalance -> MaterialTheme.colorScheme.surfaceContainerLow
      category.isLiability -> MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.72f)
      else -> MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.78f)
    }
  val contentColor =
    when {
      !hasBalance -> MaterialTheme.colorScheme.onSurface
      category.isLiability -> MaterialTheme.colorScheme.onTertiaryContainer
      else -> MaterialTheme.colorScheme.onSecondaryContainer
    }
  val iconTint =
    when {
      !hasBalance -> MaterialTheme.colorScheme.onSurfaceVariant
      else -> contentColor
    }

  Surface(
    shape = RoundedCornerShape(22.dp),
    color = containerColor,
    tonalElevation = if (hasBalance) 1.dp else 0.dp,
    modifier =
      modifier
        .clickable(onClick = onClick)
        .testTag("account_type_card_${category.name}"),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Surface(
          shape = RoundedCornerShape(10.dp),
          color = MaterialTheme.colorScheme.surface.copy(alpha = 0.55f),
          modifier = Modifier.size(30.dp),
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(
              imageVector = category.icon(),
              contentDescription = null,
              tint = iconTint,
              modifier = Modifier.size(18.dp),
            )
          }
        }
        Text(
          text = category.displayName,
          style = MaterialTheme.typography.labelLarge,
          color = contentColor.copy(alpha = if (hasBalance) 0.88f else 0.72f),
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }

      Text(
        text = formatCurrencyCents(sumCents),
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.Bold,
        color = contentColor,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.testTag("account_type_sum_${category.name}"),
      )
    }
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
private fun EmptyDashboardCard(
  onAddClick: () -> Unit,
  onImportClick: () -> Unit,
) {
  Surface(
    shape = RoundedCornerShape(26.dp),
    color = MaterialTheme.colorScheme.surfaceContainerLow,
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 32.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.secondaryContainer,
        modifier = Modifier.size(64.dp),
      ) {
        Box(contentAlignment = Alignment.Center) {
          RavenEmblem(size = 32.dp, tint = MaterialTheme.colorScheme.onSecondaryContainer)
        }
      }
      Spacer(modifier = Modifier.height(16.dp))
      Text(
        text = stringResource(R.string.empty_title),
        style = MaterialTheme.typography.titleLarge,
        textAlign = TextAlign.Center,
      )
      Spacer(modifier = Modifier.height(6.dp))
      Text(
        text = "Connect institutions via Plaid or SimpleFIN, or import an encrypted YAML config.",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
      )
      Spacer(modifier = Modifier.height(20.dp))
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
