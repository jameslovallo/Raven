package com.example.ui.components

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp

@Composable
fun RenameInstitutionDialog(
  currentName: String,
  onConfirm: (String) -> Unit,
  onDismiss: () -> Unit,
) {
  var name by remember(currentName) { mutableStateOf(currentName) }
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Rename institution") },
    text = {
      OutlinedTextField(
        value = name,
        onValueChange = { name = it },
        label = { Text("Display name") },
        singleLine = true,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth().testTag("rename_institution_input"),
      )
    },
    confirmButton = {
      TextButton(
        onClick = { onConfirm(name) },
        enabled = name.isNotBlank(),
        modifier = Modifier.testTag("save_institution_name_button"),
      ) {
        Text("Save")
      }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
  )
}

@Composable
fun RemoveOrganizationDialog(
  institutionName: String,
  onConfirm: () -> Unit,
  onDismiss: () -> Unit,
) {
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Remove $institutionName?") },
    text = { Text("This removes the organization and its accounts from sync.") },
    confirmButton = {
      TextButton(
        onClick = onConfirm,
        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
        modifier = Modifier.testTag("confirm_remove_organization"),
      ) {
        Text("Remove")
      }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
  )
}

@Composable
fun PassphraseSetupDialog(
  initialPassphrase: String,
  onConfirm: (String) -> Unit,
  onDismiss: () -> Unit,
) {
  var passphrase by remember(initialPassphrase) { mutableStateOf(initialPassphrase) }
  var showPassphrase by remember { mutableStateOf(false) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Sync passphrase") },
    text = {
      OutlinedTextField(
        value = passphrase,
        onValueChange = { passphrase = it },
        label = { Text("Passphrase") },
        leadingIcon = { Icon(Icons.Rounded.Key, contentDescription = null) },
        trailingIcon = {
          IconButton(onClick = { showPassphrase = !showPassphrase }) {
            Icon(
              imageVector =
                if (showPassphrase) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
              contentDescription = if (showPassphrase) "Hide passphrase" else "Show passphrase",
            )
          }
        },
        visualTransformation =
          if (showPassphrase) VisualTransformation.None else PasswordVisualTransformation(),
        singleLine = true,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth().testTag("sync_passphrase_input"),
      )
    },
    confirmButton = {
      TextButton(
        onClick = { onConfirm(passphrase) },
        enabled = passphrase.isNotBlank(),
        modifier = Modifier.testTag("save_passphrase_button"),
      ) {
        Text("Continue")
      }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
  )
}
