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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ui.RavenViewModel
import com.example.ui.screens.DashboardScreen
import com.example.ui.theme.RavenTheme

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    setContent {
      RavenTheme {
        val viewModel: RavenViewModel = viewModel()
        val uiState by viewModel.uiState.collectAsStateWithLifecycle()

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

        val pendingResolution = uiState.pendingDriveResolution
        LaunchedEffect(pendingResolution) {
          val pendingIntent = pendingResolution?.pendingIntent
          if (pendingIntent != null) {
            viewModel.consumeDriveResolution()
            driveAuthLauncher.launch(IntentSenderRequest.Builder(pendingIntent.intentSender).build())
          }
        }

        DashboardScreen(
          uiState = uiState,
          onAddAccount = viewModel::addAccount,
          onUpdateAccount = viewModel::updateAccount,
          onDeleteAccount = viewModel::deleteAccount,
          onPickLocalFolder = { folderPickerLauncher.launch(null) },
          onUnlinkLocalFolder = viewModel::disconnectLocalFolder,
          onPushLocal = viewModel::pushLocalEncryptedYaml,
          onPullLocal = viewModel::pullLocalEncryptedYaml,
          onDriveSync = viewModel::startDriveSync,
          onClearMessages = viewModel::clearMessages,
        )
      }
    }
  }
}
