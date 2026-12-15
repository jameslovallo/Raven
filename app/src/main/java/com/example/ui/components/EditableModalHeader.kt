package com.example.ui.components

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

@Composable
fun EditableModalHeader(
  institutionId: String,
  institutionName: String,
  logoBase64: String?,
  logoUrl: String?,
  logoAssetName: String?,
  linkedPackageName: String?,
  title: String,
  editPlaceholder: String = "",
  subtitle: String,
  isEditingTitle: Boolean,
  titleFieldValue: TextFieldValue,
  onTitleFieldValueChange: (TextFieldValue) -> Unit,
  onStartEditingTitle: () -> Unit,
  onCommitTitle: () -> Unit,
  onPickImageUri: (Uri) -> Unit,
  onClearCustomImage: () -> Unit,
  logoTestTag: String,
  titleTestTag: String,
  titleInputTestTag: String,
  subtitleTestTag: String,
  modifier: Modifier = Modifier,
  overrideImageModel: Any? = null,
  trailingContent: (@Composable RowScope.() -> Unit)? = null,
) {
  var showImageMenu by remember { mutableStateOf(false) }
  val filePickerLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
      if (uri != null) {
        onPickImageUri(uri)
      }
    }
  val focusRequester = remember { FocusRequester() }
  var hadFocus by remember(isEditingTitle) { mutableStateOf(false) }

  LaunchedEffect(isEditingTitle) {
    if (isEditingTitle) {
      onTitleFieldValueChange(
        titleFieldValue.copy(selection = TextRange(titleFieldValue.text.length))
      )
      focusRequester.requestFocus()
    }
  }

  Row(
    modifier = modifier.fillMaxWidth(),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Box {
      Box(
        modifier =
          Modifier.size(52.dp)
            .clip(CircleShape)
            .clickable(role = Role.Button, onClickLabel = "Change $institutionName image") {
              if (!logoAssetName.isNullOrBlank() || overrideImageModel != null) {
                showImageMenu = true
              } else {
                filePickerLauncher.launch(arrayOf("image/*"))
              }
            }
            .testTag(logoTestTag),
        contentAlignment = Alignment.Center,
      ) {
        InstitutionLogo(
          institutionId = institutionId,
          institutionName = institutionName,
          linkedPackageName = linkedPackageName,
          size = 52.dp,
          logoBase64 = logoBase64,
          logoUrl = logoUrl,
          logoAssetName = logoAssetName,
          overrideImageModel = overrideImageModel,
          accessibilityLabel = "Change $institutionName image",
        )
      }
      DropdownMenu(
        expanded = showImageMenu,
        onDismissRequest = { showImageMenu = false },
      ) {
        DropdownMenuItem(
          text = { Text("Choose new image") },
          onClick = {
            showImageMenu = false
            filePickerLauncher.launch(arrayOf("image/*"))
          },
        )
        DropdownMenuItem(
          text = { Text("Remove custom image") },
          onClick = {
            showImageMenu = false
            onClearCustomImage()
          },
        )
      }
    }

    Spacer(modifier = Modifier.width(14.dp))

    Column(modifier = Modifier.weight(1f)) {
      if (isEditingTitle) {
        BasicTextField(
          value = titleFieldValue,
          onValueChange = onTitleFieldValueChange,
          singleLine = true,
          textStyle =
            MaterialTheme.typography.titleLarge.copy(
              fontWeight = FontWeight.SemiBold,
              color = MaterialTheme.colorScheme.onSurface,
            ),
          cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
          keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
          keyboardActions = KeyboardActions(onDone = { onCommitTitle() }),
          modifier =
            Modifier.fillMaxWidth()
              .focusRequester(focusRequester)
              .onFocusChanged { state ->
                if (state.isFocused) {
                  hadFocus = true
                } else if (hadFocus) {
                  onCommitTitle()
                }
              }
              .testTag(titleInputTestTag),
          decorationBox = { innerTextField ->
            Column(modifier = Modifier.fillMaxWidth()) {
              Box(modifier = Modifier.fillMaxWidth()) {
                if (titleFieldValue.text.isEmpty() && editPlaceholder.isNotEmpty()) {
                  Text(
                    text = editPlaceholder,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
                innerTextField()
              }
              HorizontalDivider(
                thickness = 1.5.dp,
                color = MaterialTheme.colorScheme.primary,
              )
            }
          },
        )
      } else {
        Text(
          text = title,
          style = MaterialTheme.typography.titleLarge,
          fontWeight = FontWeight.SemiBold,
          color = MaterialTheme.colorScheme.onSurface,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier =
            Modifier.fillMaxWidth()
              .clip(RoundedCornerShape(8.dp))
              .clickable(onClickLabel = "Edit name") { onStartEditingTitle() }
              .padding(vertical = 1.dp)
              .testTag(titleTestTag),
        )
      }
      Text(
        text = subtitle,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.testTag(subtitleTestTag),
      )
    }

    if (trailingContent != null) {
      trailingContent()
    }
  }
}
