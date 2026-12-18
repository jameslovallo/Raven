package com.example.ui.screens

import android.net.Uri
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import com.example.data.manual.CustomScrapeParser
import com.example.data.model.canonicalInstitutionId
import com.example.data.model.institutionIconUrl
import com.example.ui.browser.normalizeTypedUrl
import com.example.ui.components.EditableModalHeader
import com.example.ui.theme.RavenTonalRoles

data class CustomInstitutionConfig(
  val institutionIdOverride: String? = null,
  val institutionName: String,
  val websiteUrl: String,
  val logoUri: Uri? = null,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CustomInstitutionSetupSheet(
  onDismiss: () -> Unit,
  onProceed: (CustomInstitutionConfig) -> Unit,
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  var websiteInput by remember { mutableStateOf("") }
  val normalizedWebsite = normalizeTypedUrl(websiteInput)
  val websiteError = websiteInput.isNotBlank() && normalizedWebsite == null

  var hasEditedName by remember { mutableStateOf(false) }
  var isEditingTitle by remember { mutableStateOf(false) }
  var pickedLogoUri by remember { mutableStateOf<Uri?>(null) }
  var titleFieldValue by remember {
    mutableStateOf(TextFieldValue(text = "", selection = TextRange.Zero))
  }

  val derivedName =
    remember(normalizedWebsite) {
      normalizedWebsite?.let { CustomScrapeParser.deriveInstitutionNameFromUrl(it) }
    }
  val displayName =
    titleFieldValue.text.trim().ifBlank { derivedName ?: "Custom Institution" }
  val resolvedInstitutionId =
    remember(displayName) { canonicalInstitutionId(displayName) }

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
          .verticalScroll(rememberScrollState())
          .imePadding()
          .windowInsetsPadding(WindowInsets.navigationBars)
          .padding(horizontal = 24.dp)
          .padding(bottom = 28.dp),
    ) {
      EditableModalHeader(
        institutionId = resolvedInstitutionId,
        institutionName = displayName,
        logoBase64 = null,
        logoUrl = normalizedWebsite?.let { institutionIconUrl(it) },
        logoAssetName = null,
        overrideImageModel = pickedLogoUri,
        linkedPackageName = null,
        title = displayName,
        editPlaceholder = derivedName ?: "Institution name",
        subtitle = "Custom",
        isEditingTitle = isEditingTitle,
        titleFieldValue = titleFieldValue,
        onTitleFieldValueChange = {
          hasEditedName = true
          titleFieldValue = it
        },
        onStartEditingTitle = {
          val initialText =
            if (hasEditedName) titleFieldValue.text else derivedName.orEmpty()
          titleFieldValue =
            TextFieldValue(text = initialText, selection = TextRange(initialText.length))
          isEditingTitle = true
        },
        onCommitTitle = {
          isEditingTitle = false
          val trimmed = titleFieldValue.text.trim()
          if (trimmed.isEmpty()) {
            hasEditedName = false
            titleFieldValue = TextFieldValue(text = "", selection = TextRange.Zero)
          }
        },
        onPickImageUri = { uri -> pickedLogoUri = uri },
        onClearCustomImage = { pickedLogoUri = null },
        logoTestTag = "custom_institution_logo_button",
        titleTestTag = "custom_institution_title",
        titleInputTestTag = "custom_institution_name_input",
        subtitleTestTag = "custom_institution_provider",
      )

      Spacer(modifier = Modifier.height(20.dp))

      OutlinedTextField(
        value = websiteInput,
        onValueChange = { next ->
          websiteInput = next
          if (!hasEditedName && !isEditingTitle) {
            val nextUrl = normalizeTypedUrl(next)
            val nextName = nextUrl?.let { CustomScrapeParser.deriveInstitutionNameFromUrl(it) }.orEmpty()
            titleFieldValue = TextFieldValue(text = nextName, selection = TextRange(nextName.length))
          }
        },
        label = { Text("Website *") },
        placeholder = { Text("https://example.com") },
        leadingIcon = { Icon(Icons.Rounded.Language, contentDescription = null) },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
        singleLine = true,
        isError = websiteError,
        supportingText = {
          if (websiteError) {
            Text("Enter a valid website address")
          } else {
            Text("Required to open your institution website")
          }
        },
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth().testTag("custom_institution_website_input"),
      )

      Spacer(modifier = Modifier.height(20.dp))

      Button(
        onClick = {
          val validUrl = normalizedWebsite ?: return@Button
          isEditingTitle = false
          onProceed(
            CustomInstitutionConfig(
              institutionName = displayName,
              websiteUrl = validUrl,
              logoUri = pickedLogoUri,
            )
          )
        },
        enabled = normalizedWebsite != null,
        shape = CircleShape,
        modifier = Modifier.fillMaxWidth().height(52.dp).testTag("custom_institution_proceed_button"),
      ) {
        Text("Proceed")
      }
    }
  }
}
