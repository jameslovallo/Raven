package com.example.data.repository

import android.content.Context
import android.net.Uri
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.crypto.LocalVaultStorage
import com.example.data.crypto.YamlCryptoEngine
import com.example.data.model.AccountItem
import com.example.data.model.SyncMetadata
import com.example.data.sync.GoogleDriveAppDataSyncManager
import com.example.data.sync.LocalFolderSyncManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

private val Context.ravenSyncDataStore: DataStore<Preferences> by
  preferencesDataStore(name = "raven_sync_prefs")

class RavenRepository(private val context: Context) {

  private val vaultStorage = LocalVaultStorage(context)
  val localSyncManager = LocalFolderSyncManager(context)
  val driveSyncManager = GoogleDriveAppDataSyncManager(context)

  private object Keys {
    val LOCAL_FOLDER_URI = stringPreferencesKey("local_folder_uri")
    val LOCAL_FOLDER_NAME = stringPreferencesKey("local_folder_name")
    val DRIVE_AUTHORIZED = booleanPreferencesKey("drive_authorized")
    val DRIVE_FILE_ID = stringPreferencesKey("drive_file_id")
    val LAST_SYNCED_MS = longPreferencesKey("last_synced_ms")
    val ENCRYPTED_PASSPHRASE = stringPreferencesKey("encrypted_passphrase")
  }

  val syncMetadataFlow: Flow<SyncMetadata> =
    context.ravenSyncDataStore.data.map { prefs ->
      SyncMetadata(
        localFolderUri = prefs[Keys.LOCAL_FOLDER_URI],
        localFolderName = prefs[Keys.LOCAL_FOLDER_NAME],
        driveAuthorized = prefs[Keys.DRIVE_AUTHORIZED] ?: false,
        driveFileId = prefs[Keys.DRIVE_FILE_ID],
        lastSyncedEpochMs = prefs[Keys.LAST_SYNCED_MS],
        hasPassphrase = !prefs[Keys.ENCRYPTED_PASSPHRASE].isNullOrBlank(),
      )
    }

  suspend fun loadAccounts(): List<AccountItem> =
    withContext(Dispatchers.IO) { vaultStorage.loadAccounts() }

  suspend fun saveAccounts(accounts: List<AccountItem>) =
    withContext(Dispatchers.IO) { vaultStorage.saveAccounts(accounts) }

  suspend fun setPassphrase(passphrase: String) {
    val encrypted = vaultStorage.encryptSecretString(passphrase) ?: passphrase
    context.ravenSyncDataStore.edit { prefs -> prefs[Keys.ENCRYPTED_PASSPHRASE] = encrypted }
  }

  suspend fun getSavedPassphrase(): String? {
    val encoded = context.ravenSyncDataStore.data.first()[Keys.ENCRYPTED_PASSPHRASE] ?: return null
    return vaultStorage.decryptSecretString(encoded) ?: encoded
  }

  suspend fun setLocalSyncFolder(uri: Uri): String {
    val name = localSyncManager.persistFolderPermission(uri)
    context.ravenSyncDataStore.edit { prefs ->
      prefs[Keys.LOCAL_FOLDER_URI] = uri.toString()
      prefs[Keys.LOCAL_FOLDER_NAME] = name
    }
    return name
  }

  suspend fun clearLocalSyncFolder() {
    context.ravenSyncDataStore.edit { prefs ->
      prefs.remove(Keys.LOCAL_FOLDER_URI)
      prefs.remove(Keys.LOCAL_FOLDER_NAME)
    }
  }

  suspend fun markDriveAuthorized(authorized: Boolean, fileId: String? = null) {
    context.ravenSyncDataStore.edit { prefs ->
      prefs[Keys.DRIVE_AUTHORIZED] = authorized
      if (fileId != null) {
        prefs[Keys.DRIVE_FILE_ID] = fileId
      }
    }
  }

  suspend fun pushToLocalFolder(
    accounts: List<AccountItem>,
    passphrase: String,
  ): Result<Unit> {
    val folderUri =
      context.ravenSyncDataStore.data.first()[Keys.LOCAL_FOLDER_URI]
        ?: return Result.failure(IllegalStateException("Choose a local sync folder first"))
    val encryptedYaml =
      withContext(Dispatchers.Default) {
        YamlCryptoEngine.encryptYamlConfig(accounts, passphrase.toCharArray())
      }
    return localSyncManager.writeEncryptedConfig(folderUri, encryptedYaml).onSuccess {
      recordSyncedNow()
    }
  }

  suspend fun pullFromLocalFolder(passphrase: String): Result<List<AccountItem>> {
    val folderUri =
      context.ravenSyncDataStore.data.first()[Keys.LOCAL_FOLDER_URI]
        ?: return Result.failure(IllegalStateException("Choose a local sync folder first"))
    return localSyncManager.readEncryptedConfig(folderUri).mapCatching { encryptedYaml ->
      val accounts =
        withContext(Dispatchers.Default) {
          YamlCryptoEngine.decryptYamlConfig(encryptedYaml, passphrase.toCharArray())
        }
      saveAccounts(accounts)
      recordSyncedNow()
      accounts
    }
  }

  suspend fun pushToGoogleDrive(
    accessToken: String,
    accounts: List<AccountItem>,
    passphrase: String,
  ): Result<String> {
    val encryptedYaml =
      withContext(Dispatchers.Default) {
        YamlCryptoEngine.encryptYamlConfig(accounts, passphrase.toCharArray())
      }
    return driveSyncManager.uploadEncryptedConfig(accessToken, encryptedYaml).onSuccess { fileId ->
      markDriveAuthorized(true, fileId)
      recordSyncedNow()
    }
  }

  suspend fun pullFromGoogleDrive(
    accessToken: String,
    passphrase: String,
  ): Result<List<AccountItem>> {
    return driveSyncManager.downloadEncryptedConfig(accessToken).mapCatching { encryptedYaml ->
      val accounts =
        withContext(Dispatchers.Default) {
          YamlCryptoEngine.decryptYamlConfig(encryptedYaml, passphrase.toCharArray())
        }
      saveAccounts(accounts)
      markDriveAuthorized(true)
      recordSyncedNow()
      accounts
    }
  }

  private suspend fun recordSyncedNow() {
    context.ravenSyncDataStore.edit { prefs ->
      prefs[Keys.LAST_SYNCED_MS] = System.currentTimeMillis()
    }
  }
}
