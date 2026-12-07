package com.example.ui.screens

import android.Manifest
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.AccountEditLogic
import com.example.data.manual.PaymentReminderSchedule
import com.example.data.model.AccountCategory
import com.example.data.model.AccountItem
import com.example.data.model.ReminderFrequency
import com.example.data.model.SyncProvider
import com.example.data.model.formatCurrencyCents
import com.example.reminders.PaymentReminders
import com.example.ui.browser.normalizeTypedUrl
import com.example.ui.components.CategoryDropdownField
import com.example.ui.components.ImageUploadRow
import com.example.ui.components.InstitutionLogo
import com.example.ui.components.ReminderScheduleRow
import java.time.LocalDate
import java.util.Locale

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
    reminderDate: LocalDate?,
    reminderFrequency: ReminderFrequency?,
    resetBalanceLocation: Boolean,
    newImageUri: Uri?,
    clearUploadedImage: Boolean,
  ) -> Unit = { _, _, _, _, _, _, _ -> },
  onOpenWebsite: (String) -> Unit = {},
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  val isManual = account.provider == SyncProvider.MANUAL
  val context = LocalContext.current

  val initialSchedule =
    remember(account.id) { PaymentReminderSchedule.resolveSchedule(account) }
  var websiteInput by remember(account.id) { mutableStateOf(account.manualSourceUrl.orEmpty()) }
  var reminderDate by remember(account.id) { mutableStateOf(initialSchedule?.anchorDate) }
  var reminderFrequency by remember(account.id) {
    mutableStateOf(initialSchedule?.frequency ?: ReminderFrequency.MONTHLY)
  }
  var pickedImageUri by remember(account.id) { mutableStateOf<Uri?>(null) }
  var clearUploadedImage by remember(account.id) { mutableStateOf(false) }
  var resetLocation by remember(account.id) { mutableStateOf(false) }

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
          logoUrl = if (clearUploadedImage) null else account.logoUrl,
          logoAssetName = if (clearUploadedImage) null else account.logoAssetName,
          overrideImageModel = pickedImageUri,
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
          text = "Website & reminder",
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.SemiBold,
          color = MaterialTheme.colorScheme.primary,
        )
        Spacer(modifier = Modifier.height(8.dp))
        ImageUploadRow(
          hasImage =
            pickedImageUri != null || (!clearUploadedImage && !account.logoAssetName.isNullOrBlank()),
          onUploadClick = {
            filePickerLauncher.launch(arrayOf("image/*"))
          },
          onClearClick = {
            pickedImageUri = null
            clearUploadedImage = true
          },
        )
        Spacer(modifier = Modifier.height(10.dp))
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
        ReminderScheduleRow(
          selectedDate = reminderDate,
          selectedFrequency = reminderFrequency,
          onDateChange = { reminderDate = it },
          onFrequencyChange = { freq ->
            reminderFrequency = freq
            if (reminderDate == null) reminderDate = LocalDate.now()
          },
        )
        Spacer(modifier = Modifier.height(6.dp))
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

      val manualParsedCents =
        if (isManual) AccountEditLogic.parseDollarsToCents(balanceInput) else account.balanceCents

      Button(
        onClick = {
          if (manualParsedCents != null) {
            if (isManual) {
              if (
                reminderDate != null &&
                  Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                  !PaymentReminders.canPostNotifications(context)
              ) {
                notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
              }
              val normalizedWebsite =
                normalizeTypedUrl(websiteInput) ?: websiteInput.trim().takeIf { it.isNotEmpty() }
              onSaveManualSettings(
                account.id,
                normalizedWebsite,
                reminderDate,
                if (reminderDate != null) reminderFrequency else null,
                resetLocation,
                pickedImageUri,
                clearUploadedImage,
              )
            }
            onUpdate(account.id, account.institutionName, labelInput, category, manualParsedCents)
          }
        },
        enabled = manualParsedCents != null,
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth().height(52.dp).testTag("update_account_button"),
      ) {
        Text("Update")
      }
    }
  }
}
