package com.example.ui.browser

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.manual.CurrencyParser
import com.example.data.model.AccountCategory
import com.example.data.model.AccountItem
import java.net.URI
import java.util.Locale
import kotlin.math.abs
import kotlin.math.round

@Composable
internal fun CaptureDialog(
  capture: PendingCapture,
  account: AccountItem?,
  manualAccounts: List<AccountItem>,
  onDismiss: () -> Unit,
  onConfirm: (cents: Long, target: ManualCaptureTarget) -> Unit,
) {
  val parsed = remember(capture.copiedText) { CurrencyParser.parse(capture.copiedText) }
  var amountInput by remember {
    mutableStateOf(
      parsed?.let { String.format(Locale.US, "%.2f", it.cents / 100.0) }.orEmpty()
    )
  }
  var attachToId by remember(account?.id) { mutableStateOf(account?.id) }
  var chooseDifferentTarget by remember { mutableStateOf(account == null) }
  val host = remember(capture.pageUrl) {
    runCatching { URI(capture.pageUrl).host }.getOrNull().orEmpty().removePrefix("www.")
  }
  var institutionName by remember { mutableStateOf(capture.pageTitle.take(40).ifBlank { host }) }
  var accountLabel by remember { mutableStateOf("") }
  var category by remember { mutableStateOf(AccountCategory.CHECKING) }
  val cents = amountInput.trim().toDoubleOrNull()?.let { round(abs(it) * 100).toLong() }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Save balance?") },
    text = {
      Column(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.verticalScroll(rememberScrollState()).imePadding(),
      ) {
        OutlinedTextField(
          value = amountInput,
          onValueChange = { amountInput = it },
          label = { Text("Balance") },
          prefix = { Text("$") },
          singleLine = true,
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
          modifier = Modifier.fillMaxWidth().testTag("capture_amount"),
        )
        if (capture.locator == null) {
          Text(
            "Raven couldn't locate this element reliably on the page for future auto-updates.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
          )
        }
        if (account != null && !chooseDifferentTarget) {
          Text(
            text = "Account: ${account.accountLabel.ifBlank { account.institutionName }}",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          TextButton(
            onClick = { chooseDifferentTarget = true },
            modifier = Modifier.padding(top = 0.dp),
          ) {
            Text("Choose another account")
          }
        } else {
          Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            ChoiceRow(label = "New account", selected = attachToId == null) { attachToId = null }
            manualAccounts.forEach { item ->
              ChoiceRow(
                label = "Update ${item.accountLabel.ifBlank { item.institutionName }}",
                selected = attachToId == item.id,
              ) { attachToId = item.id }
            }
          }
        }
        if (attachToId == null) {
          OutlinedTextField(
            value = institutionName,
            onValueChange = { institutionName = it },
            label = { Text("Institution") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
          )
          OutlinedTextField(
            value = accountLabel,
            onValueChange = { accountLabel = it },
            label = { Text("Account name (optional)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
          )
          Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            AccountCategory.entries.forEach { cat ->
              FilterChip(
                selected = category == cat,
                onClick = { category = cat },
                label = { Text(cat.displayName) },
              )
            }
          }
        }
      }
    },
    confirmButton = {
      TextButton(
        enabled = cents != null && (attachToId != null || institutionName.isNotBlank()),
        onClick = {
          val target =
            attachToId?.let { ManualCaptureTarget.Existing(it) }
              ?: ManualCaptureTarget.NewAccount(institutionName.trim(), accountLabel.trim(), category)
          onConfirm(cents ?: return@TextButton, target)
        },
        modifier = Modifier.testTag("capture_save"),
      ) {
        Text("Save")
      }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
  )
}

@Composable
private fun ChoiceRow(label: String, selected: Boolean, onClick: () -> Unit) {
  Row(
    modifier =
      Modifier.fillMaxWidth().selectable(selected = selected, onClick = onClick).padding(vertical = 2.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    RadioButton(selected = selected, onClick = onClick)
    Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis)
  }
}
