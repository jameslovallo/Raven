package com.example

import android.app.Activity
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ui.RavenViewModel
import com.example.ui.screens.DashboardScreen
import com.example.ui.theme.RavenTheme
import com.plaid.link.OpenPlaidLink
import com.plaid.link.configuration.LinkTokenConfiguration
import com.plaid.link.result.LinkExit
import com.plaid.link.result.LinkSuccess

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    setContent {
      RavenTheme {
        val viewModel: RavenViewModel = viewModel()
        val uiState by viewModel.uiState.collectAsStateWithLifecycle()
        val context = LocalContext.current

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

        DashboardScreen(
          uiState = uiState,
          onSelectSection = viewModel::selectSection,
          onLaunchPlaidLink = viewModel::launchPlaidLink,
          onConnectSimpleFin = viewModel::connectSimpleFin,
          onRefreshLiveBalances = viewModel::refreshLiveBalances,
          onAddManualAccount = viewModel::addManualAccount,
          onUpdateAccount = viewModel::updateAccount,
          onRenameAccount = viewModel::renameAccount,
          onSetAccountHidden = viewModel::setAccountHidden,
          onPickLocalFolder = { folderPickerLauncher.launch(null) },
          onUnlinkLocalFolder = viewModel::disconnectLocalFolder,
          onPushLocal = viewModel::pushLocalEncryptedYaml,
          onPullLocal = viewModel::pullLocalEncryptedYaml,
          onDriveSync = viewModel::startDriveSync,
          onClearMessages = viewModel::clearMessages,
          onHandleInstitutionClick = { ids, name, domain, cb ->
            viewModel.handleInstitutionClick(context, ids, name, domain, cb)
          },
          onLinkApp = { ids, pkg, launch ->
            viewModel.linkAppToAccounts(ids, pkg, context, launch)
          },
          onClearLinkedApp = viewModel::clearLinkedApps,
          onLoadInstalledApps = { cb -> viewModel.loadInstalledApps(context, cb) },
        )
      }
    }
  }
}
