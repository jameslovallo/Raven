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
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import com.example.data.manual.PaymentReminderSchedule
import com.example.data.model.AccountCategory
import com.example.data.model.AccountItem
import com.example.data.model.InstitutionDestination
import com.example.data.model.InstitutionItem
import com.example.data.model.ReminderFrequency
import com.example.data.model.SyncProvider
import com.example.data.model.formatCurrencyCents
import com.example.reminders.PaymentReminders
import com.example.ui.components.CategoryDropdownField
import com.example.ui.components.EditableModalHeader
import com.example.ui.components.ReminderScheduleRow
import com.example.ui.theme.RavenTonalRoles
import java.time.LocalDate

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditAccountSheet(
  account: AccountItem,
  institution: InstitutionItem,
  linkedPackageName: String? = null,
  onDismiss: () -> Unit,
  onUpdate: (
    accountId: String,
    institutionName: String,
    accountLabel: String,
    category: AccountCategory,
  ) -> Unit,
  onSaveAccountReminder: (
    accountId: String,
    reminderDate: LocalDate?,
    reminderFrequency: ReminderFrequency?,
  ) -> Unit = { _, _, _ -> },
  onUpdateInstitutionImage: (
    institutionId: String,
    newImageUri: Uri?,
    clearUploadedImage: Boolean,
  ) -> Unit = { _, _, _ -> },
  onSync: (SyncProvider) -> Unit = {},
  onSyncAccount: (AccountItem) -> Unit = {},
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  val context = LocalContext.current

  val initialSchedule =
    remember(account.id) { PaymentReminderSchedule.resolveSchedule(account) }
  var reminderDate by remember(account.id) { mutableStateOf(initialSchedule?.anchorDate) }
  var reminderFrequency by remember(account.id) {
    mutableStateOf(initialSchedule?.frequency ?: ReminderFrequency.MONTHLY)
  }

  val notificationPermission =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
  var isEditingTitle by remember(account.id) { mutableStateOf(false) }
  var labelFieldValue by remember(account.id) {
    mutableStateOf(
      TextFieldValue(
        text = account.accountLabel,
        selection = TextRange(account.accountLabel.length),
      )
    )
  }
  var category by remember(account.id) { mutableStateOf(account.category) }

  val primaryTitle =
    labelFieldValue.text.trim().ifBlank { account.accountLabel.ifBlank { category.displayName } }
  val providerLabel =
    when (account.provider) {
      SyncProvider.PLAID -> "Plaid"
      SyncProvider.SIMPLEFIN -> "SimpleFIN"
      SyncProvider.EXPERIAN -> "Experian"
      SyncProvider.CUSTOM -> "Custom"
      SyncProvider.MANUAL -> "Legacy manual"
    }

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    containerColor = RavenTonalRoles.sheet(),
    contentWindowInsets = { WindowInsets(0, 0, 0, 0) },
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
      EditableModalHeader(
        institutionId = account.institutionId,
        institutionName = institution.name,
        logoBase64 = institution.logoBase64,
        logoUrl = institution.logoUrl,
        logoAssetName = institution.logoAssetName,
        linkedPackageName =
          linkedPackageName?.takeIf { it.isNotBlank() }
            ?: (institution.destination as? InstitutionDestination.App)?.packageName,
        title = primaryTitle,
        editPlaceholder = category.displayName,
        subtitle = "$providerLabel · ${institution.name}",
        isEditingTitle = isEditingTitle,
        titleFieldValue = labelFieldValue,
        onTitleFieldValueChange = { labelFieldValue = it },
        onStartEditingTitle = {
          labelFieldValue =
            labelFieldValue.copy(selection = TextRange(labelFieldValue.text.length))
          isEditingTitle = true
        },
        onCommitTitle = { isEditingTitle = false },
        onPickImageUri = { uri -> onUpdateInstitutionImage(institution.id, uri, false) },
        onClearCustomImage = { onUpdateInstitutionImage(institution.id, null, true) },
        logoTestTag = "edit_account_logo_button",
        titleTestTag = "edit_account_primary_title",
        titleInputTestTag = "edit_label_input",
        subtitleTestTag = "edit_account_secondary_institution",
      )

      Spacer(modifier = Modifier.height(20.dp))

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        val isStale = remember(account) { PaymentReminderSchedule.isAccountStale(account) }
        val formattedBalance =
          formatCurrencyCents(
            cents = account.balanceCents,
            currencyCode = account.currency,
            showNegativeSign = category.isLiability,
          )
        OutlinedTextField(
          value = if (isStale) "${formattedBalance}?" else formattedBalance,
          onValueChange = {},
          readOnly = true,
          enabled = false,
          singleLine = true,
          label = { Text("Balance") },
          shape = RoundedCornerShape(16.dp),
          colors =
            OutlinedTextFieldDefaults.colors(
              disabledTextColor =
                if (isStale) MaterialTheme.colorScheme.error
                else MaterialTheme.colorScheme.onSurface,
              disabledBorderColor = MaterialTheme.colorScheme.outline,
              disabledLabelColor = MaterialTheme.colorScheme.onSurfaceVariant,
            ),
          modifier = Modifier.weight(1f).testTag("readonly_account_balance"),
        )
        CategoryDropdownField(
          selected = category,
          onSelected = { category = it },
          modifier = Modifier.weight(1f).testTag("edit_category_selector"),
        )
      }

      Spacer(modifier = Modifier.height(10.dp))

      ReminderScheduleRow(
        selectedDate = reminderDate,
        selectedFrequency = reminderFrequency,
        onDateChange = { reminderDate = it },
        onFrequencyChange = { frequency ->
          reminderFrequency = frequency
          if (reminderDate == null) reminderDate = LocalDate.now()
        },
        showHeader = false,
      )

      Spacer(modifier = Modifier.height(20.dp))

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Button(
          onClick = {
            isEditingTitle = false
            if (
              reminderDate != null &&
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                !PaymentReminders.canPostNotifications(context)
            ) {
              notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
            onUpdate(account.id, institution.name, labelFieldValue.text, category)
            onSaveAccountReminder(
              account.id,
              reminderDate,
              if (reminderDate != null) reminderFrequency else null,
            )
          },
          enabled = true,
          shape = CircleShape,
          modifier = Modifier.weight(1f).height(52.dp).testTag("update_account_button"),
        ) {
          Text("Save")
        }
        if (account.provider != SyncProvider.MANUAL) {
          OutlinedButton(
            onClick = {
              isEditingTitle = false
              onSync(account.provider)
              onSyncAccount(account)
            },
            shape = CircleShape,
            modifier = Modifier.weight(0.62f).height(52.dp).testTag("sync_account_button"),
          ) {
            Text("Sync")
          }
        }
      }
    }
  }
}
