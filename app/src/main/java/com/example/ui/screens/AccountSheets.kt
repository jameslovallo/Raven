package com.example.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudQueue
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.data.model.AccountCategory
import com.example.data.model.AccountItem
import com.example.data.model.InstitutionCatalog
import com.example.data.model.LinkedConnection
import com.example.data.model.SyncMetadata
import com.example.data.model.SyncProvider
import com.example.data.model.formatCurrencyCents
import com.example.data.model.institutionIconUrl
import com.example.data.sync.PlaidProductFocus
import com.example.reminders.PaymentReminders
import com.example.ui.browser.SimpleFinWebContent
import com.example.ui.browser.normalizeTypedUrl
import com.example.ui.components.AppInfo
import com.example.ui.components.InstitutionLogo
import com.example.ui.components.rememberDrawableBitmap
import com.example.ui.theme.RavenTonalRoles
import java.util.Locale
import kotlin.math.roundToLong

private enum class ConnectPage(val title: String) {
  CHOOSER("Connect account"),
  SIMPLEFIN("SimpleFIN"),
  MANUAL_FORM("New manual account"),
}

/**
 * Connect-account sheet. Plaid hands off immediately to the full-screen Plaid Link experience;
 * SimpleFIN opens its setup page in the device browser; Manual creates an account from a title,
 * image and website URL, then opens the embedded browser to capture the balance.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddAccountSheet(
  isSyncing: Boolean,
  onDismiss: () -> Unit,
  onLaunchPlaidLink: (PlaidProductFocus) -> Unit,
  onConnectSimpleFin: (String) -> Unit,
  onCreateManualAccount: (
    title: String,
    category: AccountCategory,
    imageUrl: String?,
    websiteUrl: String,
  ) -> Unit,
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  var page by remember { mutableStateOf(ConnectPage.CHOOSER) }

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
      Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        if (page != ConnectPage.CHOOSER) {
          IconButton(
            onClick = { page = ConnectPage.CHOOSER },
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
            ) {
              // Match the old "Continue with Plaid" action: close this sheet and let Plaid Link
              // take over the screen the way Plaid expects.
              onDismiss()
              onLaunchPlaidLink(PlaidProductFocus.ALL)
            }
            ConnectChoiceButton(
              icon = Icons.Rounded.Sync,
              title = "SimpleFIN",
              subtitle = "Credit unions, loan servicers and retirement accounts",
              tag = "connect_choice_simplefin",
            ) { page = ConnectPage.SIMPLEFIN }
            ConnectChoiceButton(
              icon = Icons.Rounded.Language,
              title = "Manual",
              subtitle = "Add a title, image and website, then capture the balance",
              tag = "connect_choice_manual",
            ) { page = ConnectPage.MANUAL_FORM }
          }
        }
        ConnectPage.SIMPLEFIN -> {
          SimpleFinWebContent(
            isSyncing = isSyncing,
            onToken = { token ->
              onConnectSimpleFin(token)
              onDismiss()
            },
          )
        }
        ConnectPage.MANUAL_FORM -> {
          ManualAccountForm(onCreateAccount = onCreateManualAccount)
        }
      }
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
    color = MaterialTheme.colorScheme.surfaceContainerHigh,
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
private fun ManualAccountForm(
  onCreateAccount: (
    title: String,
    category: AccountCategory,
    imageUrl: String?,
    websiteUrl: String,
  ) -> Unit,
) {
  var title by remember { mutableStateOf("") }
  var imageUrl by remember { mutableStateOf("") }
  var website by remember { mutableStateOf("") }
  var category by remember { mutableStateOf(AccountCategory.CHECKING) }

  val normalizedWebsite = normalizeTypedUrl(website)
  val brand = remember(title) { InstitutionCatalog.matchByInstitutionName(title) }
  val previewImage =
    imageUrl.trim().takeIf { it.isNotEmpty() } ?: institutionIconUrl(normalizedWebsite)
  val canOpen = title.isNotBlank() && normalizedWebsite != null

  fun openWebsite() {
    val url = normalizedWebsite ?: return
    onCreateAccount(
      title.trim(),
      category,
      imageUrl.trim().takeIf { it.isNotEmpty() },
      url,
    )
  }

  Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
    Row(verticalAlignment = Alignment.CenterVertically) {
      InstitutionLogo(
        institutionId = brand?.id ?: "custom",
        institutionName = title.ifBlank { "Manual account" },
        logoUrl = previewImage,
        size = 56.dp,
      )
      Spacer(modifier = Modifier.width(14.dp))
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = title.ifBlank { "New manual account" },
          style = MaterialTheme.typography.titleLarge,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text = "Raven reads the balance from the website.",
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }

    OutlinedTextField(
      value = title,
      onValueChange = { title = it },
      label = { Text("Title") },
      placeholder = { Text("e.g. Chase Sapphire or My local credit union") },
      singleLine = true,
      shape = RoundedCornerShape(16.dp),
      modifier = Modifier.fillMaxWidth().testTag("manual_title_input"),
    )
    OutlinedTextField(
      value = imageUrl,
      onValueChange = { imageUrl = it },
      label = { Text("Image URL (optional)") },
      placeholder = { Text("https://example.com/logo.png") },
      supportingText = { Text("Leave blank to use the website's icon.") },
      singleLine = true,
      shape = RoundedCornerShape(16.dp),
      keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
      modifier = Modifier.fillMaxWidth().testTag("manual_image_input"),
    )
    OutlinedTextField(
      value = website,
      onValueChange = { website = it },
      label = { Text("Website URL") },
      placeholder = { Text("https://mybank.com/login") },
      supportingText = { Text("Raven opens this site in its private in-app browser.") },
      isError = website.isNotBlank() && normalizedWebsite == null,
      singleLine = true,
      shape = RoundedCornerShape(16.dp),
      keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go),
      keyboardActions = KeyboardActions(onGo = { if (canOpen) openWebsite() }),
      modifier = Modifier.fillMaxWidth().testTag("manual_website_input"),
    )

    CategoryDropdownField(
      selected = category,
      onSelected = { category = it },
      modifier = Modifier.fillMaxWidth().testTag("manual_category_selector"),
    )

    Button(
      onClick = { openWebsite() },
      enabled = canOpen,
      shape = RoundedCornerShape(18.dp),
      modifier = Modifier.fillMaxWidth().height(52.dp).testTag("manual_open_website_button"),
    ) {
      Icon(Icons.Rounded.Language, contentDescription = null, modifier = Modifier.size(18.dp))
      Spacer(modifier = Modifier.width(8.dp))
      Text("Open website")
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CategoryDropdownField(
  selected: AccountCategory,
  onSelected: (AccountCategory) -> Unit,
  modifier: Modifier = Modifier,
) {
  var expanded by remember { mutableStateOf(false) }
  ExposedDropdownMenuBox(
    expanded = expanded,
    onExpandedChange = { expanded = !expanded },
    modifier = modifier,
  ) {
    OutlinedTextField(
      value = selected.displayName,
      onValueChange = {},
      readOnly = true,
      singleLine = true,
      label = { Text("Category") },
      trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
      shape = RoundedCornerShape(16.dp),
      modifier =
        Modifier.fillMaxWidth()
          .menuAnchor(MenuAnchorType.PrimaryNotEditable),
    )
    ExposedDropdownMenu(
      expanded = expanded,
      onDismissRequest = { expanded = false },
    ) {
      AccountCategory.entries.forEach { cat ->
        DropdownMenuItem(
          text = { Text(cat.displayName) },
          onClick = {
            onSelected(cat)
            expanded = false
          },
          trailingIcon =
            if (cat == selected) {
              { Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp)) }
            } else {
              null
            },
        )
      }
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
  var labelInput by remember(account.id) { mutableStateOf(account.accountLabel) }
  var category by remember(account.id) { mutableStateOf(account.category) }
  var balanceInput by remember(account.id) {
    mutableStateOf(String.format(Locale.US, "%.2f", account.balanceCents / 100.0))
  }

  val primaryTitle =
    labelInput.trim().ifBlank { account.accountLabel.ifBlank { category.displayName } }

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
          Text(
            text = primaryTitle,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.testTag("edit_account_primary_title"),
          )
          val providerLabel =
            when (account.provider) {
              SyncProvider.PLAID -> "Plaid"
              SyncProvider.SIMPLEFIN -> "SimpleFIN"
              SyncProvider.MANUAL -> "Custom"
            }
          Text(
            text = "${account.institutionName} · $providerLabel",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.testTag("edit_account_secondary_institution"),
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
      if (isManual) {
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
      } else {
        Surface(
          shape = RoundedCornerShape(16.dp),
          color = MaterialTheme.colorScheme.surfaceContainerHigh,
          modifier = Modifier.fillMaxWidth().testTag("readonly_synced_balance"),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = "Synced balance",
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
              text =
                formatCurrencyCents(
                  cents = account.balanceCents,
                  currencyCode = account.currency,
                  showNegativeSign = category.isLiability,
                ),
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.SemiBold,
              color = MaterialTheme.colorScheme.onSurface,
            )
          }
        }
      }
      Spacer(modifier = Modifier.height(10.dp))
      OutlinedTextField(
        value = labelInput,
        onValueChange = { labelInput = it },
        label = { Text("Account name") },
        singleLine = true,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth().testTag("edit_label_input"),
      )
      Spacer(modifier = Modifier.height(10.dp))
      CategoryDropdownField(
        selected = category,
        onSelected = { category = it },
        modifier = Modifier.fillMaxWidth().testTag("edit_category_selector"),
      )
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
          isError = paymentDayInput.isNotEmpty() && paymentDayInput.toIntOrNull() !in 1..31,
          singleLine = true,
          shape = RoundedCornerShape(16.dp),
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
          modifier = Modifier.fillMaxWidth().testTag("manual_payment_day_input"),
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
          Text(
            text =
              if (account.balanceLocator == null) "Balance location not set"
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

      val manualParsedCents = if (isManual) parseDollarsToCents(balanceInput) else account.balanceCents
      val validPaymentDay =
        if (isManual) paymentDayInput.isEmpty() || paymentDayInput.toIntOrNull() in 1..31 else true
      val canUpdate = manualParsedCents != null && validPaymentDay

      Button(
        onClick = {
          if (manualParsedCents != null) {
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
            onUpdate(account.id, account.institutionName, labelInput, category, manualParsedCents)
          }
        },
        enabled = canUpdate,
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth().height(52.dp).testTag("update_account_button"),
      ) {
        Text("Update")
      }
    }
  }
}

private data class SettingsOrganization(
  val key: String,
  val connectionId: String?,
  val institutionId: String,
  val institutionName: String,
  val provider: SyncProvider,
  val logoBase64: String?,
  val logoUrl: String?,
  val accountIds: List<String>,
  val primaryManualAccount: AccountItem?,
)

private enum class PendingSyncSetupTarget {
  PASSPHRASE_ONLY,
  LOCAL_FOLDER,
  GOOGLE_DRIVE,
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
  accounts: List<AccountItem>,
  connections: List<LinkedConnection>,
  syncMetadata: SyncMetadata,
  savedPassphraseHint: String,
  isSyncing: Boolean,
  linkedApps: Map<String, String>,
  onChooseLinkedApp: (accountIds: List<String>, title: String) -> Unit,
  onOpenAccountSettings: (AccountItem) -> Unit,
  onRemoveOrganization: (connectionId: String?, institutionId: String, institutionName: String) -> Unit,
  onDismiss: () -> Unit,
  onSetupSync: (String) -> Unit,
  onPickLocalFolder: () -> Unit,
  onUnlinkLocalFolder: () -> Unit,
  onConnectDrive: (String) -> Unit,
  onDisconnectDrive: () -> Unit,
) {
  var pendingSetupTarget by remember { mutableStateOf<PendingSyncSetupTarget?>(null) }
  var pendingRemovalOrg by remember { mutableStateOf<SettingsOrganization?>(null) }

  val organizations =
    remember(accounts, connections) {
      val connById = connections.associateBy { it.id }
      val fromAccounts =
        accounts
          .groupBy { account ->
            val conn = account.connectionId?.let { connById[it] }
            when {
              account.connectionId != null && conn?.provider == SyncProvider.PLAID ->
                "conn:${account.connectionId}"
              account.connectionId != null ->
                "org:${account.connectionId}:${account.institutionId}:${account.institutionName.lowercase()}"
              else ->
                "manual:${account.institutionId}:${account.institutionName.lowercase()}"
            }
          }
          .entries
          .map { (key, orgAccounts) ->
            val first = orgAccounts.first()
            val conn = first.connectionId?.let { connById[it] }
            SettingsOrganization(
              key = key,
              connectionId = first.connectionId,
              institutionId = conn?.institutionId ?: first.institutionId,
              institutionName = conn?.institutionName?.takeIf { conn.provider == SyncProvider.PLAID }
                ?: first.institutionName,
              provider = conn?.provider ?: first.provider,
              logoBase64 = conn?.logoBase64 ?: orgAccounts.firstNotNullOfOrNull { it.logoBase64 },
              logoUrl = conn?.logoUrl ?: orgAccounts.firstNotNullOfOrNull { it.logoUrl },
              accountIds = orgAccounts.map { it.id },
              primaryManualAccount =
                orgAccounts.firstOrNull { it.provider == SyncProvider.MANUAL },
            )
          }

      val representedConnIds =
        fromAccounts.mapNotNull { it.connectionId }.toSet()
      val orphanConnections =
        connections
          .filterNot { it.id in representedConnIds }
          .map { conn ->
            SettingsOrganization(
              key = "conn:${conn.id}",
              connectionId = conn.id,
              institutionId = conn.institutionId,
              institutionName = conn.institutionName,
              provider = conn.provider,
              logoBase64 = conn.logoBase64,
              logoUrl = conn.logoUrl,
              accountIds = emptyList(),
              primaryManualAccount = null,
            )
          }

      (fromAccounts + orphanConnections).sortedBy { it.institutionName.lowercase() }
    }

  pendingRemovalOrg?.let { org ->
    AlertDialog(
      onDismissRequest = { pendingRemovalOrg = null },
      title = { Text("Remove ${org.institutionName}?") },
      text = { Text("This removes the organization and its accounts from sync.") },
      confirmButton = {
        TextButton(
          onClick = {
            onRemoveOrganization(org.connectionId, org.institutionId, org.institutionName)
            pendingRemovalOrg = null
          },
          colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
          modifier = Modifier.testTag("confirm_remove_organization"),
        ) {
          Text("Remove")
        }
      },
      dismissButton = {
        TextButton(onClick = { pendingRemovalOrg = null }) { Text("Cancel") }
      },
    )
  }

  pendingSetupTarget?.let { target ->
    PassphraseSetupDialog(
      initialPassphrase = savedPassphraseHint,
      onConfirm = { entered ->
        when (target) {
          PendingSyncSetupTarget.PASSPHRASE_ONLY -> onSetupSync(entered)
          PendingSyncSetupTarget.LOCAL_FOLDER -> {
            onSetupSync(entered)
            onPickLocalFolder()
          }
          PendingSyncSetupTarget.GOOGLE_DRIVE -> onConnectDrive(entered)
        }
        pendingSetupTarget = null
      },
      onDismiss = { pendingSetupTarget = null },
    )
  }

  BackHandler(onBack = onDismiss)

  val backdropColor = RavenTonalRoles.topBackdrop()
  val cardColor = RavenTonalRoles.topBackdropCard()
  val navBarBottomPadding = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

  Scaffold(
    // Settings renders full screen over the dashboard, so consume touches to keep them from
    // reaching the controls underneath.
    modifier =
      Modifier.fillMaxSize().pointerInput(Unit) {
        awaitPointerEventScope {
          while (true) {
            awaitPointerEvent().changes.forEach { it.consume() }
          }
        }
      },
    containerColor = backdropColor,
    contentWindowInsets = WindowInsets(0, 0, 0, 0),
    topBar = {
      TopAppBar(
        title = {
          Text(
            text = "Settings",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold,
          )
        },
        navigationIcon = {
          IconButton(onClick = onDismiss, modifier = Modifier.testTag("settings_back")) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
          }
        },
        actions = {
          Surface(
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.secondaryContainer,
            modifier = Modifier.padding(end = 12.dp),
          ) {
            Text(
              text = "v${BuildConfig.APP_VERSION_NAME}",
              style = MaterialTheme.typography.labelMedium,
              color = MaterialTheme.colorScheme.onSecondaryContainer,
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            )
          }
        },
        colors = TopAppBarDefaults.topAppBarColors(containerColor = backdropColor),
      )
    },
  ) { innerPadding ->
    Column(
      modifier =
        Modifier.fillMaxSize()
          .padding(top = innerPadding.calculateTopPadding())
          .verticalScroll(rememberScrollState())
          .imePadding()
          .padding(
            start = 20.dp,
            end = 20.dp,
            top = 12.dp,
            bottom = navBarBottomPadding + 32.dp,
          ),
      verticalArrangement = Arrangement.spacedBy(28.dp),
    ) {
      AnimatedVisibility(visible = isSyncing) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
          Text(
            text = "Syncing...",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.primary,
          )
        }
      }

      // SECTION 1: Institutions / Primary organizations
      Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
          text = "Institutions",
          style = MaterialTheme.typography.headlineSmall,
          fontWeight = FontWeight.Bold,
          color = MaterialTheme.colorScheme.onBackground,
        )
        Surface(
          shape = RoundedCornerShape(24.dp),
          color = cardColor,
          modifier = Modifier.fillMaxWidth(),
        ) {
          if (organizations.isEmpty()) {
            Box(
              modifier = Modifier.fillMaxWidth().padding(28.dp),
              contentAlignment = Alignment.Center,
            ) {
              Text(
                text = "No institutions connected",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          } else {
            Column(modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
              organizations.forEachIndexed { index, org ->
                val linkedPackage =
                  org.accountIds.firstNotNullOfOrNull {
                    linkedApps[it]?.takeIf { pkg -> pkg.isNotBlank() }
                  }
                Row(
                  modifier =
                    Modifier.fillMaxWidth()
                      .clickable {
                        if (org.provider == SyncProvider.MANUAL && org.primaryManualAccount != null) {
                          onOpenAccountSettings(org.primaryManualAccount)
                        } else if (org.accountIds.isNotEmpty()) {
                          onChooseLinkedApp(org.accountIds, org.institutionName)
                        }
                      }
                      .padding(horizontal = 16.dp, vertical = 14.dp)
                      .testTag("settings_org_row_${org.key}"),
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  InstitutionLogo(
                    institutionId = org.institutionId,
                    institutionName = org.institutionName,
                    size = 42.dp,
                    logoBase64 = org.logoBase64,
                    logoUrl = org.logoUrl,
                    linkedPackageName = linkedPackage,
                    accessibilityLabel = org.institutionName,
                  )
                  Spacer(modifier = Modifier.width(14.dp))
                  Column(modifier = Modifier.weight(1f)) {
                    Text(
                      text = org.institutionName,
                      style = MaterialTheme.typography.titleMedium,
                      fontWeight = FontWeight.SemiBold,
                      color = MaterialTheme.colorScheme.onSurface,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                      text =
                        when (org.provider) {
                          SyncProvider.PLAID -> "Plaid"
                          SyncProvider.SIMPLEFIN -> "SimpleFIN"
                          SyncProvider.MANUAL -> "Custom"
                        },
                      style = MaterialTheme.typography.bodyMedium,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                  }
                  IconButton(
                    onClick = { pendingRemovalOrg = org },
                    modifier = Modifier.testTag("delete_org_${org.key}"),
                  ) {
                    Icon(
                      imageVector = Icons.Rounded.DeleteOutline,
                      contentDescription = "Remove ${org.institutionName}",
                      tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }
                }
                if (index < organizations.lastIndex) {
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

      // SECTION 2: Cross-Device Sync
      Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
          text = "Cross-device sync",
          style = MaterialTheme.typography.headlineSmall,
          fontWeight = FontWeight.Bold,
          color = MaterialTheme.colorScheme.onBackground,
        )

        if (!syncMetadata.hasPassphrase) {
          Surface(
            shape = RoundedCornerShape(22.dp),
            color = cardColor,
            modifier = Modifier.fillMaxWidth(),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Icon(
                imageVector = Icons.Rounded.Key,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
              )
              Spacer(modifier = Modifier.width(12.dp))
              Text(
                text = "Encryption passphrase",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f),
              )
              FilledTonalButton(
                onClick = { pendingSetupTarget = PendingSyncSetupTarget.PASSPHRASE_ONLY },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.testTag("setup_sync_button"),
              ) {
                Text("Set up")
              }
            }
          }
        }

        // Local Folder Card
        Surface(
          shape = RoundedCornerShape(22.dp),
          color = cardColor,
          modifier = Modifier.fillMaxWidth(),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Icon(
              imageVector = Icons.Rounded.FolderOpen,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.primary,
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
              Text(text = "Local folder", style = MaterialTheme.typography.titleMedium)
              syncMetadata.localFolderName?.let { folder ->
                Text(
                  text = folder,
                  style = MaterialTheme.typography.bodyMedium,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
            }
            Spacer(modifier = Modifier.width(12.dp))
            if (syncMetadata.localFolderUri == null) {
              FilledTonalButton(
                onClick = {
                  if (!syncMetadata.hasPassphrase) {
                    pendingSetupTarget = PendingSyncSetupTarget.LOCAL_FOLDER
                  } else {
                    onPickLocalFolder()
                  }
                },
                enabled = !isSyncing,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.testTag("choose_folder_button"),
              ) {
                Text("Choose folder")
              }
            } else {
              OutlinedButton(
                onClick = onUnlinkLocalFolder,
                enabled = !isSyncing,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.testTag("disconnect_folder_button"),
              ) {
                Text("Disconnect")
              }
            }
          }
        }

        // Google Drive Card
        Surface(
          shape = RoundedCornerShape(22.dp),
          color = cardColor,
          modifier = Modifier.fillMaxWidth(),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Icon(
              imageVector =
                if (syncMetadata.driveAuthorized) Icons.Rounded.CloudDone
                else Icons.Rounded.CloudQueue,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.primary,
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
              Text(text = "Google Drive", style = MaterialTheme.typography.titleMedium)
              if (syncMetadata.driveAuthorized) {
                Text(
                  text = "Connected",
                  style = MaterialTheme.typography.bodyMedium,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
            Spacer(modifier = Modifier.width(12.dp))
            if (!syncMetadata.driveAuthorized) {
              FilledTonalButton(
                onClick = {
                  if (!syncMetadata.hasPassphrase || savedPassphraseHint.isBlank()) {
                    pendingSetupTarget = PendingSyncSetupTarget.GOOGLE_DRIVE
                  } else {
                    onConnectDrive(savedPassphraseHint)
                  }
                },
                enabled = !isSyncing,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.testTag("connect_drive_button"),
              ) {
                Text("Connect")
              }
            } else {
              OutlinedButton(
                onClick = onDisconnectDrive,
                enabled = !isSyncing,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.testTag("disconnect_drive_button"),
              ) {
                Text("Disconnect")
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun PassphraseSetupDialog(
  initialPassphrase: String,
  onConfirm: (String) -> Unit,
  onDismiss: () -> Unit,
) {
  var passphrase by remember(initialPassphrase) { mutableStateOf(initialPassphrase) }
  var showPassphrase by remember { mutableStateOf(false) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Sync passphrase") },
    text = {
      OutlinedTextField(
        value = passphrase,
        onValueChange = { passphrase = it },
        label = { Text("Passphrase") },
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
    },
    confirmButton = {
      TextButton(
        onClick = { onConfirm(passphrase) },
        enabled = passphrase.isNotBlank(),
        modifier = Modifier.testTag("save_passphrase_button"),
      ) {
        Text("Continue")
      }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
  )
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
              contentScale = ContentScale.Crop,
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
