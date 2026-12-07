package com.example.ui.screens

import android.Manifest
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.AccountCategory
import com.example.data.model.InstitutionCatalog
import com.example.data.model.ReminderFrequency
import com.example.data.model.institutionIconUrl
import com.example.data.sync.PlaidProductFocus
import com.example.reminders.PaymentReminders
import com.example.ui.browser.SimpleFinWebContent
import com.example.ui.browser.normalizeTypedUrl
import com.example.ui.components.CategoryDropdownField
import com.example.ui.components.ImageUploadRow
import com.example.ui.components.InstitutionLogo
import com.example.ui.components.ReminderScheduleRow
import java.time.LocalDate

private enum class ConnectPage(val title: String) {
  CHOOSER("Connect account"),
  SIMPLEFIN("SimpleFIN"),
  MANUAL_FORM("New manual account"),
}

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
    imageUri: Uri?,
    websiteUrl: String,
    reminderDate: LocalDate?,
    reminderFrequency: ReminderFrequency?,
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
              subtitle = "Add an account, image, website, and sync reminder",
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
  icon: ImageVector,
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
    imageUri: Uri?,
    websiteUrl: String,
    reminderDate: LocalDate?,
    reminderFrequency: ReminderFrequency?,
  ) -> Unit,
) {
  val context = LocalContext.current
  val focusManager = LocalFocusManager.current

  var title by remember { mutableStateOf("") }
  var pickedImageUri by remember { mutableStateOf<Uri?>(null) }
  var website by remember { mutableStateOf("") }
  var category by remember { mutableStateOf(AccountCategory.CHECKING) }
  var reminderDate by remember { mutableStateOf<LocalDate?>(LocalDate.now()) }
  var reminderFrequency by remember { mutableStateOf(ReminderFrequency.MONTHLY) }

  val photoPickerLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.PickVisualMedia(),
      onResult = { uri ->
        if (uri != null) pickedImageUri = uri
      },
    )

  val notificationPermission =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }

  fun ensureNotificationPermissionIfNeeded() {
    if (
      reminderDate != null &&
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
        !PaymentReminders.canPostNotifications(context)
    ) {
      notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
  }

  val normalizedWebsite = normalizeTypedUrl(website)
  val brand = remember(title) { InstitutionCatalog.matchByInstitutionName(title) }
  val previewLogoUrl =
    if (pickedImageUri == null) institutionIconUrl(normalizedWebsite) else null
  val canOpen = title.isNotBlank() && normalizedWebsite != null

  fun launchImagePicker() {
    photoPickerLauncher.launch(
      PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
    )
  }

  fun openWebsite() {
    val url = normalizedWebsite ?: return
    focusManager.clearFocus()
    ensureNotificationPermissionIfNeeded()
    onCreateAccount(
      title.trim(),
      category,
      pickedImageUri,
      url,
      reminderDate,
      if (reminderDate != null) reminderFrequency else null,
    )
  }

  Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
    Row(verticalAlignment = Alignment.CenterVertically) {
      InstitutionLogo(
        institutionId = brand?.id ?: "custom",
        institutionName = title.ifBlank { "Manual account" },
        logoUrl = previewLogoUrl,
        overrideImageModel = pickedImageUri,
        size = 56.dp,
        modifier = Modifier.clip(CircleShape).clickable { launchImagePicker() },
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

    ImageUploadRow(
      hasImage = pickedImageUri != null,
      onUploadClick = { launchImagePicker() },
      onClearClick = { pickedImageUri = null },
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

    ReminderScheduleRow(
      selectedDate = reminderDate,
      selectedFrequency = reminderFrequency,
      onDateChange = { picked ->
        reminderDate = picked
        if (picked != null) ensureNotificationPermissionIfNeeded()
      },
      onFrequencyChange = { freq ->
        reminderFrequency = freq
        if (reminderDate == null) reminderDate = LocalDate.now()
        ensureNotificationPermissionIfNeeded()
      },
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
