package com.example.ui.browser

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.AccountItem
import com.example.ui.components.InstitutionLogo

@Composable
internal fun BrowserHeaderBar(
  account: AccountItem?,
  onClose: () -> Unit,
) {
  Row(
    modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 6.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    if (account != null) {
      InstitutionLogo(
        institutionId = account.institutionId,
        institutionName = account.institutionName,
        size = 28.dp,
        logoBase64 = account.logoBase64,
        logoUrl = account.logoUrl,
        logoAssetName = account.logoAssetName,
      )
      Spacer(modifier = Modifier.width(10.dp))
    }
    Text(
      text = account?.institutionName ?: "Website",
      style = MaterialTheme.typography.titleMedium,
      fontWeight = FontWeight.SemiBold,
      color = MaterialTheme.colorScheme.onSurface,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
      modifier = Modifier.weight(1f),
    )
    Spacer(modifier = Modifier.width(8.dp))
    FilledTonalButton(
      onClick = onClose,
      shape = RoundedCornerShape(18.dp),
      contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
      modifier = Modifier.heightIn(min = 48.dp).testTag("browser_close"),
    ) {
      Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(18.dp))
      Spacer(modifier = Modifier.width(6.dp))
      Text("Close")
    }
  }
}

@Composable
internal fun BrowserToolbar(
  canGoBack: Boolean,
  canGoForward: Boolean,
  wandArmed: Boolean,
  onBack: () -> Unit,
  onForward: () -> Unit,
  onReload: () -> Unit,
  onToggleWand: () -> Unit,
) {
  Row(
    modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    IconButton(onClick = onBack, enabled = canGoBack) {
      Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
    }
    IconButton(onClick = onForward, enabled = canGoForward) {
      Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = "Forward")
    }
    IconButton(onClick = onReload) {
      Icon(Icons.Rounded.Refresh, contentDescription = "Reload")
    }
    Spacer(modifier = Modifier.weight(1f))
    FilterChip(
      selected = wandArmed,
      onClick = onToggleWand,
      leadingIcon = {
        Icon(
          imageVector = Icons.Rounded.AutoFixHigh,
          contentDescription = null,
          modifier = Modifier.size(18.dp),
        )
      },
      label = {
        Text(
          text = if (wandArmed) "Tap balance" else "Pick balance",
          fontWeight = FontWeight.SemiBold,
        )
      },
      colors =
        FilterChipDefaults.filterChipColors(
          selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
          selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
          selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
        ),
      shape = RoundedCornerShape(20.dp),
      modifier = Modifier.padding(end = 6.dp).testTag("browser_magic_wand"),
    )
  }
}

@Composable
internal fun BrowserHint(text: String, success: Boolean) {
  Surface(
    color =
      if (success) MaterialTheme.colorScheme.primaryContainer
      else MaterialTheme.colorScheme.surfaceContainerHigh,
    shape = RoundedCornerShape(12.dp),
    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
  ) {
    Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
      if (success) {
        Icon(
          Icons.Rounded.CheckCircle,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.primary,
          modifier = Modifier.size(18.dp),
        )
        Spacer(modifier = Modifier.width(8.dp))
      }
      Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        modifier = Modifier.testTag("browser_hint"),
      )
    }
  }
}
