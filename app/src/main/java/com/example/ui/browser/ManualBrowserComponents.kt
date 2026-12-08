package com.example.ui.browser

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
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
internal fun BrowserToolbar(
  account: AccountItem?,
) {
  Row(
    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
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
      Spacer(modifier = Modifier.width(8.dp))
    }
    Text(
      text = account?.institutionName ?: "Website",
      style = MaterialTheme.typography.titleSmall,
      fontWeight = FontWeight.SemiBold,
      color = MaterialTheme.colorScheme.onSurface,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
      modifier = Modifier.weight(1f).testTag("browser_title"),
    )
  }
}

@Composable
internal fun BrowserControls(
  canGoBack: Boolean,
  canGoForward: Boolean,
  wandArmed: Boolean,
  onClose: () -> Unit,
  onBack: () -> Unit,
  onForward: () -> Unit,
  onReload: () -> Unit,
  onToggleWand: () -> Unit,
) {
  val controlColors =
    IconButtonDefaults.iconButtonColors(
      contentColor = MaterialTheme.colorScheme.onSurface,
      disabledContentColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f),
    )
  Surface(
    modifier = Modifier.fillMaxWidth().testTag("browser_navigation_controls"),
    color = MaterialTheme.colorScheme.surfaceContainerHigh,
    contentColor = MaterialTheme.colorScheme.onSurface,
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 2.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      IconButton(
        onClick = onBack,
        enabled = canGoBack,
        colors = controlColors,
        modifier = Modifier.testTag("browser_back"),
      ) {
        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
      }
      IconButton(
        onClick = onForward,
        enabled = canGoForward,
        colors = controlColors,
        modifier = Modifier.testTag("browser_forward"),
      ) {
        Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = "Forward")
      }
      IconButton(
        onClick = onReload,
        colors = controlColors,
        modifier = Modifier.testTag("browser_reload"),
      ) {
        Icon(Icons.Rounded.Refresh, contentDescription = "Reload")
      }
      IconButton(
        onClick = onToggleWand,
        modifier =
          Modifier.background(
              color =
                if (wandArmed) MaterialTheme.colorScheme.primaryContainer
                else MaterialTheme.colorScheme.surface,
              shape = CircleShape,
            )
            .testTag("browser_magic_wand"),
      ) {
        Icon(
          imageVector = Icons.Rounded.AutoFixHigh,
          contentDescription = if (wandArmed) "Stop picking balance" else "Pick balance",
          tint =
            if (wandArmed) MaterialTheme.colorScheme.onPrimaryContainer
            else MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      IconButton(
        onClick = onClose,
        colors = controlColors,
        modifier = Modifier.testTag("browser_close"),
      ) {
        Icon(Icons.Rounded.Close, contentDescription = "Close browser")
      }
    }
  }
}

@Composable
internal fun BrowserHint(text: String, success: Boolean) {
  Row(
    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    if (success) {
      Icon(
        Icons.Rounded.CheckCircle,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.primary,
        modifier = Modifier.size(16.dp),
      )
      Spacer(modifier = Modifier.width(8.dp))
    }
    Text(
      text = text,
      style = MaterialTheme.typography.labelMedium,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
      modifier = Modifier.weight(1f).testTag("browser_hint"),
    )
  }
}
