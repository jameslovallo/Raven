package com.example.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.ReminderFrequency
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

private val ReminderDateFormatter = DateTimeFormatter.ofPattern("MMM d, yy", Locale.getDefault())

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReminderScheduleRow(
  selectedDate: LocalDate?,
  selectedFrequency: ReminderFrequency,
  onDateChange: (LocalDate?) -> Unit,
  onFrequencyChange: (ReminderFrequency) -> Unit,
  allowClearDate: Boolean = true,
  showHeader: Boolean = true,
  modifier: Modifier = Modifier,
) {
  var showDatePicker by remember { mutableStateOf(false) }
  var frequencyExpanded by remember { mutableStateOf(false) }

  if (showDatePicker) {
    val initialMillis =
      (selectedDate ?: LocalDate.now())
        .atStartOfDay(ZoneOffset.UTC)
        .toInstant()
        .toEpochMilli()
    val datePickerState = rememberDatePickerState(initialSelectedDateMillis = initialMillis)
    DatePickerDialog(
      onDismissRequest = { showDatePicker = false },
      confirmButton = {
        TextButton(
          onClick = {
            val pickedMillis = datePickerState.selectedDateMillis
            if (pickedMillis != null) {
              val date = Instant.ofEpochMilli(pickedMillis).atZone(ZoneOffset.UTC).toLocalDate()
              onDateChange(date)
            }
            showDatePicker = false
          },
          modifier = Modifier.testTag("reminder_date_confirm"),
        ) {
          Text("OK")
        }
      },
      dismissButton = {
        Row {
          if (allowClearDate && selectedDate != null) {
            TextButton(
              onClick = {
                onDateChange(null)
                showDatePicker = false
              },
              modifier = Modifier.testTag("reminder_date_clear"),
            ) {
              Text("Clear")
            }
          }
          TextButton(onClick = { showDatePicker = false }) { Text("Cancel") }
        }
      },
    ) {
      DatePicker(state = datePickerState)
    }
  }

  Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
    if (showHeader) {
      Text(
        text = "Sync reminder",
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.Medium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(10.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Box(modifier = Modifier.weight(1f)) {
        OutlinedTextField(
          value = selectedDate?.format(ReminderDateFormatter) ?: "None",
          onValueChange = {},
          readOnly = true,
          singleLine = true,
          label = { Text("Updates") },
          trailingIcon = {
            Icon(
              imageVector = Icons.Rounded.CalendarToday,
              contentDescription = null,
              modifier = Modifier.size(18.dp),
            )
          },
          shape = RoundedCornerShape(16.dp),
          modifier = Modifier.fillMaxWidth(),
        )
        Box(
          modifier =
            Modifier.matchParentSize()
              .clip(RoundedCornerShape(16.dp))
              .clickable(role = Role.Button, onClickLabel = "Pick reminder date") {
                showDatePicker = true
              }
              .testTag("reminder_date_button")
        )
      }

      ExposedDropdownMenuBox(
        expanded = frequencyExpanded,
        onExpandedChange = { frequencyExpanded = !frequencyExpanded },
        modifier = Modifier.weight(1f).testTag("reminder_frequency_selector"),
      ) {
        OutlinedTextField(
          value = selectedFrequency.displayName,
          onValueChange = {},
          readOnly = true,
          singleLine = true,
          label = { Text("Frequency") },
          trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = frequencyExpanded) },
          shape = RoundedCornerShape(16.dp),
          modifier = Modifier.fillMaxWidth().menuAnchor(MenuAnchorType.PrimaryNotEditable),
        )
        ExposedDropdownMenu(
          expanded = frequencyExpanded,
          onDismissRequest = { frequencyExpanded = false },
        ) {
          ReminderFrequency.entries.forEach { freq ->
            DropdownMenuItem(
              text = { Text(freq.displayName) },
              onClick = {
                onFrequencyChange(freq)
                frequencyExpanded = false
              },
              trailingIcon =
                if (freq == selectedFrequency) {
                  {
                    Icon(
                      Icons.Rounded.Check,
                      contentDescription = null,
                      modifier = Modifier.size(18.dp),
                    )
                  }
                } else {
                  null
                },
            )
          }
        }
      }
    }
  }
}
