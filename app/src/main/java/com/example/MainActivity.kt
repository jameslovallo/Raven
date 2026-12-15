package com.example

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.core.PendingDriveAction
import com.example.data.model.InstitutionDestination
import com.example.reminders.PaymentReminders
import com.example.ui.RavenViewModel
import com.example.ui.browser.rememberChromeBottomSheetOpener
import com.example.ui.components.launchApp
import com.example.ui.screens.DashboardScreen
import com.example.ui.theme.RavenTheme
import com.plaid.link.OpenPlaidLink
import com.plaid.link.configuration.LinkTokenConfiguration
import com.plaid.link.result.LinkExit
import com.plaid.link.result.LinkSuccess

class MainActivity : ComponentActivity() {
  /** Account to open in the manual browser, set when launched from a payment reminder. */
  private var pendingManualAccountId by mutableStateOf<String?>(null)

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    consumeReminderIntent(intent)
    setContent {
      RavenTheme {
        val viewModel: RavenViewModel = viewModel()
        val uiState by viewModel.uiState.collectAsStateWithLifecycle()
        val context = LocalContext.current
        val openChromeBottomSheet = rememberChromeBottomSheetOpener()

        val reminderAccountId = pendingManualAccountId
        LaunchedEffect(reminderAccountId, uiState.isLoading) {
          if (reminderAccountId != null && !uiState.isLoading) {
            val account = uiState.accounts.firstOrNull { it.id == reminderAccountId }
            val institution =
              account?.let { item -> uiState.institutions.firstOrNull { it.id == item.institutionId } }
            when (val destination = institution?.destination) {
              is InstitutionDestination.Website -> openChromeBottomSheet(destination.url)
              is InstitutionDestination.App -> launchApp(context, destination.packageName)
              InstitutionDestination.None, null -> Unit
            }
            pendingManualAccountId = null
          }
        }

        val folderPickerLauncher =
          rememberLauncherForActivityResult(
            contract = ActivityResultContracts.OpenDocumentTree(),
            onResult = { uri ->
              if (uri != null) {
                viewModel.onLocalFolderPicked(uri)
              }
            },
          )

        val driveAuthLauncher =
          rememberLauncherForActivityResult(
            contract = ActivityResultContracts.StartIntentSenderForResult(),
            onResult = { result ->
              if (result.resultCode == Activity.RESULT_OK) {
                viewModel.onDriveAuthorizationIntentResult(result.data)
              } else {
                viewModel.onDriveAuthorizationIntentResult(null)
              }
            },
          )

        val plaidLinkLauncher =
          rememberLauncherForActivityResult(
            contract = OpenPlaidLink(),
            onResult = { result ->
              when (result) {
                is LinkSuccess -> {
                  viewModel.onPlaidLinkSuccess(
                    publicToken = result.publicToken,
                    institutionId = result.metadata.institution?.id,
                    institutionName = result.metadata.institution?.name,
                  )
                }
                is LinkExit -> {
                  viewModel.onPlaidLinkExit(
                    result.error?.displayMessage ?: result.error?.errorMessage
                  )
                }
              }
            },
          )

        val pendingResolution = uiState.pendingDriveResolution
        LaunchedEffect(pendingResolution) {
          val pendingIntent = pendingResolution?.pendingIntent
          if (pendingIntent != null) {
            viewModel.consumeDriveResolution()
            driveAuthLauncher.launch(IntentSenderRequest.Builder(pendingIntent.intentSender).build())
          }
        }

        val pendingPlaidToken = uiState.pendingPlaidLinkToken
        LaunchedEffect(pendingPlaidToken) {
          if (!pendingPlaidToken.isNullOrBlank()) {
            viewModel.consumePlaidLinkToken()
            val config = LinkTokenConfiguration.Builder().token(pendingPlaidToken).build()
            plaidLinkLauncher.launch(config)
          }
        }

        Box(modifier = Modifier.fillMaxSize()) {
          DashboardScreen(
            uiState = uiState,
            onSelectSection = viewModel::selectSection,
            onLaunchPlaidLink = viewModel::launchPlaidLink,
            onConnectSimpleFin = viewModel::connectSimpleFin,
            onRefreshLiveBalances = viewModel::refreshLiveBalances,
            onUpdateAccount = viewModel::updateAccount,
            onSetAccountHidden = viewModel::setAccountHidden,
            onRemoveOrganization = viewModel::removeOrganization,
            onRenameInstitution = viewModel::renameOrganization,
            onUpdateInstitutionImage = viewModel::updateInstitutionImage,
            onSetInstitutionDestination = viewModel::setInstitutionDestination,
            onSetupSync = viewModel::setupCrossDeviceSync,
            onPickLocalFolder = { folderPickerLauncher.launch(null) },
            onUnlinkLocalFolder = viewModel::disconnectLocalFolder,
            onConnectDrive = { passphrase ->
              viewModel.startDriveSync(PendingDriveAction.SYNC_AUTO, passphrase)
            },
            onDisconnectDrive = viewModel::disconnectGoogleDrive,
            onClearMessages = viewModel::clearMessages,
            onHandleInstitutionClick = { ids, name, domain, cb ->
              viewModel.handleInstitutionClick(context, ids, name, domain, cb)
            },
            onLinkApp = { ids, pkg, launch ->
              viewModel.linkAppToAccounts(ids, pkg, context, launch)
            },
            onClearLinkedApp = viewModel::clearLinkedApps,
            onLoadInstalledApps = { cb -> viewModel.loadInstalledApps(context, cb) },
            onOpenWebsite = { url -> openChromeBottomSheet(url) },
            onSaveAccountReminder = viewModel::updateAccountReminder,
            onImportExperianAccounts = viewModel::addExperianAccounts,
            onSaveCustomAccounts = viewModel::saveCustomScrapedAccounts,
          )
        }
      }
    }
  }

  override fun onNewIntent(intent: Intent) {
    super.onNewIntent(intent)
    consumeReminderIntent(intent)
  }

  private fun consumeReminderIntent(intent: Intent?) {
    val accountId = intent?.getStringExtra(PaymentReminders.EXTRA_OPEN_MANUAL_ACCOUNT) ?: return
    intent.removeExtra(PaymentReminders.EXTRA_OPEN_MANUAL_ACCOUNT)
    pendingManualAccountId = accountId
  }
}
