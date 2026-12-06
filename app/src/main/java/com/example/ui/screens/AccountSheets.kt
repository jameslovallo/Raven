package com.example.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.platform.LocalContext
import com.example.reminders.PaymentReminders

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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.FilterQuality
import com.example.ui.components.AppInfo
import com.example.ui.browser.SimpleFinWebContent
import com.example.ui.browser.SecureWebViewClient
import com.example.ui.browser.createSecureWebView
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.runtime.DisposableEffect
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Refresh
import com.example.ui.components.rememberDrawableBitmap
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
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material3.AlertDialog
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

private enum class ConnectPage(val title: String) {
  CHOOSER("Connect account"),
  PLAID("Plaid"),
  SIMPLEFIN("SimpleFIN"),
  MANUAL_FORM("Manual balance"),
}

/**
 * Connect-account sheet: three choices. Plaid and SimpleFIN complete inside the sheet (Plaid hands off
 * to its own Link screen) and sync automatically; Manual opens the in-app browser.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddAccountSheet(
  isPlaidConfigured: Boolean,
  isSyncing: Boolean,
  onDismiss: () -> Unit,
  onLaunchPlaidLink: (PlaidProductFocus) -> Unit,
  onStartHostedPlaid: (
    focus: PlaidProductFocus,
    onReady: (String) -> Unit,
    onUnavailable: () -> Unit,
    onFinished: () -> Unit,
  ) -> Unit,
  onCancelHostedPlaid: () -> Unit,
  onConnectSimpleFin: (String) -> Unit,
  onOpenManualBrowser: () -> Unit,
  onSaveManualAccount: (
    institutionId: String,
    institutionName: String,
    accountLabel: String,
    category: AccountCategory,
    balanceCents: Long,
  ) -> Unit,
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  var page by remember { mutableStateOf(ConnectPage.CHOOSER) }
  var simpleFinWebView by remember { mutableStateOf<android.webkit.WebView?>(null) }
  var plaidWebView by remember { mutableStateOf<android.webkit.WebView?>(null) }
  // Plaid Hosted Link: null = pick products, "" = starting, otherwise the URL being shown.
  var plaidHostedUrl by remember { mutableStateOf<String?>(null) }
  var plaidFocus by remember { mutableStateOf(PlaidProductFocus.ALL) }
  val webPage =
    page == ConnectPage.SIMPLEFIN || (page == ConnectPage.PLAID && !plaidHostedUrl.isNullOrEmpty())

  DisposableEffect(Unit) { onDispose { onCancelHostedPlaid() } }

  fun leavePlaidWeb() {
    onCancelHostedPlaid()
    plaidHostedUrl = null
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
          .imePadding()
          .verticalScroll(rememberScrollState(), enabled = !webPage)
          .padding(horizontal = 24.dp)
          .padding(bottom = 28.dp)
    ) {
      Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        if (page != ConnectPage.CHOOSER) {
          IconButton(
            onClick = {
              val web = if (page == ConnectPage.SIMPLEFIN) simpleFinWebView else plaidWebView
              when {
                webPage && web != null && web.canGoBack() -> web.goBack()
                page == ConnectPage.PLAID && plaidHostedUrl != null -> leavePlaidWeb()
                else -> page = ConnectPage.CHOOSER
              }
            },
            modifier = Modifier.testTag("connect_back"),
          ) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
          }
        }
        Text(
          text = page.title,
          style = MaterialTheme.typography.headlineSmall,
          modifier = Modifier.weight(1f),
        )
        if (webPage) {
          IconButton(
            onClick = {
              (if (page == ConnectPage.SIMPLEFIN) simpleFinWebView else plaidWebView)?.reload()
            }
          ) {
            Icon(Icons.Rounded.Refresh, contentDescription = "Reload")
          }
        }
        if (page != ConnectPage.CHOOSER) {
          IconButton(onClick = onDismiss, modifier = Modifier.testTag("connect_close")) {
            Icon(Icons.Rounded.Close, contentDescription = "Close")
          }
        }
      }
      Spacer(modifier = Modifier.height(12.dp))

      when (page) {
        ConnectPage.CHOOSER -> {
          Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            ConnectChoiceButton(
              icon = Icons.Rounded.AccountBalance,
              title = "Plaid",
              subtitle = "Banks, cards and loans with live sync",
              tag = "connect_choice_plaid",
            ) { page = ConnectPage.PLAID }
            ConnectChoiceButton(
              icon = Icons.Rounded.Sync,
              title = "SimpleFIN",
              subtitle = "Credit unions, loan servicers and retirement accounts",
              tag = "connect_choice_simplefin",
            ) { page = ConnectPage.SIMPLEFIN }
            ConnectChoiceButton(
              icon = Icons.Rounded.Language,
              title = "Manual",
              subtitle = "Log in on the website and Raven reads your balance",
              tag = "connect_choice_manual",
            ) {
              onDismiss()
              onOpenManualBrowser()
            }
            TextButton(
              onClick = { page = ConnectPage.MANUAL_FORM },
              modifier = Modifier.align(Alignment.CenterHorizontally),
            ) {
              Text("Add a balance without a website")
            }
          }
        }
        ConnectPage.PLAID -> {
          val hostedUrl = plaidHostedUrl
          if (hostedUrl == null || hostedUrl.isEmpty()) {
            PlaidConnectContent(
              isPlaidConfigured = isPlaidConfigured,
              isSyncing = isSyncing || hostedUrl != null,
              onLaunchPlaidLink = { focus ->
                plaidFocus = focus
                plaidHostedUrl = ""
                // Show Plaid inside the sheet; if Hosted Link isn't available, use the native SDK.
                onStartHostedPlaid(
                  focus,
                  { url -> plaidHostedUrl = url },
                  {
                    plaidHostedUrl = null
                    onDismiss()
                    onLaunchPlaidLink(focus)
                  },
                  { onDismiss() },
                )
              },
            )
          } else {
            PlaidHostedContent(
              url = hostedUrl,
              webViewHolder = { plaidWebView = it },
              onUseFullScreen = {
                leavePlaidWeb()
                onDismiss()
                onLaunchPlaidLink(plaidFocus)
              },
            )
          }
        }
        ConnectPage.SIMPLEFIN -> {
          SimpleFinWebContent(
            webViewHolder = { simpleFinWebView = it },
            isSyncing = isSyncing,
            onToken = { token ->
              onConnectSimpleFin(token)
              onDismiss()
            },
          )
        }
        ConnectPage.MANUAL_FORM -> {
          ManualInstitutionContent(onSaveAccount = onSaveManualAccount)
        }
      }
    }
  }
}

/** Plaid's Hosted Link page inside the sheet, with a way out to the native full-screen Link. */
@Composable
private fun PlaidHostedContent(
  url: String,
  webViewHolder: (android.webkit.WebView?) -> Unit,
  onUseFullScreen: () -> Unit,
) {
  var loading by remember { mutableStateOf(true) }
  Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    if (loading) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
    AndroidView(
      modifier = Modifier.fillMaxWidth().height(520.dp).testTag("plaid_webview"),
      factory = { ctx ->
        createSecureWebView(ctx).apply {
          webViewClient =
            SecureWebViewClient(
              onPageStarted = { loading = true },
              onPageFinished = { _, _ -> loading = false },
            )
          loadUrl(url)
          webViewHolder(this)
        }
      },
      onRelease = {
        webViewHolder(null)
        it.destroy()
      },
    )
    TextButton(onClick = onUseFullScreen, modifier = Modifier.align(Alignment.CenterHorizontally)) {
      Text("Having trouble? Use full-screen Plaid")
    }
  }
}

@Composable
private fun ConnectChoiceButton(
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  title: String,
  subtitle: String,
  tag: String,
  onClick: () -> Unit,
) {
  Surface(
    onClick = onClick,
    shape = RoundedCornerShape(20.dp),
    color = MaterialTheme.colorScheme.surfaceContainerLow,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
    modifier = Modifier.fillMaxWidth().testTag(tag),
  ) {
    Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
      Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
      Spacer(modifier = Modifier.width(14.dp))
      Column(modifier = Modifier.weight(1f)) {
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        Text(
          subtitle,
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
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
  linkedPackageName: String? = null,
  onDismiss: () -> Unit,
  onUpdate: (
    accountId: String,
    institutionName: String,
    accountLabel: String,
    category: AccountCategory,
    balanceCents: Long,
  ) -> Unit,
  onHide: (String) -> Unit,
  onSaveManualSettings: (
    accountId: String,
    websiteUrl: String?,
    paymentDayOfMonth: Int?,
    resetBalanceLocation: Boolean,
  ) -> Unit = { _, _, _, _ -> },
  onOpenWebsite: (String) -> Unit = {},
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  val isManual = account.provider == SyncProvider.MANUAL
  val context = LocalContext.current
  var websiteInput by remember(account.id) { mutableStateOf(account.manualSourceUrl.orEmpty()) }
  var paymentDayInput by remember(account.id) {
    mutableStateOf(account.paymentDayOfMonth?.toString().orEmpty())
  }
  var resetLocation by remember(account.id) { mutableStateOf(false) }
  val notificationPermission =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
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
        Modifier.fillMaxWidth()
          .windowInsetsPadding(WindowInsets.navigationBars)
          .imePadding()
          .verticalScroll(rememberScrollState())
          .padding(horizontal = 24.dp)
          .padding(bottom = 28.dp)
    ) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        InstitutionLogo(
          institutionId = account.institutionId,
          institutionName = account.institutionName,
          size = 46.dp,
          logoBase64 = account.logoBase64,
          logoUrl = account.logoUrl,
          linkedPackageName = linkedPackageName,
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
          onClick = { onHide(account.id) },
          modifier = Modifier.testTag("hide_account_button"),
        ) {
          Icon(
            imageVector = Icons.Rounded.VisibilityOff,
            contentDescription = "Hide account from overview",
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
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

      if (isManual) {
        Text(
          text = "Website balance",
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.SemiBold,
          color = MaterialTheme.colorScheme.primary,
        )
        Spacer(modifier = Modifier.height(8.dp))
        OutlinedTextField(
          value = websiteInput,
          onValueChange = { websiteInput = it },
          label = { Text("Website") },
          placeholder = { Text("https://mybank.com") },
          singleLine = true,
          shape = RoundedCornerShape(16.dp),
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
          modifier = Modifier.fillMaxWidth().testTag("manual_website_input"),
        )
        Spacer(modifier = Modifier.height(10.dp))
        OutlinedTextField(
          value = paymentDayInput,
          onValueChange = { input ->
            if (input.isEmpty() || (input.length <= 2 && input.all { it.isDigit() })) {
              paymentDayInput = input
            }
          },
          label = { Text("Payment day (1-31)") },
          supportingText = { Text("Raven reminds you that morning to open the website and update.") },
          isError = paymentDayInput.isNotEmpty() && paymentDayInput.toIntOrNull() !in 1..31,
          singleLine = true,
          shape = RoundedCornerShape(16.dp),
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
          modifier = Modifier.fillMaxWidth().testTag("manual_payment_day_input"),
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
          Text(
            text =
              if (account.balanceLocator == null) "Balance location not set. Use the wand in the browser."
              else "Balance location saved",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
          )
          if (account.balanceLocator != null) {
            TextButton(onClick = { resetLocation = !resetLocation }) {
              Text(if (resetLocation) "Keep" else "Forget")
            }
          }
        }
        OutlinedButton(
          onClick = { onOpenWebsite(account.id) },
          shape = RoundedCornerShape(18.dp),
          modifier = Modifier.fillMaxWidth().testTag("manual_open_website"),
        ) {
          Icon(Icons.Rounded.Language, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(modifier = Modifier.width(8.dp))
          Text("Open website")
        }
        Spacer(modifier = Modifier.height(18.dp))
      }

      val parsed = parseDollarsToCents(balanceInput)
      Button(
        onClick = {
          if (parsed != null) {
            if (isManual) {
              val day = paymentDayInput.toIntOrNull()?.takeIf { it in 1..31 }
              if (
                day != null &&
                  Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                  !PaymentReminders.canPostNotifications(context)
              ) {
                notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
              }
              onSaveManualSettings(account.id, websiteInput, day, resetLocation)
            }
            onUpdate(account.id, nameInput, labelInput, category, parsed)
          }
        },
        enabled =
          parsed != null &&
            (!isManual || paymentDayInput.isEmpty() || paymentDayInput.toIntOrNull() in 1..31),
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
  onChooseLinkedApp: (accountId: String, accountName: String) -> Unit,
  onRenameAccount: (accountId: String, newName: String) -> Unit,
  onOpenAccountSettings: (AccountItem) -> Unit,
  onSetAccountHidden: (accountId: String, hidden: Boolean) -> Unit,
  onDismiss: () -> Unit,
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
    remember(accounts) {
      accounts.sortedWith(
        compareBy({ it.institutionName.lowercase() }, { it.accountLabel.lowercase() })
      )
    }
  var renamingAccount by remember { mutableStateOf<AccountItem?>(null) }

  renamingAccount?.let { account ->
    RenameAccountDialog(
      currentName = account.accountLabel,
      placeholder = account.category.displayName,
      onConfirm = { name ->
        onRenameAccount(account.id, name)
        renamingAccount = null
      },
      onDismiss = { renamingAccount = null },
    )
  }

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

      // SECTION 1: Accounts. One list: tap the icon to pick an app, tap the name to rename, and use
      // the eye button to show or hide the account on the overview.
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
          text = "Accounts",
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.SemiBold,
          color = MaterialTheme.colorScheme.primary,
        )
        Text(
          text = "Tap an icon to choose the app it opens, tap a name to rename it, or hide an account from the overview.",
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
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
                val linkedPackage = linkedApps[account.id]?.takeIf { it.isNotBlank() }
                val displayName = account.accountLabel.ifBlank { account.category.displayName }
                Row(
                  modifier =
                    Modifier.fillMaxWidth()
                      .padding(horizontal = 16.dp, vertical = 8.dp)
                      .alpha(if (account.isHidden) 0.55f else 1f)
                      .testTag("settings_account_row_${account.id}"),
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Box(
                    modifier =
                      Modifier.clip(CircleShape)
                        .clickable {
                          // Manual accounts have no linked app; their icon opens account settings
                          // (website, payment-day reminder, balance location).
                          if (account.provider == SyncProvider.MANUAL) onOpenAccountSettings(account)
                          else onChooseLinkedApp(account.id, displayName)
                        }
                        .testTag("settings_account_icon_${account.id}")
                  ) {
                    InstitutionLogo(
                      institutionId = account.institutionId,
                      institutionName = account.institutionName,
                      size = 40.dp,
                      logoBase64 = account.logoBase64,
                      logoUrl = account.logoUrl,
                      linkedPackageName = linkedPackage,
                      accessibilityLabel =
                        if (account.provider == SyncProvider.MANUAL) "Settings for $displayName"
                        else "Choose app for $displayName",
                    )
                  }
                  Spacer(modifier = Modifier.width(12.dp))
                  Column(
                    modifier =
                      Modifier.weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { renamingAccount = account }
                        .padding(vertical = 4.dp)
                        .testTag("settings_account_name_${account.id}")
                  ) {
                    Text(
                      text = displayName,
                      style = MaterialTheme.typography.titleMedium,
                      fontWeight = FontWeight.SemiBold,
                      color = MaterialTheme.colorScheme.onSurface,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                      text = account.institutionName,
                      style = MaterialTheme.typography.bodyMedium,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                  }
                  IconButton(
                    onClick = { onSetAccountHidden(account.id, !account.isHidden) },
                    modifier = Modifier.testTag("toggle_account_visibility_${account.id}"),
                  ) {
                    Icon(
                      imageVector =
                        if (account.isHidden) Icons.Rounded.VisibilityOff
                        else Icons.Rounded.Visibility,
                      contentDescription =
                        if (account.isHidden) "Hidden from overview. Tap to show"
                        else "Shown on overview. Tap to hide",
                      tint =
                        if (account.isHidden) MaterialTheme.colorScheme.onSurfaceVariant
                        else MaterialTheme.colorScheme.primary,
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
            val imageBitmap = rememberDrawableBitmap(app.icon, 40.dp)
            Image(
              bitmap = imageBitmap,
              contentDescription = null,
              filterQuality = FilterQuality.High,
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

@Composable
private fun RenameAccountDialog(
  currentName: String,
  placeholder: String,
  onConfirm: (String) -> Unit,
  onDismiss: () -> Unit,
) {
  var name by remember { mutableStateOf(currentName) }
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Rename account") },
    text = {
      OutlinedTextField(
        value = name,
        onValueChange = { name = it },
        placeholder = { Text(placeholder) },
        singleLine = true,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth().testTag("rename_account_input"),
      )
    },
    confirmButton = {
      TextButton(onClick = { onConfirm(name) }, modifier = Modifier.testTag("rename_account_save")) {
        Text("Save")
      }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
  )
}
