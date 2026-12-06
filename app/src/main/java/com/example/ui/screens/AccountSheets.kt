package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import com.example.ui.components.AppInfo
import com.example.ui.components.appLabelFor
import com.example.ui.components.drawableToImageBitmap
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import java.util.Locale
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.data.model.AccountCategory
import com.example.data.model.AccountItem
import com.example.data.model.InstitutionBrand
import com.example.data.model.InstitutionCatalog
import com.example.data.model.SyncMetadata
import com.example.data.model.SyncProvider
import com.example.data.sync.LocalFolderSyncManager
import com.example.data.sync.PlaidProductFocus
import com.example.ui.PendingDriveAction
import com.example.ui.components.InstitutionLogo
import java.text.DateFormat
import java.util.Date
import kotlin.math.roundToLong

private enum class AddSourceTab(val label: String) {
  PLAID("Plaid"),
  SIMPLEFIN("SimpleFIN"),
  MANUAL("Manual"),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddAccountSheet(
  isPlaidConfigured: Boolean,
  isSyncing: Boolean,
  onDismiss: () -> Unit,
  onLaunchPlaidLink: (PlaidProductFocus) -> Unit,
  onConnectSimpleFin: (String) -> Unit,
  onSaveManualAccount: (
    institutionId: String,
    institutionName: String,
    accountLabel: String,
    category: AccountCategory,
    balanceCents: Long,
  ) -> Unit,
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  var activeTab by remember { mutableStateOf(AddSourceTab.PLAID) }

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
  ) {
    Column(
      modifier =
        Modifier.fillMaxWidth().imePadding().padding(horizontal = 24.dp).padding(bottom = 28.dp)
    ) {
      Text(text = "Connect account", style = MaterialTheme.typography.headlineSmall)
      Spacer(modifier = Modifier.height(12.dp))

      SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
        AddSourceTab.entries.forEachIndexed { index, tab ->
          SegmentedButton(
            selected = activeTab == tab,
            onClick = { activeTab = tab },
            shape = SegmentedButtonDefaults.itemShape(index = index, count = AddSourceTab.entries.size),
            modifier = Modifier.testTag("add_tab_${tab.name.lowercase()}"),
          ) {
            Text(tab.label)
          }
        }
      }

      Spacer(modifier = Modifier.height(16.dp))

      when (activeTab) {
        AddSourceTab.PLAID -> {
          PlaidConnectContent(
            isPlaidConfigured = isPlaidConfigured,
            isSyncing = isSyncing,
            onLaunchPlaidLink = { focus ->
              onDismiss()
              onLaunchPlaidLink(focus)
            },
          )
        }
        AddSourceTab.SIMPLEFIN -> {
          SimpleFinConnectContent(
            isSyncing = isSyncing,
            onConnectSimpleFin = { token ->
              onConnectSimpleFin(token)
              onDismiss()
            },
          )
        }
        AddSourceTab.MANUAL -> {
          ManualInstitutionContent(onSaveAccount = onSaveManualAccount)
        }
      }
    }
  }
}

@Composable
private fun PlaidConnectContent(
  isPlaidConfigured: Boolean,
  isSyncing: Boolean,
  onLaunchPlaidLink: (PlaidProductFocus) -> Unit,
) {
  var selectedFocus by remember { mutableStateOf(PlaidProductFocus.ALL) }

  Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
    Surface(
      shape = RoundedCornerShape(20.dp),
      color = MaterialTheme.colorScheme.surfaceContainerLow,
      modifier = Modifier.fillMaxWidth(),
    ) {
      Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Icon(
            imageVector = Icons.Rounded.AccountBalance,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
          )
          Spacer(modifier = Modifier.width(10.dp))
          Text(text = "Plaid Link Live Sync", style = MaterialTheme.typography.titleMedium)
        }
        Text(
          text =
            "Connect checking, credit unions (MSUFCU, Lake Trust), AAA U.S. Bank cards, Empower Retirement, and student loans or mortgages in real time.",
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }

    Text(
      text = "Connection focus",
      style = MaterialTheme.typography.labelLarge,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Row(
      modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      PlaidProductFocus.entries.forEach { focus ->
        FilterChip(
          selected = selectedFocus == focus,
          onClick = { selectedFocus = focus },
          label = { Text(focus.label) },
        )
      }
    }

    if (!isPlaidConfigured) {
      Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth(),
      ) {
        Text(
          text =
            "Set PLAID_CLIENT_ID and PLAID_SECRET in the AI Studio Secrets panel to activate live Plaid Link.",
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurface,
          modifier = Modifier.padding(14.dp),
        )
      }
    }

    Button(
      onClick = { onLaunchPlaidLink(selectedFocus) },
      enabled = !isSyncing,
      shape = RoundedCornerShape(18.dp),
      modifier = Modifier.fillMaxWidth().height(52.dp).testTag("launch_plaid_button"),
    ) {
      Icon(Icons.Rounded.Link, contentDescription = null, modifier = Modifier.size(18.dp))
      Spacer(modifier = Modifier.width(8.dp))
      Text("Continue with Plaid")
    }
  }
}

@Composable
private fun SimpleFinConnectContent(
  isSyncing: Boolean,
  onConnectSimpleFin: (String) -> Unit,
) {
  var setupToken by remember { mutableStateOf("") }

  Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
    Surface(
      shape = RoundedCornerShape(20.dp),
      color = MaterialTheme.colorScheme.surfaceContainerLow,
      modifier = Modifier.fillMaxWidth(),
    ) {
      Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Icon(
            imageVector = Icons.Rounded.Sync,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
          )
          Spacer(modifier = Modifier.width(10.dp))
          Text(
            text = "SimpleFIN Bridge (MX Fallback)",
            style = MaterialTheme.typography.titleMedium,
          )
        }
        Text(
          text =
            "Reputable MX-powered open-banking bridge for institutions Plaid doesn't support—including Aidvantage, UAS, Lake Trust, Onity Mortgage, MSUFCU, and Empower.",
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }

    OutlinedTextField(
      value = setupToken,
      onValueChange = { setupToken = it },
      label = { Text("SimpleFIN Setup Token") },
      placeholder = { Text("Paste Base64 claim token from bridge.simplefin.org") },
      minLines = 2,
      maxLines = 4,
      shape = RoundedCornerShape(16.dp),
      modifier = Modifier.fillMaxWidth().testTag("simplefin_token_input"),
    )

    Button(
      onClick = { onConnectSimpleFin(setupToken) },
      enabled = !isSyncing && setupToken.isNotBlank(),
      shape = RoundedCornerShape(18.dp),
      modifier = Modifier.fillMaxWidth().height(52.dp).testTag("connect_simplefin_button"),
    ) {
      Text("Connect via SimpleFIN")
    }
  }
}

@Composable
private fun ManualInstitutionContent(
  onSaveAccount: (
    institutionId: String,
    institutionName: String,
    accountLabel: String,
    category: AccountCategory,
    balanceCents: Long,
  ) -> Unit,
) {
  var selectedBrand by remember { mutableStateOf<InstitutionBrand?>(null) }
  var selectedCategoryFilter by remember { mutableStateOf<AccountCategory?>(null) }
  var searchQuery by remember { mutableStateOf("") }

  var customName by remember { mutableStateOf("") }
  var accountLabel by remember { mutableStateOf("") }
  var chosenCategory by remember { mutableStateOf(AccountCategory.CHECKING) }
  var balanceInput by remember { mutableStateOf("") }
  var isCustomMode by remember { mutableStateOf(false) }

  if (selectedBrand == null && !isCustomMode) {
    OutlinedTextField(
      value = searchQuery,
      onValueChange = { searchQuery = it },
      placeholder = { Text("Search MSUFCU, Aidvantage, Onity, Empower...") },
      leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
      singleLine = true,
      shape = RoundedCornerShape(18.dp),
      modifier = Modifier.fillMaxWidth().testTag("institution_search_input"),
    )
    Spacer(modifier = Modifier.height(10.dp))

    Row(
      modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      FilterChip(
        selected = selectedCategoryFilter == null,
        onClick = { selectedCategoryFilter = null },
        label = { Text("All") },
      )
      AccountCategory.entries.forEach { category ->
        FilterChip(
          selected = selectedCategoryFilter == category,
          onClick = { selectedCategoryFilter = category },
          label = { Text(category.displayName) },
        )
      }
    }
    Spacer(modifier = Modifier.height(10.dp))

    val filtered =
      remember(searchQuery, selectedCategoryFilter) {
        InstitutionCatalog.institutions.filter { brand ->
          val matchesCat =
            selectedCategoryFilter == null || brand.defaultCategory == selectedCategoryFilter
          val matchesQuery =
            searchQuery.isBlank() ||
              brand.name.contains(searchQuery, ignoreCase = true) ||
              brand.aliases.any { it.contains(searchQuery, ignoreCase = true) }
          matchesCat && matchesQuery
        }
      }

    LazyColumn(
      modifier = Modifier.fillMaxWidth().height(300.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      item {
        Surface(
          shape = RoundedCornerShape(18.dp),
          color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f),
          modifier =
            Modifier.fillMaxWidth()
              .clickable {
                isCustomMode = true
                customName = searchQuery.trim()
                chosenCategory = selectedCategoryFilter ?: AccountCategory.CHECKING
              }
              .testTag("custom_institution_option"),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Icon(
              imageVector = Icons.Rounded.Add,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.onSecondaryContainer,
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column {
              Text(
                text = "Custom institution",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
              )
              Text(
                text = "Any bank, credit union, card, loan, or 401(k)",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f),
              )
            }
          }
        }
      }

      items(filtered, key = { it.id }) { brand ->
        Surface(
          shape = RoundedCornerShape(18.dp),
          color = MaterialTheme.colorScheme.surfaceContainerLow,
          modifier =
            Modifier.fillMaxWidth()
              .clickable {
                selectedBrand = brand
                chosenCategory = brand.defaultCategory
              }
              .testTag("institution_option_${brand.id}"),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            InstitutionLogo(
              institutionId = brand.id,
              institutionName = brand.name,
              size = 40.dp,
            )
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
              Text(text = brand.name, style = MaterialTheme.typography.titleMedium)
              Text(
                text = brand.defaultCategory.displayName,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        }
      }
    }
  } else {
    val activeName = if (isCustomMode) customName else selectedBrand?.name.orEmpty()
    val activeId = if (isCustomMode) "custom" else selectedBrand?.id ?: "custom"

    Row(verticalAlignment = Alignment.CenterVertically) {
      InstitutionLogo(
        institutionId = activeId,
        institutionName = activeName.ifEmpty { "Custom" },
        size = 46.dp,
      )
      Spacer(modifier = Modifier.width(14.dp))
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = activeName.ifEmpty { "Custom institution" },
          style = MaterialTheme.typography.titleLarge,
        )
        TextButton(
          onClick = {
            selectedBrand = null
            isCustomMode = false
          },
          modifier = Modifier.padding(0.dp),
        ) {
          Text("Change institution")
        }
      }
    }

    Spacer(modifier = Modifier.height(10.dp))

    if (isCustomMode) {
      OutlinedTextField(
        value = customName,
        onValueChange = { customName = it },
        label = { Text("Institution name") },
        singleLine = true,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth().testTag("custom_name_input"),
      )
      Spacer(modifier = Modifier.height(10.dp))
    }

    OutlinedTextField(
      value = balanceInput,
      onValueChange = { input ->
        if (input.matches(Regex("^\\d*\\.?\\d{0,2}$"))) {
          balanceInput = input
        }
      },
      label = {
        Text(
          if (chosenCategory.isLiability) "Current balance owed (USD)" else "Current balance (USD)"
        )
      },
      prefix = { Text("$") },
      keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
      singleLine = true,
      shape = RoundedCornerShape(16.dp),
      modifier = Modifier.fillMaxWidth().testTag("balance_input"),
    )
    Spacer(modifier = Modifier.height(10.dp))

    OutlinedTextField(
      value = accountLabel,
      onValueChange = { accountLabel = it },
      label = { Text("Account nickname (optional)") },
      placeholder = { Text("e.g. AAA Daily Advantage, 401(k)") },
      singleLine = true,
      shape = RoundedCornerShape(16.dp),
      modifier = Modifier.fillMaxWidth().testTag("account_label_input"),
    )
    Spacer(modifier = Modifier.height(12.dp))

    Row(
      modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      AccountCategory.entries.forEach { category ->
        FilterChip(
          selected = chosenCategory == category,
          onClick = { chosenCategory = category },
          label = { Text(category.displayName) },
        )
      }
    }
    Spacer(modifier = Modifier.height(18.dp))

    val parsedCents = parseDollarsToCents(balanceInput)
    val canSave = activeName.isNotBlank() && parsedCents != null
    Button(
      onClick = {
        if (canSave && parsedCents != null) {
          onSaveAccount(activeId, activeName, accountLabel, chosenCategory, parsedCents)
        }
      },
      enabled = canSave,
      shape = RoundedCornerShape(18.dp),
      modifier = Modifier.fillMaxWidth().height(52.dp).testTag("save_account_button"),
    ) {
      Text("Save account")
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditAccountSheet(
  account: AccountItem,
  onDismiss: () -> Unit,
  onUpdate: (
    accountId: String,
    institutionName: String,
    accountLabel: String,
    category: AccountCategory,
    balanceCents: Long,
  ) -> Unit,
  onDelete: (String) -> Unit,
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  var nameInput by remember(account.id) { mutableStateOf(account.institutionName) }
  var labelInput by remember(account.id) { mutableStateOf(account.accountLabel) }
  var category by remember(account.id) { mutableStateOf(account.category) }
  var balanceInput by remember(account.id) {
    mutableStateOf(String.format(Locale.US, "%.2f", account.balanceCents / 100.0))
  }

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
  ) {
    Column(
      modifier =
        Modifier.fillMaxWidth().imePadding().padding(horizontal = 24.dp).padding(bottom = 28.dp)
    ) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        InstitutionLogo(
          institutionId = account.institutionId,
          institutionName = account.institutionName,
          size = 46.dp,
          logoBase64 = account.logoBase64,
          logoUrl = account.logoUrl,
        )
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
          Text(text = account.institutionName, style = MaterialTheme.typography.titleLarge)
          val subtitle =
            buildString {
              if (account.accountLabel.isNotBlank()) {
                append(account.accountLabel)
                append(" · ")
              }
              append(
                when (account.provider) {
                  SyncProvider.PLAID -> "Live via Plaid"
                  SyncProvider.SIMPLEFIN -> "Live via SimpleFIN"
                  SyncProvider.MANUAL -> "Manual balance"
                }
              )
            }
          Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        IconButton(
          onClick = { onDelete(account.id) },
          modifier = Modifier.testTag("delete_account_button"),
        ) {
          Icon(
            imageVector = Icons.Rounded.DeleteOutline,
            contentDescription = "Remove account",
            tint = MaterialTheme.colorScheme.error,
          )
        }
      }

      Spacer(modifier = Modifier.height(16.dp))
      OutlinedTextField(
        value = balanceInput,
        onValueChange = { input ->
          if (input.matches(Regex("^\\d*\\.?\\d{0,2}$"))) {
            balanceInput = input
          }
        },
        label = {
          Text(if (category.isLiability) "Current balance owed (USD)" else "Current balance (USD)")
        },
        prefix = { Text("$") },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        singleLine = true,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth().testTag("edit_balance_input"),
      )
      Spacer(modifier = Modifier.height(10.dp))
      OutlinedTextField(
        value = labelInput,
        onValueChange = { labelInput = it },
        label = { Text("Account nickname") },
        singleLine = true,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth(),
      )
      Spacer(modifier = Modifier.height(12.dp))
      Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        AccountCategory.entries.forEach { cat ->
          FilterChip(
            selected = category == cat,
            onClick = { category = cat },
            label = { Text(cat.displayName) },
          )
        }
      }
      Spacer(modifier = Modifier.height(18.dp))

      val parsed = parseDollarsToCents(balanceInput)
      Button(
        onClick = {
          if (parsed != null) {
            onUpdate(account.id, nameInput, labelInput, category, parsed)
          }
        },
        enabled = parsed != null,
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth().height(52.dp).testTag("update_account_button"),
      ) {
        Text("Update")
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsSheet(
  accounts: List<AccountItem>,
  syncMetadata: SyncMetadata,
  liveConnectionCount: Int,
  savedPassphraseHint: String,
  isSyncing: Boolean,
  linkedApps: Map<String, String>,
  onChooseLinkedApp: (institutionId: String, institutionName: String) -> Unit,
  onClearLinkedApp: (institutionId: String) -> Unit,
  onDismiss: () -> Unit,
  onDeleteAccount: (String) -> Unit,
  onPickLocalFolder: () -> Unit,
  onUnlinkLocalFolder: () -> Unit,
  onPushLocal: (String) -> Unit,
  onPullLocal: (String) -> Unit,
  onDriveSync: (PendingDriveAction, String) -> Unit,
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  var passphrase by remember(savedPassphraseHint) { mutableStateOf(savedPassphraseHint) }
  var showPassphrase by remember { mutableStateOf(false) }
  val sortedAccounts =
    remember(accounts) { accounts.sortedBy { it.institutionName.lowercase() } }
  val institutions =
    remember(accounts) {
      accounts.distinctBy { it.institutionId }.sortedBy { it.institutionName.lowercase() }
    }
  val context = LocalContext.current

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
  ) {
    Column(
      modifier =
        Modifier.fillMaxWidth()
          .verticalScroll(rememberScrollState())
          .imePadding()
          .windowInsetsPadding(WindowInsets.navigationBars)
          .padding(horizontal = 24.dp)
          .padding(bottom = 28.dp),
      verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column {
          Text(text = "Settings", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
          Text(
            text = "Accounts & encrypted backup",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        Surface(
          shape = RoundedCornerShape(12.dp),
          color = MaterialTheme.colorScheme.secondaryContainer,
        ) {
          Text(
            text = "v${BuildConfig.APP_VERSION_NAME}",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
          )
        }
      }

      AnimatedVisibility(visible = isSyncing) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
          Text(
            text = "Encrypting & synchronizing YAML config...",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.primary,
          )
        }
      }

      // SECTION 1: Connected Accounts
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
          text = "Connected Accounts",
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.SemiBold,
          color = MaterialTheme.colorScheme.primary,
        )
        Surface(
          shape = RoundedCornerShape(22.dp),
          color = MaterialTheme.colorScheme.surfaceContainerLow,
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
          modifier = Modifier.fillMaxWidth(),
        ) {
          if (sortedAccounts.isEmpty()) {
            Box(
              modifier = Modifier.fillMaxWidth().padding(24.dp),
              contentAlignment = Alignment.Center,
            ) {
              Text(
                text = "No accounts added yet",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          } else {
            Column(modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
              sortedAccounts.forEachIndexed { index, account ->
                Row(
                  modifier =
                    Modifier.fillMaxWidth()
                      .padding(horizontal = 16.dp, vertical = 10.dp)
                      .testTag("settings_account_row_${account.id}"),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                  Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f),
                  ) {
                    InstitutionLogo(
                      institutionId = account.institutionId,
                      institutionName = account.institutionName,
                      size = 36.dp,
                      logoBase64 = account.logoBase64,
                      logoUrl = account.logoUrl,
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                      Text(
                        text = account.institutionName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                      )
                      if (account.accountLabel.isNotBlank()) {
                        Text(
                          text = account.accountLabel,
                          style = MaterialTheme.typography.bodyMedium,
                          color = MaterialTheme.colorScheme.onSurfaceVariant,
                          maxLines = 1,
                          overflow = TextOverflow.Ellipsis,
                        )
                      }
                    }
                  }
                  Spacer(modifier = Modifier.width(8.dp))
                  IconButton(
                    onClick = { onDeleteAccount(account.id) },
                    modifier = Modifier.testTag("remove_account_${account.id}"),
                  ) {
                    Icon(
                      imageVector = Icons.Rounded.DeleteOutline,
                      contentDescription = "Remove account",
                      tint = MaterialTheme.colorScheme.error,
                    )
                  }
                }
                if (index < sortedAccounts.lastIndex) {
                  HorizontalDivider(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f),
                  )
                }
              }
            }
          }
        }
      }

      // SECTION: App shortcuts (tapping an institution header opens its linked app)
      if (institutions.isNotEmpty()) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text(
            text = "Linked Apps",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.primary,
          )
          Text(
            text = "Choose which app opens when you tap an account header.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Surface(
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
              institutions.forEachIndexed { index, institution ->
                val linkedPackage = linkedApps[institution.institutionId]?.takeIf { it.isNotBlank() }
                val linkedLabel =
                  remember(linkedPackage) { linkedPackage?.let { appLabelFor(context, it) } }
                Row(
                  modifier =
                    Modifier.fillMaxWidth()
                      .clickable {
                        onChooseLinkedApp(institution.institutionId, institution.institutionName)
                      }
                      .padding(horizontal = 16.dp, vertical = 10.dp)
                      .testTag("settings_linked_app_row_${institution.institutionId}"),
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  InstitutionLogo(
                    institutionId = institution.institutionId,
                    institutionName = institution.institutionName,
                    size = 36.dp,
                    logoBase64 = institution.logoBase64,
                    logoUrl = institution.logoUrl,
                    linkedPackageName = linkedPackage,
                  )
                  Spacer(modifier = Modifier.width(12.dp))
                  Column(modifier = Modifier.weight(1f)) {
                    Text(
                      text = institution.institutionName,
                      style = MaterialTheme.typography.titleMedium,
                      fontWeight = FontWeight.SemiBold,
                      color = MaterialTheme.colorScheme.onSurface,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                      text =
                        when {
                          linkedPackage == null -> "No app linked"
                          linkedLabel == null -> "App not installed"
                          else -> linkedLabel
                        },
                      style = MaterialTheme.typography.bodyMedium,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                  }
                  TextButton(
                    onClick = {
                      onChooseLinkedApp(institution.institutionId, institution.institutionName)
                    },
                  ) {
                    Text(if (linkedPackage == null) "Choose" else "Change")
                  }
                  if (linkedPackage != null) {
                    IconButton(
                      onClick = { onClearLinkedApp(institution.institutionId) },
                      modifier = Modifier.testTag("clear_linked_app_${institution.institutionId}"),
                    ) {
                      Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Remove linked app",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                      )
                    }
                  }
                }
                if (index < institutions.lastIndex) {
                  HorizontalDivider(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f),
                  )
                }
              }
            }
          }
        }
      }

      // SECTION 2: Encrypted Backup & Sync
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
          text = "Encrypted Backup & Sync",
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.SemiBold,
          color = MaterialTheme.colorScheme.primary,
        )

        OutlinedTextField(
          value = passphrase,
          onValueChange = { passphrase = it },
          label = { Text("YAML encryption passphrase") },
          placeholder = { Text("Encrypts accounts & live connection tokens") },
          leadingIcon = { Icon(Icons.Rounded.Key, contentDescription = null) },
          trailingIcon = {
            IconButton(onClick = { showPassphrase = !showPassphrase }) {
              Icon(
                imageVector =
                  if (showPassphrase) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                contentDescription = if (showPassphrase) "Hide passphrase" else "Show passphrase",
              )
            }
          },
          visualTransformation =
            if (showPassphrase) VisualTransformation.None else PasswordVisualTransformation(),
          singleLine = true,
          shape = RoundedCornerShape(16.dp),
          modifier = Modifier.fillMaxWidth().testTag("sync_passphrase_input"),
        )

        Spacer(modifier = Modifier.height(2.dp))

        // Local Folder Card
        Surface(
          shape = RoundedCornerShape(22.dp),
          color = MaterialTheme.colorScheme.surfaceContainerLow,
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
              Icon(
                imageVector = Icons.Rounded.FolderOpen,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
              )
              Spacer(modifier = Modifier.width(10.dp))
              Column(modifier = Modifier.weight(1f)) {
                Text(text = "Local folder", style = MaterialTheme.typography.titleMedium)
                Text(
                  text =
                    syncMetadata.localFolderName ?: "No folder linked (zero storage permissions)",
                  style = MaterialTheme.typography.bodyMedium,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
              if (syncMetadata.localFolderUri != null) {
                TextButton(onClick = onUnlinkLocalFolder) { Text("Unlink") }
              }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              FilledTonalButton(
                onClick = onPickLocalFolder,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.weight(1f).testTag("choose_folder_button"),
              ) {
                Text(if (syncMetadata.localFolderUri == null) "Choose folder" else "Change")
              }
              Button(
                onClick = { onPushLocal(passphrase) },
                enabled = !isSyncing && syncMetadata.localFolderUri != null && passphrase.isNotBlank(),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.weight(1f).testTag("export_local_button"),
              ) {
                Text("Export")
              }
              OutlinedButton(
                onClick = { onPullLocal(passphrase) },
                enabled = !isSyncing && syncMetadata.localFolderUri != null && passphrase.isNotBlank(),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.weight(1f).testTag("import_local_button"),
              ) {
                Text("Import")
              }
            }
          }
        }

        // Google Drive AppData Card
        Surface(
          shape = RoundedCornerShape(22.dp),
          color = MaterialTheme.colorScheme.surfaceContainerLow,
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
              Icon(
                imageVector = Icons.Rounded.Lock,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
              )
              Spacer(modifier = Modifier.width(10.dp))
              Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                  Text(text = "Google Drive app folder", style = MaterialTheme.typography.titleMedium)
                  if (syncMetadata.driveAuthorized) {
                    Spacer(modifier = Modifier.width(6.dp))
                    Icon(
                      imageVector = Icons.Rounded.CheckCircle,
                      contentDescription = "Drive connected",
                      tint = MaterialTheme.colorScheme.primary,
                      modifier = Modifier.size(16.dp),
                    )
                  }
                }
                Text(
                  text = "Minimal drive.appdata scope · hidden app folder only",
                  style = MaterialTheme.typography.bodyMedium,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              Button(
                onClick = { onDriveSync(PendingDriveAction.PUSH, passphrase) },
                enabled = !isSyncing && passphrase.isNotBlank(),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.weight(1f).testTag("push_drive_button"),
              ) {
                Icon(
                  Icons.Rounded.CloudUpload,
                  contentDescription = null,
                  modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("Sync up")
              }
              FilledTonalButton(
                onClick = { onDriveSync(PendingDriveAction.PULL, passphrase) },
                enabled = !isSyncing && passphrase.isNotBlank(),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.weight(1f).testTag("pull_drive_button"),
              ) {
                Icon(
                  Icons.Rounded.CloudDownload,
                  contentDescription = null,
                  modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("Restore")
              }
            }
          }
        }

        if (syncMetadata.lastSyncedEpochMs != null) {
          Spacer(modifier = Modifier.height(4.dp))
          val formattedTime =
            remember(syncMetadata.lastSyncedEpochMs) {
              DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT)
                .format(Date(syncMetadata.lastSyncedEpochMs))
            }
          Text(
            text = "Last encrypted sync: $formattedTime",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = FontWeight.Medium,
          )
        }
      }
    }
  }
}

private fun parseDollarsToCents(input: String): Long? {
  val trimmed = input.trim()
  if (trimmed.isEmpty()) return null
  val parsed = trimmed.toDoubleOrNull() ?: return null
  if (parsed < 0.0) return null
  return (parsed * 100.0).roundToLong()
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppPickerSheet(
  institutionName: String,
  installedApps: List<AppInfo>,
  currentPackageName: String?,
  onSelectApp: (String) -> Unit,
  onClearApp: () -> Unit,
  onDismiss: () -> Unit,
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  var searchQuery by remember { mutableStateOf("") }
  val filteredApps =
    remember(installedApps, searchQuery) {
      if (searchQuery.isBlank()) {
        installedApps
      } else {
        installedApps.filter {
          it.appName.contains(searchQuery, ignoreCase = true) ||
            it.packageName.contains(searchQuery, ignoreCase = true)
        }
      }
    }

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
  ) {
    Column(
      modifier =
        Modifier.fillMaxWidth()
          .windowInsetsPadding(WindowInsets.navigationBars)
          .padding(horizontal = 24.dp)
          .padding(bottom = 28.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      Text(
        text = "Connect App for $institutionName",
        style = MaterialTheme.typography.headlineSmall,
        fontWeight = FontWeight.Bold,
      )
      Text(
        text = "Choose an app to open when you tap this account's header",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )

      if (currentPackageName != null) {
        OutlinedButton(
          onClick = onClearApp,
          modifier = Modifier.fillMaxWidth().testTag("app_picker_clear"),
        ) {
          Text("Remove linked app")
        }
      }

      OutlinedTextField(
        value = searchQuery,
        onValueChange = { searchQuery = it },
        placeholder = { Text("Search apps...") },
        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
        singleLine = true,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth(),
      )

      LazyColumn(
        modifier = Modifier.fillMaxWidth().heightIn(max = 400.dp),
        contentPadding = PaddingValues(vertical = 4.dp),
      ) {
        if (filteredApps.isEmpty()) {
          item(key = "no_apps") {
            Text(
              text = if (installedApps.isEmpty()) "No launchable apps found" else "No apps match your search",
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.padding(vertical = 12.dp, horizontal = 8.dp),
            )
          }
        }
        items(filteredApps, key = { it.packageName }) { app ->
          Row(
            modifier =
              Modifier.fillMaxWidth()
                .clickable { onSelectApp(app.packageName) }
                .padding(vertical = 10.dp, horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            val imageBitmap = remember(app.icon) { drawableToImageBitmap(app.icon) }
            Image(
              bitmap = imageBitmap,
              contentDescription = null,
              modifier = Modifier.size(40.dp).clip(CircleShape),
            )
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = app.appName,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
              )
              Text(
                text = app.packageName,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            if (app.packageName == currentPackageName) {
              Icon(
                imageVector = Icons.Rounded.Check,
                contentDescription = "Currently linked",
                tint = MaterialTheme.colorScheme.primary,
              )
            }
          }
        }
      }
    }
  }
}
