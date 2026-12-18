package com.example.ui.browser

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.manual.CurrencyParser
import com.example.data.model.AccountCategory
import com.example.data.model.formatCurrencyCents
import kotlin.math.abs

@Composable
internal fun ScrapedAccountEditorCard(
  institutionName: String,
  onInstitutionNameChange: (String) -> Unit,
  accountLabel: String,
  onAccountLabelChange: (String) -> Unit,
  balanceInput: String,
  onBalanceInputChange: (String) -> Unit,
  category: AccountCategory,
  onCategoryChange: (AccountCategory) -> Unit,
  selected: Boolean,
  onSelectedChange: (Boolean) -> Unit,
  existingBalanceCents: Long?,
  dateSubtitle: String,
  index: Int,
  tagPrefix: String,
  modifier: Modifier = Modifier,
) {
  Card(
    colors =
      CardDefaults.cardColors(
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        contentColor = MaterialTheme.colorScheme.onSurface,
      ),
    modifier = modifier.fillMaxWidth().testTag("${tagPrefix}_account_$index"),
  ) {
    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Checkbox(
          checked = selected,
          onCheckedChange = onSelectedChange,
          modifier = Modifier.testTag("${tagPrefix}_account_selected_$index"),
        )
        Text(
          text = if (existingBalanceCents != null) "Update existing account" else "Add new account",
          style = MaterialTheme.typography.titleSmall,
          modifier = Modifier.weight(1f),
        )
      }
      OutlinedTextField(
        value = institutionName,
        onValueChange = onInstitutionNameChange,
        label = { Text("Institution") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth().testTag("${tagPrefix}_institution_$index"),
      )
      OutlinedTextField(
        value = accountLabel,
        onValueChange = onAccountLabelChange,
        label = { Text("Account label") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth().testTag("${tagPrefix}_label_$index"),
      )
      OutlinedTextField(
        value = balanceInput,
        onValueChange = onBalanceInputChange,
        label = { Text("Balance") },
        prefix = { Text("$") },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        modifier = Modifier.fillMaxWidth().testTag("${tagPrefix}_balance_$index"),
      )
      Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        AccountCategory.entries.forEach { entry ->
          FilterChip(
            selected = category == entry,
            onClick = { onCategoryChange(entry) },
            label = { Text(entry.displayName) },
          )
        }
      }
      Text(
        text = dateSubtitle,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      existingBalanceCents?.let { existingCents ->
        Text(
          text = "Synced account (current ${formatCurrencyCents(existingCents)})",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.primary,
        )
      }
    }
  }
}

internal fun parseScrapedBalance(input: String): Long? {
  val parsed = CurrencyParser.parse(input) ?: return null
  return if (parsed.cents == Long.MIN_VALUE) null else abs(parsed.cents)
}
