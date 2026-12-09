package com.example.ui.screens

import android.Manifest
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Visibility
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
import androidx.compose.ui.text.style.TextOverflow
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
import com.example.ui.components.InstitutionLogo
import com.example.ui.components.ReminderScheduleRow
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
  onSetAccountHidden: (String, Boolean) -> Unit,
  onSaveAccountReminder: (
    accountId: String,
    reminderDate: LocalDate?,
    reminderFrequency: ReminderFrequency?,
  ) -> Unit = { _, _, _ -> },
  onOpenWebsite: (String) -> Unit = {},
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
  var labelInput by remember(account.id) { mutableStateOf(account.accountLabel) }
  var category by remember(account.id) { mutableStateOf(account.category) }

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
          institutionName = institution.name,
          size = 46.dp,
          logoBase64 = institution.logoBase64,
          logoUrl = institution.logoUrl,
          logoAssetName = institution.logoAssetName,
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
              SyncProvider.EXPERIAN -> "Experian"
              SyncProvider.MANUAL -> "Legacy manual"
            }
          Text(
            text = "${institution.name} · $providerLabel",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.testTag("edit_account_secondary_institution"),
          )
        }
        IconButton(
          onClick = { onSetAccountHidden(account.id, !account.isHidden) },
          modifier = Modifier.testTag("hide_account_button"),
        ) {
          Icon(
            imageVector = if (account.isHidden) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff,
            contentDescription =
              if (account.isHidden) "Show account in overview" else "Hide account from overview",
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }

      Spacer(modifier = Modifier.height(16.dp))
      Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth().testTag("readonly_account_balance"),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = "Current balance",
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

      Text(
        text = "Reminder",
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.primary,
      )
      ReminderScheduleRow(
        selectedDate = reminderDate,
        selectedFrequency = reminderFrequency,
        onDateChange = { reminderDate = it },
        onFrequencyChange = { frequency ->
          reminderFrequency = frequency
          if (reminderDate == null) reminderDate = LocalDate.now()
        },
      )
      Spacer(modifier = Modifier.height(18.dp))

      if (institution.destination is InstitutionDestination.Website) {
        Text(
          text = "Institution website",
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.SemiBold,
          color = MaterialTheme.colorScheme.primary,
        )
        Spacer(modifier = Modifier.height(8.dp))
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

      Button(
        onClick = {
          if (
            reminderDate != null &&
              Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
              !PaymentReminders.canPostNotifications(context)
          ) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
          }
          onSaveAccountReminder(
            account.id,
            reminderDate,
            if (reminderDate != null) reminderFrequency else null,
          )
          onUpdate(account.id, institution.name, labelInput, category)
        },
        enabled = true,
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth().height(52.dp).testTag("update_account_button"),
      ) {
        Text("Update")
      }
    }
  }
}
