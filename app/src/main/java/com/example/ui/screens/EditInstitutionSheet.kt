package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.core.SettingsOrganization
import com.example.data.model.InstitutionDestination
import com.example.data.model.SyncProvider
import com.example.ui.browser.normalizeTypedUrl
import com.example.ui.components.InstitutionLogo

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditInstitutionSheet(
  organization: SettingsOrganization,
  linkedAppName: String?,
  onDismiss: () -> Unit,
  onUpdate: (
    organization: SettingsOrganization,
    institutionName: String,
    newImageUri: Uri?,
    clearUploadedImage: Boolean,
    destination: InstitutionDestination,
  ) -> Unit,
  onLinkApp: () -> Unit,
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  val providerName =
    when (organization.provider) {
      SyncProvider.PLAID -> "Plaid"
      SyncProvider.SIMPLEFIN -> "SimpleFIN"
      SyncProvider.EXPERIAN -> "Experian"
      SyncProvider.MANUAL -> "Legacy manual"
    }
  var institutionName by remember(organization.key) { mutableStateOf(organization.institutionName) }
  var useWebsite by remember(organization.key) {
    mutableStateOf(organization.destination is InstitutionDestination.Website)
  }
  var clearDestination by remember(organization.key) { mutableStateOf(false) }
  var websiteUrl by remember(organization.key) {
    mutableStateOf((organization.destination as? InstitutionDestination.Website)?.url.orEmpty())
  }
  var pickedImageUri by remember(organization.key) { mutableStateOf<Uri?>(null) }
  var clearUploadedImage by remember(organization.key) { mutableStateOf(false) }
  val filePickerLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
      if (uri != null) {
        pickedImageUri = uri
        clearUploadedImage = false
      }
    }
  val hasCustomImage = !organization.logoAssetName.isNullOrBlank()
  val normalizedWebsite = normalizeTypedUrl(websiteUrl)
  val websiteError = websiteUrl.isNotBlank() && normalizedWebsite == null

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    containerColor = MaterialTheme.colorScheme.surface,
    contentWindowInsets = { WindowInsets(0, 0, 0, 0) },
  ) {
    Column(
      modifier =
        Modifier.fillMaxWidth()
          .verticalScroll(rememberScrollState())
          .imePadding()
          .windowInsetsPadding(WindowInsets.navigationBars)
          .padding(horizontal = 24.dp)
          .padding(bottom = 24.dp),
      verticalArrangement = Arrangement.spacedBy(16.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      Surface(
        modifier =
          Modifier.size(76.dp)
            .clip(CircleShape)
            .clickable { filePickerLauncher.launch(arrayOf("image/*")) }
            .testTag("edit_institution_logo_button"),
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceVariant,
      ) {
        InstitutionLogo(
          institutionId = organization.institutionId,
          institutionName = institutionName,
          size = 76.dp,
          logoBase64 = organization.logoBase64,
          logoUrl = organization.logoUrl,
          logoAssetName = if (clearUploadedImage) null else organization.logoAssetName,
          overrideImageModel = pickedImageUri?.toString(),
          modifier = Modifier.clip(CircleShape),
          accessibilityLabel = "Change $institutionName image",
        )
      }

      Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        Text(
          text = institutionName,
          style = MaterialTheme.typography.headlineSmall,
          fontWeight = FontWeight.SemiBold,
          color = MaterialTheme.colorScheme.onSurface,
          modifier = Modifier.testTag("edit_institution_title"),
        )
        Text(
          text = providerName,
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.testTag("edit_institution_provider"),
        )
      }

      if (useWebsite) {
        OutlinedTextField(
          value = websiteUrl,
          onValueChange = { websiteUrl = it },
          modifier = Modifier.fillMaxWidth().testTag("edit_institution_website_input"),
          label = { Text("Website URL") },
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
          singleLine = true,
          isError = websiteError,
          supportingText = {
            if (websiteError) Text("Enter a valid website address")
          },
        )
      }

      OutlinedButton(
        onClick = {
          useWebsite = false
          clearDestination = false
          onLinkApp()
        },
        modifier = Modifier.fillMaxWidth().testTag("edit_institution_link_app"),
        shape = RoundedCornerShape(16.dp),
      ) {
        Icon(Icons.Rounded.Link, contentDescription = null)
        Spacer(modifier = Modifier.width(8.dp))
        Text(linkedAppName?.let { "Linked to $it" } ?: "Link to an app")
      }

      TextButton(onClick = { useWebsite = true; clearDestination = false }) {
        Text("Use a website instead")
      }
      TextButton(onClick = { useWebsite = false; clearDestination = true }) {
        Text("Clear destination")
      }

      OutlinedTextField(
        value = institutionName,
        onValueChange = { institutionName = it },
        modifier = Modifier.fillMaxWidth().testTag("edit_institution_name_input"),
        label = { Text("Institution name") },
        singleLine = true,
      )

      if (pickedImageUri != null || (hasCustomImage && !clearUploadedImage)) {
        TextButton(
          onClick = {
            pickedImageUri = null
            clearUploadedImage = true
          },
          modifier = Modifier.testTag("edit_institution_clear_image"),
        ) {
          Text("Remove custom image")
        }
      }

      Button(
        onClick = {
          onUpdate(
            organization,
            institutionName,
            pickedImageUri,
            clearUploadedImage,
            if (clearDestination) {
              InstitutionDestination.None
            } else if (useWebsite && normalizedWebsite != null) {
              InstitutionDestination.Website(normalizedWebsite)
            } else if (useWebsite) {
              InstitutionDestination.None
            } else {
              organization.destination
            },
          )
        },
        modifier = Modifier.fillMaxWidth().testTag("edit_institution_update"),
        enabled = institutionName.isNotBlank() && (!useWebsite || !websiteError),
        shape = RoundedCornerShape(18.dp),
      ) {
        Text("Update")
      }
    }
  }
}