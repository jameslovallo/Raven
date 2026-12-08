package com.example.ui.screens

import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.AccountCategory
import com.example.data.model.ReminderFrequency
import com.example.data.sync.PlaidProductFocus
import com.example.ui.browser.SimpleFinWebContent
import java.time.LocalDate

private enum class ConnectPage(val title: String) {
  CHOOSER("Connect account"),
  SIMPLEFIN("SimpleFIN"),
  MANUAL_FORM("New manual account"),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddAccountSheet(
  isSyncing: Boolean,
  onDismiss: () -> Unit,
  onLaunchPlaidLink: (PlaidProductFocus) -> Unit,
  onConnectSimpleFin: (String) -> Unit,
  onCreateManualAccount: (
    title: String,
    accountLabel: String,
    category: AccountCategory,
    imageUri: Uri?,
    websiteUrl: String,
    reminderDate: LocalDate?,
    reminderFrequency: ReminderFrequency?,
  ) -> Unit,
  onRequestNotificationPermission: () -> Unit = {},
  onStartExperianImport: () -> Unit = {},
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  var page by remember { mutableStateOf(ConnectPage.CHOOSER) }
  var manualSetupStep by remember { mutableIntStateOf(0) }

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
  ) {
    Column(
      modifier =
        Modifier.fillMaxWidth()
          .windowInsetsPadding(WindowInsets.navigationBars)
          .imePadding()
          .verticalScroll(rememberScrollState())
          .padding(horizontal = 24.dp)
          .padding(bottom = 28.dp)
    ) {
      Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        if (page != ConnectPage.CHOOSER) {
          IconButton(
            onClick = {
              if (page == ConnectPage.MANUAL_FORM && manualSetupStep > 0) {
                manualSetupStep = 0
              } else {
                page = ConnectPage.CHOOSER
                manualSetupStep = 0
              }
            },
            modifier = Modifier.testTag("connect_back"),
          ) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
          }
        }
        Text(
          text =
            if (page == ConnectPage.MANUAL_FORM) {
              if (manualSetupStep == 0) "Institution details" else "Account details"
            } else {
              page.title
            },
          style = MaterialTheme.typography.headlineSmall,
          modifier = Modifier.weight(1f),
        )
        if (page != ConnectPage.CHOOSER) {
          IconButton(onClick = onDismiss, modifier = Modifier.testTag("connect_close")) {
            Icon(Icons.Rounded.Close, contentDescription = "Close")
          }
        }
      }
      Spacer(modifier = Modifier.height(12.dp))

      when (page) {
        ConnectPage.CHOOSER -> {
          Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            ConnectChoiceButton(
              icon = Icons.Rounded.AccountBalance,
              title = "Plaid",
              subtitle = "Banks, cards and loans with live sync",
              tag = "connect_choice_plaid",
            ) {
              onDismiss()
              onLaunchPlaidLink(PlaidProductFocus.ALL)
            }
            ConnectChoiceButton(
              icon = Icons.Rounded.Sync,
              title = "SimpleFIN",
              subtitle = "Credit unions, loan servicers and retirement accounts",
              tag = "connect_choice_simplefin",
            ) { page = ConnectPage.SIMPLEFIN }
            ConnectChoiceButton(
              icon = Icons.Rounded.AccountBalance,
              title = "Experian",
              subtitle = "Review accounts from your credit report",
              tag = "connect_choice_experian",
            ) {
              onStartExperianImport()
              onDismiss()
            }
            ConnectChoiceButton(
              icon = Icons.Rounded.Language,
              title = "Manual",
              subtitle = "Add an account, image, website, and sync reminder",
              tag = "connect_choice_manual",
            ) {
              manualSetupStep = 0
              page = ConnectPage.MANUAL_FORM
            }
          }
        }
        ConnectPage.SIMPLEFIN -> {
          SimpleFinWebContent(
            isSyncing = isSyncing,
            onToken = { token ->
              onConnectSimpleFin(token)
              onDismiss()
            },
          )
        }
        ConnectPage.MANUAL_FORM -> {
          CustomAccountSetupFlow(
            step = manualSetupStep,
            onStepChange = { manualSetupStep = it },
            onContinue = { title, accountLabel, category, imageUri, websiteUrl, reminderDate, reminderFreq ->
              onCreateManualAccount(
                title,
                accountLabel,
                category,
                imageUri,
                websiteUrl,
                reminderDate,
                reminderFreq,
              )
              onDismiss()
            },
            onRequestNotificationPermission = onRequestNotificationPermission,
          )
        }
      }
    }
  }
}

@Composable
private fun ConnectChoiceButton(
  icon: ImageVector,
  title: String,
  subtitle: String,
  tag: String,
  onClick: () -> Unit,
) {
  Surface(
    onClick = onClick,
    shape = RoundedCornerShape(20.dp),
    color = MaterialTheme.colorScheme.surfaceContainerHigh,
    modifier = Modifier.fillMaxWidth().testTag(tag),
  ) {
    Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
      Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
      Spacer(modifier = Modifier.width(14.dp))
      Column(modifier = Modifier.weight(1f)) {
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        Text(
          subtitle,
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
  }
}
