package com.example.ui.screens

import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material3.AlertDialog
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.OrganizationLogic
import com.example.core.SettingsOrganization
import com.example.data.model.InstitutionDestination
import com.example.data.model.SyncProvider
import com.example.ui.browser.normalizeTypedUrl
import com.example.ui.components.EditableModalHeader
import com.example.ui.theme.RavenTonalRoles

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditInstitutionSheet(
  organization: SettingsOrganization,
  linkedAppName: String?,
  onDismiss: () -> Unit,
  onRenameInstitution: (organization: SettingsOrganization, newName: String) -> Unit = { _, _ -> },
  onUpdateInstitutionImage: (
    institutionId: String,
    newImageUri: Uri?,
    clearUploadedImage: Boolean,
  ) -> Unit = { _, _, _ -> },
  onSaveDestination: (
    organization: SettingsOrganization,
    destination: InstitutionDestination,
  ) -> Unit = { _, _ -> },
  onLinkApp: () -> Unit,
  onOpenApp: (packageName: String) -> Unit = {},
  onOpenWebsite: (organization: SettingsOrganization) -> Unit = {},
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  val providerName =
    when (organization.provider) {
      SyncProvider.PLAID -> "Plaid"
      SyncProvider.SIMPLEFIN -> "SimpleFIN"
      SyncProvider.EXPERIAN -> "Experian"
      SyncProvider.CUSTOM -> "Custom"
      SyncProvider.MANUAL -> "Legacy manual"
    }
  val updatedDate =
    remember(organization.lastUpdatedEpochMs) {
      OrganizationLogic.formatOrganizationUpdatedDate(organization.lastUpdatedEpochMs)
    }
  val subtitle = if (updatedDate != null) "$providerName · Updated $updatedDate" else providerName

  var isEditingTitle by remember(organization.key) { mutableStateOf(false) }
  var titleFieldValue by remember(organization.key) {
    mutableStateOf(
      TextFieldValue(
        text = organization.institutionName,
        selection = TextRange(organization.institutionName.length),
      )
    )
  }

  LaunchedEffect(organization.institutionName, isEditingTitle) {
    if (!isEditingTitle && titleFieldValue.text != organization.institutionName) {
      titleFieldValue =
        TextFieldValue(
          text = organization.institutionName,
          selection = TextRange(organization.institutionName.length),
        )
    }
  }

  var showWebsiteDialog by remember(organization.key) { mutableStateOf(false) }
  var websiteInput by remember(organization.key) {
    mutableStateOf((organization.destination as? InstitutionDestination.Website)?.url.orEmpty())
  }

  val commitTitleEdit: () -> Unit = {
    if (isEditingTitle) {
      val trimmed = titleFieldValue.text.trim()
      isEditingTitle = false
      if (trimmed.isNotEmpty() && trimmed != organization.institutionName) {
        onRenameInstitution(organization, trimmed)
      } else {
        titleFieldValue =
          TextFieldValue(
            text = organization.institutionName,
            selection = TextRange(organization.institutionName.length),
          )
      }
    }
  }

  if (showWebsiteDialog) {
    val normalizedWebsite = normalizeTypedUrl(websiteInput)
    val websiteError = websiteInput.isNotBlank() && normalizedWebsite == null
    AlertDialog(
      onDismissRequest = { showWebsiteDialog = false },
      title = { Text("Link to Website") },
      text = {
        OutlinedTextField(
          value = websiteInput,
          onValueChange = { websiteInput = it },
          label = { Text("Website URL") },
          placeholder = { Text("https://example.com") },
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
          singleLine = true,
          isError = websiteError,
          supportingText = {
            if (websiteError) Text("Enter a valid website address")
          },
          shape = RoundedCornerShape(16.dp),
          modifier = Modifier.fillMaxWidth().testTag("edit_institution_website_input"),
        )
      },
      confirmButton = {
        TextButton(
          onClick = {
            val validUrl = normalizedWebsite ?: return@TextButton
            showWebsiteDialog = false
            onSaveDestination(organization, InstitutionDestination.Website(validUrl))
          },
          enabled = normalizedWebsite != null,
          modifier = Modifier.testTag("save_institution_website_button"),
        ) {
          Text("Save")
        }
      },
      dismissButton = {
        TextButton(onClick = { showWebsiteDialog = false }) { Text("Cancel") }
      },
    )
  }

  ModalBottomSheet(
    onDismissRequest = {
      commitTitleEdit()
      onDismiss()
    },
    sheetState = sheetState,
    shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    containerColor = RavenTonalRoles.sheet(),
    contentWindowInsets = { WindowInsets(0, 0, 0, 0) },
  ) {
    Column(
      modifier =
        Modifier.fillMaxWidth()
          .verticalScroll(rememberScrollState())
          .imePadding()
          .windowInsetsPadding(WindowInsets.navigationBars)
          .padding(horizontal = 24.dp)
          .padding(bottom = 28.dp),
    ) {
      EditableModalHeader(
        institutionId = organization.institutionId,
        institutionName = organization.institutionName,
        logoBase64 = organization.logoBase64,
        logoUrl = organization.logoUrl,
        logoAssetName = organization.logoAssetName,
        linkedPackageName = (organization.destination as? InstitutionDestination.App)?.packageName,
        title = titleFieldValue.text.ifBlank { organization.institutionName },
        subtitle = subtitle,
        isEditingTitle = isEditingTitle,
        titleFieldValue = titleFieldValue,
        onTitleFieldValueChange = { titleFieldValue = it },
        onStartEditingTitle = {
          titleFieldValue =
            titleFieldValue.copy(selection = TextRange(titleFieldValue.text.length))
          isEditingTitle = true
        },
        onCommitTitle = commitTitleEdit,
        onPickImageUri = { uri -> onUpdateInstitutionImage(organization.institutionId, uri, false) },
        onClearCustomImage = { onUpdateInstitutionImage(organization.institutionId, null, true) },
        logoTestTag = "edit_institution_logo_button",
        titleTestTag = "edit_institution_title",
        titleInputTestTag = "edit_institution_name_input",
        subtitleTestTag = "edit_institution_provider",
      )

      Spacer(modifier = Modifier.height(20.dp))

      when (val destination = organization.destination) {
        InstitutionDestination.None -> {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            OutlinedButton(
              onClick = {
                commitTitleEdit()
                onLinkApp()
              },
              shape = CircleShape,
              modifier = Modifier.weight(1f).height(52.dp).testTag("edit_institution_link_app"),
            ) {
              Text("Link to App")
            }
            OutlinedButton(
              onClick = {
                commitTitleEdit()
                websiteInput = ""
                showWebsiteDialog = true
              },
              shape = CircleShape,
              modifier = Modifier.weight(1f).height(52.dp).testTag("edit_institution_link_website"),
            ) {
              Text("Link to Website")
            }
          }
        }
        is InstitutionDestination.App,
        is InstitutionDestination.Website -> {
          val isWebsite = destination is InstitutionDestination.Website
          val statusText =
            when (destination) {
              is InstitutionDestination.App ->
                "Linked to ${linkedAppName ?: destination.packageName}"
              is InstitutionDestination.Website ->
                "Linked to ${displayWebsiteLabel(destination.url)}"
              InstitutionDestination.None -> ""
            }

          Surface(
            onClick = {
              commitTitleEdit()
              if (destination is InstitutionDestination.Website) {
                websiteInput = destination.url
                showWebsiteDialog = true
              } else {
                onLinkApp()
              }
            },
            shape = RoundedCornerShape(16.dp),
            color = Color.Transparent,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier =
              Modifier.fillMaxWidth()
                .heightIn(min = 50.dp)
                .testTag("edit_institution_linked_status"),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
              horizontalArrangement = Arrangement.Center,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Icon(
                imageVector = if (isWebsite) Icons.Rounded.Language else Icons.Rounded.Link,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
              )
              Spacer(modifier = Modifier.width(10.dp))
              Text(
                text = statusText,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
          }

          Spacer(modifier = Modifier.height(20.dp))

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            Button(
              onClick = {
                commitTitleEdit()
                when (destination) {
                  is InstitutionDestination.App -> onOpenApp(destination.packageName)
                  is InstitutionDestination.Website -> onOpenWebsite(organization)
                  InstitutionDestination.None -> Unit
                }
              },
              shape = CircleShape,
              modifier =
                Modifier.weight(1f).height(52.dp).testTag("edit_institution_open_destination"),
            ) {
              Text(if (isWebsite) "Open Website" else "Open App")
            }
            OutlinedButton(
              onClick = {
                commitTitleEdit()
                onSaveDestination(organization, InstitutionDestination.None)
              },
              shape = CircleShape,
              modifier = Modifier.weight(0.62f).height(52.dp).testTag("edit_institution_unlink"),
            ) {
              Text("Unlink")
            }
          }
        }
      }
    }
  }
}

private fun displayWebsiteLabel(url: String): String =
  runCatching { Uri.parse(url).host?.removePrefix("www.")?.takeIf { it.isNotBlank() } }.getOrNull()
    ?: url