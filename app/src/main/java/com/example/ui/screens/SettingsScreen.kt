package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.core.OrganizationLogic
import com.example.core.SettingsOrganization
import com.example.data.model.AccountItem
import com.example.data.model.InstitutionItem
import com.example.data.model.LinkedConnection
import com.example.data.model.SyncMetadata
import com.example.data.model.SyncProvider
import com.example.ui.components.CrossDeviceSyncSection
import com.example.ui.components.InstitutionsSection
import com.example.ui.components.PassphraseSetupDialog
import com.example.ui.components.RemoveOrganizationDialog
import com.example.ui.theme.RavenTonalRoles

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
  accounts: List<AccountItem>,
  connections: List<LinkedConnection>,
  institutions: List<InstitutionItem>,
  syncMetadata: SyncMetadata,
  savedPassphraseHint: String,
  isSyncing: Boolean,
  onEditInstitution: (SettingsOrganization) -> Unit,
  onEditAccount: (AccountItem) -> Unit,
  onSetAccountHidden: (String, Boolean) -> Unit,
  onRemoveOrganization: (connectionId: String?, institutionId: String, institutionName: String) -> Unit,
  onDismiss: () -> Unit,
  onSetupSync: (String) -> Unit,
  onPickLocalFolder: () -> Unit,
  onUnlinkLocalFolder: () -> Unit,
  onConnectDrive: (String) -> Unit = {},
  onDisconnectDrive: () -> Unit,
  onOpenProviderFlow: (SyncProvider) -> Unit = {},
) {
  var showPassphraseSetup by remember { mutableStateOf(false) }
  var pendingRemovalOrg by remember { mutableStateOf<SettingsOrganization?>(null) }

  val organizations =
    remember(accounts, connections, institutions) {
      OrganizationLogic.buildSettingsOrganizations(accounts, connections, institutions)
    }


  pendingRemovalOrg?.let { org ->
    RemoveOrganizationDialog(
      institutionName = org.institutionName,
      onConfirm = {
        onRemoveOrganization(org.connectionId, org.institutionId, org.institutionName)
        pendingRemovalOrg = null
      },
      onDismiss = { pendingRemovalOrg = null },
    )
  }

  if (showPassphraseSetup) {
    PassphraseSetupDialog(
      initialPassphrase = savedPassphraseHint,
      onConfirm = { entered ->
        onSetupSync(entered)
        onPickLocalFolder()
        showPassphraseSetup = false
      },
      onDismiss = { showPassphraseSetup = false },
    )
  }

  BackHandler(onBack = onDismiss)

  val backdropColor = RavenTonalRoles.topBackdrop()
  val topBarColor = RavenTonalRoles.topAppBar()
  val cardColor = RavenTonalRoles.topBackdropCard()
  val navBarBottomPadding = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

  Scaffold(
    modifier =
      Modifier.fillMaxSize().pointerInput(Unit) {
        awaitPointerEventScope {
          while (true) {
            awaitPointerEvent().changes.forEach { it.consume() }
          }
        }
      },
    containerColor = backdropColor,
    contentWindowInsets = WindowInsets(0, 0, 0, 0),
    topBar = {
      TopAppBar(
        title = {
          Text(
            text = "Settings",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold,
          )
        },
        navigationIcon = {
          IconButton(onClick = onDismiss, modifier = Modifier.testTag("settings_back")) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
          }
        },
        actions = {
          Surface(
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.secondaryContainer,
            modifier = Modifier.padding(end = 12.dp),
          ) {
            Text(
              text = "v${BuildConfig.APP_VERSION_NAME}",
              style = MaterialTheme.typography.labelMedium,
              color = MaterialTheme.colorScheme.onSecondaryContainer,
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            )
          }
        },
        colors = TopAppBarDefaults.topAppBarColors(containerColor = topBarColor),
      )
    },
  ) { innerPadding ->
    Column(
      modifier =
        Modifier.fillMaxSize()
          .padding(top = innerPadding.calculateTopPadding())
          .verticalScroll(rememberScrollState())
          .imePadding()
          .padding(
            start = 20.dp,
            end = 20.dp,
            top = 12.dp,
            bottom = navBarBottomPadding + 32.dp,
          ),
      verticalArrangement = Arrangement.spacedBy(28.dp),
    ) {
      AnimatedVisibility(visible = isSyncing) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
          Text(
            text = "Syncing...",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.primary,
          )
        }
      }

      InstitutionsSection(
        organizations = organizations,
        accounts = accounts,
        cardColor = cardColor,
        onEditInstitution = onEditInstitution,
        onEditAccount = onEditAccount,
        onSetAccountHidden = onSetAccountHidden,
        onRemoveClick = { pendingRemovalOrg = it },
        onOpenProviderFlow = onOpenProviderFlow,
      )

      CrossDeviceSyncSection(
        syncMetadata = syncMetadata,
        isSyncing = isSyncing,
        cardColor = cardColor,
        onChooseFolder = {
          if (!syncMetadata.hasPassphrase) {
            showPassphraseSetup = true
          } else {
            onPickLocalFolder()
          }
        },
        onUnlinkLocalFolder = onUnlinkLocalFolder,
        onDisconnectDrive = onDisconnectDrive,
      )
    }
  }
}
