package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.AccountCategory
import com.example.data.model.InstitutionCatalog
import com.example.data.model.ReminderFrequency
import com.example.data.model.institutionIconUrl
import com.example.ui.browser.normalizeTypedUrl
import com.example.ui.components.CategoryDropdownField
import com.example.ui.components.ImageUploadRow
import com.example.ui.components.InstitutionLogo
import com.example.ui.components.ReminderScheduleRow
import java.time.LocalDate

@Composable
internal fun CustomAccountSetupFlow(
  step: Int,
  onStepChange: (Int) -> Unit,
  onContinue: (
    institutionName: String,
    accountLabel: String,
    category: AccountCategory,
    imageUri: Uri?,
    websiteUrl: String,
    reminderDate: LocalDate?,
    reminderFrequency: ReminderFrequency?,
  ) -> Unit,
  onRequestNotificationPermission: () -> Unit,
) {
  var institutionName by remember { mutableStateOf("") }
  var accountLabel by remember { mutableStateOf("") }
  var website by remember { mutableStateOf("") }
  var imageUri by remember { mutableStateOf<Uri?>(null) }
  var category by remember { mutableStateOf(AccountCategory.CHECKING) }
  var reminderDate by remember { mutableStateOf<LocalDate?>(LocalDate.now()) }
  var reminderFrequency by remember { mutableStateOf(ReminderFrequency.MONTHLY) }
  val cleanWebsite = normalizeTypedUrl(website)
  val brand = remember(institutionName) { InstitutionCatalog.matchByInstitutionName(institutionName) }
  val filePickerLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
      if (uri != null) imageUri = uri
    }

  Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
    if (step == 0) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        InstitutionLogo(
          institutionId = brand?.id ?: "custom",
          institutionName = institutionName.ifBlank { "Institution" },
          logoUrl = if (imageUri == null) institutionIconUrl(cleanWebsite) else null,
          overrideImageModel = imageUri,
          size = 56.dp,
          modifier = Modifier.clip(CircleShape).clickable { filePickerLauncher.launch(arrayOf("image/*")) },
        )
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = institutionName.ifBlank { "Institution details" },
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          Text(
            text = "Step 1 of 2 · Institution",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
      OutlinedTextField(
        value = institutionName,
        onValueChange = { institutionName = it },
        label = { Text("Institution name") },
        placeholder = { Text("e.g. My local credit union") },
        singleLine = true,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth().testTag("manual_institution_name"),
      )
      ImageUploadRow(
        hasImage = imageUri != null,
        onUploadClick = { filePickerLauncher.launch(arrayOf("image/*")) },
        onClearClick = { imageUri = null },
      )
      OutlinedTextField(
        value = website,
        onValueChange = { website = it },
        label = { Text("Website URL") },
        placeholder = { Text("https://mybank.com/login") },
        supportingText = {
          if (website.isNotBlank() && cleanWebsite == null) Text("Enter a valid website address")
          else Text("Raven opens this site in its private in-app browser.")
        },
        isError = website.isNotBlank() && cleanWebsite == null,
        singleLine = true,
        shape = RoundedCornerShape(16.dp),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
        modifier = Modifier.fillMaxWidth().testTag("manual_institution_website"),
      )
      Button(
        onClick = { onStepChange(1) },
        enabled = institutionName.isNotBlank() && cleanWebsite != null,
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth().height(52.dp).testTag("manual_institution_continue"),
      ) {
        Text("Continue")
      }
    } else {
      Text(
        text = "Account details",
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.SemiBold,
      )
      Text(
        text = "Step 2 of 2 · $institutionName",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      OutlinedTextField(
        value = accountLabel,
        onValueChange = { accountLabel = it },
        label = { Text("Account name") },
        placeholder = { Text("e.g. Checking or Rewards Visa") },
        singleLine = true,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth().testTag("manual_account_label"),
      )
      CategoryDropdownField(
        selected = category,
        onSelected = { category = it },
        modifier = Modifier.fillMaxWidth().testTag("manual_category_selector"),
      )
      ReminderScheduleRow(
        selectedDate = reminderDate,
        selectedFrequency = reminderFrequency,
        onDateChange = { date ->
          reminderDate = date
          if (date != null) onRequestNotificationPermission()
        },
        onFrequencyChange = { frequency ->
          reminderFrequency = frequency
          if (reminderDate == null) reminderDate = LocalDate.now()
          onRequestNotificationPermission()
        },
      )
      Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Button(
          onClick = { onStepChange(0) },
          shape = RoundedCornerShape(18.dp),
          modifier = Modifier.weight(1f).height(52.dp).testTag("manual_account_back"),
        ) {
          Text("Back")
        }
        Button(
          onClick = {
            if (reminderDate != null) onRequestNotificationPermission()
            onContinue(
              institutionName.trim(),
              accountLabel.trim(),
              category,
              imageUri,
              cleanWebsite.orEmpty(),
              reminderDate,
              if (reminderDate == null) null else reminderFrequency,
            )
          },
          enabled = accountLabel.isNotBlank() && cleanWebsite != null,
          shape = RoundedCornerShape(18.dp),
          modifier = Modifier.weight(1f).height(52.dp).testTag("manual_account_continue"),
        ) {
          Text("Continue")
        }
      }
    }
  }
}