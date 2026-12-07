package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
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
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.manual.PaymentReminderSchedule
import com.example.data.model.AccountCategory
import com.example.data.model.AccountItem
import com.example.data.model.InstitutionCatalog
import com.example.data.model.ReminderFrequency
import com.example.data.model.institutionIconUrl
import com.example.ui.browser.normalizeTypedUrl
import com.example.ui.components.CategoryDropdownField
import com.example.ui.components.ImageUploadRow
import com.example.ui.components.InstitutionLogo
import com.example.ui.components.ReminderScheduleRow
import java.time.LocalDate

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ManualAccountSetupSheet(
  account: AccountItem,
  onDismiss: () -> Unit,
  onSave: (
    title: String,
    category: AccountCategory,
    newImageUri: Uri?,
    clearUploadedImage: Boolean,
    websiteUrl: String?,
    reminderDate: LocalDate?,
    reminderFrequency: ReminderFrequency?,
    openWebsiteAfter: Boolean,
  ) -> Unit,
  onRequestNotificationPermission: () -> Unit = {},
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  val initialSchedule =
    remember(account.id) { PaymentReminderSchedule.resolveSchedule(account) }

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
        Text(
          text = "Custom account",
          style = MaterialTheme.typography.headlineSmall,
          modifier = Modifier.weight(1f),
        )
        IconButton(onClick = onDismiss, modifier = Modifier.testTag("custom_setup_close")) {
          Icon(Icons.Rounded.Close, contentDescription = "Close")
        }
      }
      Spacer(modifier = Modifier.height(12.dp))

      ManualAccountForm(
        accountKey = account.id,
        initialTitle = account.institutionName,
        initialCategory = account.category,
        initialWebsite = account.manualSourceUrl.orEmpty(),
        initialLogoAssetName = account.logoAssetName,
        initialLogoUrl = account.logoUrl,
        initialInstitutionId = account.institutionId,
        initialReminderDate = initialSchedule?.anchorDate,
        initialReminderFrequency = initialSchedule?.frequency ?: ReminderFrequency.MONTHLY,
        isEditMode = true,
        onSubmit = { title, category, newUri, clearImage, url, remDate, remFreq, openWebsite ->
          onSave(title, category, newUri, clearImage, url, remDate, remFreq, openWebsite)
        },
        onRequestNotificationPermission = onRequestNotificationPermission,
      )
    }
  }
}

@Composable
internal fun ManualAccountForm(
  accountKey: String = "new",
  initialTitle: String = "",
  initialCategory: AccountCategory = AccountCategory.CHECKING,
  initialWebsite: String = "",
  initialLogoAssetName: String? = null,
  initialLogoUrl: String? = null,
  initialInstitutionId: String? = null,
  initialReminderDate: LocalDate? = LocalDate.now(),
  initialReminderFrequency: ReminderFrequency = ReminderFrequency.MONTHLY,
  isEditMode: Boolean = false,
  onSubmit: (
    title: String,
    category: AccountCategory,
    newImageUri: Uri?,
    clearUploadedImage: Boolean,
    websiteUrl: String?,
    reminderDate: LocalDate?,
    reminderFrequency: ReminderFrequency?,
    openWebsiteAfter: Boolean,
  ) -> Unit,
  onRequestNotificationPermission: () -> Unit = {},
) {
  val focusManager = LocalFocusManager.current

  var title by remember(accountKey) { mutableStateOf(initialTitle) }
  var pickedImageUri by remember(accountKey) { mutableStateOf<Uri?>(null) }
  var clearUploadedImage by remember(accountKey) { mutableStateOf(false) }
  var website by remember(accountKey) { mutableStateOf(initialWebsite) }
  var category by remember(accountKey) { mutableStateOf(initialCategory) }
  var reminderDate by remember(accountKey) { mutableStateOf(initialReminderDate) }
  var reminderFrequency by remember(accountKey) { mutableStateOf(initialReminderFrequency) }

  val filePickerLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.OpenDocument(),
      onResult = { uri ->
        if (uri != null) {
          pickedImageUri = uri
          clearUploadedImage = false
        }
      },
    )

  val normalizedWebsite = normalizeTypedUrl(website)
  val brand = remember(title) { InstitutionCatalog.matchByInstitutionName(title) }
  val activeAssetName = if (clearUploadedImage) null else initialLogoAssetName
  val previewLogoUrl =
    when {
      pickedImageUri != null -> null
      !activeAssetName.isNullOrBlank() -> null
      normalizedWebsite != null -> institutionIconUrl(normalizedWebsite)
      !clearUploadedImage -> initialLogoUrl
      else -> null
    }
  val hasWebsiteError = website.isNotBlank() && normalizedWebsite == null
  val canSave = title.isNotBlank() && !hasWebsiteError
  val canOpenWebsite = title.isNotBlank() && normalizedWebsite != null

  fun launchFilePicker() {
    filePickerLauncher.launch(arrayOf("image/*"))
  }

  fun submit(openWebsiteAfter: Boolean) {
    if (openWebsiteAfter && normalizedWebsite == null) return
    if (!canSave) return
    focusManager.clearFocus()
    if (reminderDate != null) {
      onRequestNotificationPermission()
    }
    onSubmit(
      title.trim(),
      category,
      pickedImageUri,
      clearUploadedImage,
      normalizedWebsite,
      reminderDate,
      if (reminderDate != null) reminderFrequency else null,
      openWebsiteAfter,
    )
  }

  Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
    Row(verticalAlignment = Alignment.CenterVertically) {
      InstitutionLogo(
        institutionId = brand?.id ?: initialInstitutionId ?: "custom",
        institutionName = title.ifBlank { "Manual account" },
        logoUrl = previewLogoUrl,
        logoAssetName = activeAssetName,
        overrideImageModel = pickedImageUri,
        size = 56.dp,
        modifier = Modifier.clip(CircleShape).clickable { launchFilePicker() },
      )
      Spacer(modifier = Modifier.width(14.dp))
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = title.ifBlank { if (isEditMode) "Custom account" else "New manual account" },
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
      hasImage = pickedImageUri != null || !activeAssetName.isNullOrBlank(),
      onUploadClick = { launchFilePicker() },
      onClearClick = {
        pickedImageUri = null
        clearUploadedImage = true
      },
    )

    OutlinedTextField(
      value = website,
      onValueChange = { website = it },
      label = { Text("Website URL") },
      placeholder = { Text("https://mybank.com/login") },
      supportingText = { Text("Raven opens this site in its private in-app browser.") },
      isError = hasWebsiteError,
      singleLine = true,
      shape = RoundedCornerShape(16.dp),
      keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go),
      keyboardActions =
        KeyboardActions(
          onGo = {
            if (isEditMode) {
              if (canSave) submit(openWebsiteAfter = false)
            } else if (canOpenWebsite) {
              submit(openWebsiteAfter = true)
            }
          }
        ),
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
        if (picked != null) onRequestNotificationPermission()
      },
      onFrequencyChange = { freq ->
        reminderFrequency = freq
        if (reminderDate == null) reminderDate = LocalDate.now()
        onRequestNotificationPermission()
      },
    )

    if (isEditMode) {
      Button(
        onClick = { submit(openWebsiteAfter = false) },
        enabled = canSave,
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth().height(52.dp).testTag("manual_save_button"),
      ) {
        Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(modifier = Modifier.width(8.dp))
        Text("Save")
      }
      OutlinedButton(
        onClick = { submit(openWebsiteAfter = true) },
        enabled = canOpenWebsite,
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth().height(52.dp).testTag("manual_open_website_button"),
      ) {
        Icon(Icons.Rounded.Language, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(modifier = Modifier.width(8.dp))
        Text("Open website")
      }
    } else {
      Button(
        onClick = { submit(openWebsiteAfter = true) },
        enabled = canOpenWebsite,
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth().height(52.dp).testTag("manual_open_website_button"),
      ) {
        Icon(Icons.Rounded.Language, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(modifier = Modifier.width(8.dp))
        Text("Open website")
      }
    }
  }
}
