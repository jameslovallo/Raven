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
import com.example.data.crypto.RavenConfigPayload
import com.example.data.crypto.YamlCryptoEngine
import com.example.data.model.AccountItem
import com.example.data.model.InstitutionItem
import com.example.data.model.LinkedConnection
import com.example.data.model.ProviderAccountRecord
import com.example.data.model.SyncMetadata
import com.example.data.model.SyncProvider
import com.example.data.sync.AccountMergeResult
import com.example.data.sync.GoogleDriveAppDataSyncManager
import com.example.data.sync.InstitutionAssetStore
import com.example.data.sync.LocalFolderSyncManager
import com.example.data.sync.PlaidClient
import com.example.data.sync.SimpleFinClient
import com.example.data.sync.mergeProviderAccounts
import com.example.ui.components.migrateInstitutionLinksToAccounts
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

private val Context.ravenSyncDataStore: DataStore<Preferences> by
  preferencesDataStore(name = "raven_sync_prefs")

class RavenRepository(private val context: Context) {

  private val vaultStorage = LocalVaultStorage(context)
  val assetStore = InstitutionAssetStore(context)
  val localSyncManager = LocalFolderSyncManager(context)
  val driveSyncManager = GoogleDriveAppDataSyncManager(context)
  val plaidClient = PlaidClient()
  val simpleFinClient = SimpleFinClient()

  suspend fun savePickedAsset(uri: Uri): Result<String> = assetStore.savePickedImage(uri)

  private object Keys {
    val LOCAL_FOLDER_URI = stringPreferencesKey("local_folder_uri")
    val LOCAL_FOLDER_NAME = stringPreferencesKey("local_folder_name")
    val DRIVE_AUTHORIZED = booleanPreferencesKey("drive_authorized")
    val DRIVE_FILE_ID = stringPreferencesKey("drive_file_id")
    val LAST_SYNCED_MS = longPreferencesKey("last_synced_ms")
    val ENCRYPTED_PASSPHRASE = stringPreferencesKey("encrypted_passphrase")
    val LINKED_APPS_JSON = stringPreferencesKey("linked_apps_json")
    val LINKED_APPS_BY_ACCOUNT_JSON = stringPreferencesKey("linked_apps_by_account_json")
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

  /** Linked app package per account id (`""` = the user explicitly removed the link). */
  val linkedAppsFlow: Flow<Map<String, String>> =
    context.ravenSyncDataStore.data.map { prefs ->
      parseLinkedApps(prefs[Keys.LINKED_APPS_BY_ACCOUNT_JSON])
    }

  suspend fun saveLinkedApps(linkedApps: Map<String, String>) =
    withContext(Dispatchers.IO) {
      val json = linkedAppsAdapter().toJson(linkedApps)
      context.ravenSyncDataStore.edit { prefs ->
        prefs[Keys.LINKED_APPS_BY_ACCOUNT_JSON] = json
      }
    }

  /**
   * One-time migration from the old per-institution links (`linked_apps_json`) to per-account links.
   * Safe to call on every launch: it does nothing once the per-account store exists.
   */
  suspend fun migrateLinkedAppsToAccounts(accounts: List<AccountItem>) =
    withContext(Dispatchers.IO) {
      context.ravenSyncDataStore.edit { prefs ->
        if (prefs[Keys.LINKED_APPS_BY_ACCOUNT_JSON] != null) return@edit
        val legacy = parseLinkedApps(prefs[Keys.LINKED_APPS_JSON])
        val migrated = migrateInstitutionLinksToAccounts(legacy, accounts)
        prefs[Keys.LINKED_APPS_BY_ACCOUNT_JSON] = linkedAppsAdapter().toJson(migrated)
      }
    }

  private fun linkedAppsAdapter(): com.squareup.moshi.JsonAdapter<Map<String, String>> {
    val moshi =
      com.squareup.moshi.Moshi.Builder()
        .add(com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory())
        .build()
    val type =
      com.squareup.moshi.Types.newParameterizedType(
        Map::class.java,
        String::class.java,
        String::class.java,
      )
    return moshi.adapter(type)
  }

  private fun parseLinkedApps(json: String?): Map<String, String> {
    if (json.isNullOrBlank()) return emptyMap()
    return runCatching { linkedAppsAdapter().fromJson(json) ?: emptyMap() }.getOrDefault(emptyMap())
  }

  suspend fun loadPayload(): RavenConfigPayload =
    withContext(Dispatchers.IO) { vaultStorage.loadPayload() }

  suspend fun savePayload(
    accounts: List<AccountItem>,
    connections: List<LinkedConnection>,
    institutions: List<InstitutionItem>,
  ) = withContext(Dispatchers.IO) { vaultStorage.savePayload(accounts, connections, institutions) }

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

  suspend fun clearDriveSync() {
    context.ravenSyncDataStore.edit { prefs ->
      prefs.remove(Keys.DRIVE_AUTHORIZED)
      prefs.remove(Keys.DRIVE_FILE_ID)
    }
  }

  suspend fun pushToLocalFolder(
    accounts: List<AccountItem>,
    connections: List<LinkedConnection>,
    passphrase: String,
    institutions: List<InstitutionItem> = emptyList(),
  ): Result<Unit> {
    val folderUri =
      context.ravenSyncDataStore.data.first()[Keys.LOCAL_FOLDER_URI]
        ?: return Result.failure(IllegalStateException("Choose a local sync folder first"))
    val encryptedYaml =
      withContext(Dispatchers.Default) {
        YamlCryptoEngine.encryptYamlConfig(
          accounts = accounts,
          passphrase = passphrase.toCharArray(),
          connections = connections,
          institutions = institutions,
        )
      }
    val referencedAssets = InstitutionAssetStore.collectReferencedAssetNames(institutions)
    return localSyncManager.writeEncryptedConfig(folderUri, encryptedYaml).onSuccess {
      localSyncManager.syncAssetsToFolder(folderUri, assetStore, referencedAssets)
      recordSyncedNow()
    }
  }

  suspend fun pullFromLocalFolder(passphrase: String): Result<RavenConfigPayload> {
    val folderUri =
      context.ravenSyncDataStore.data.first()[Keys.LOCAL_FOLDER_URI]
        ?: return Result.failure(IllegalStateException("Choose a local sync folder first"))
    return localSyncManager.readEncryptedConfig(folderUri).mapCatching { encryptedYaml ->
      val payload =
        withContext(Dispatchers.Default) {
          YamlCryptoEngine.decryptYamlConfig(encryptedYaml, passphrase.toCharArray())
        }
      val referencedAssets = InstitutionAssetStore.collectReferencedAssetNames(payload.institutions)
      localSyncManager.pullAssetsFromFolder(folderUri, assetStore, referencedAssets)
      savePayload(payload.accounts, payload.connections, payload.institutions)
      saveLinkedApps(emptyMap())
      recordSyncedNow()
      payload
    }
  }

  suspend fun pushToGoogleDrive(
    accessToken: String,
    accounts: List<AccountItem>,
    connections: List<LinkedConnection>,
    passphrase: String,
    institutions: List<InstitutionItem> = emptyList(),
  ): Result<String> {
    val encryptedYaml =
      withContext(Dispatchers.Default) {
        YamlCryptoEngine.encryptYamlConfig(
          accounts = accounts,
          passphrase = passphrase.toCharArray(),
          connections = connections,
          institutions = institutions,
        )
      }
    val referencedAssets = InstitutionAssetStore.collectReferencedAssetNames(institutions)
    return driveSyncManager.uploadEncryptedConfig(accessToken, encryptedYaml).onSuccess { fileId ->
      referencedAssets.forEach { assetName ->
        assetStore.readAssetBytes(assetName)?.let { bytes ->
          driveSyncManager.uploadStaticAsset(accessToken, assetName, bytes)
        }
      }
      markDriveAuthorized(true, fileId)
      recordSyncedNow()
    }
  }

  suspend fun pullFromGoogleDrive(
    accessToken: String,
    passphrase: String,
  ): Result<RavenConfigPayload> {
    return driveSyncManager.downloadEncryptedConfig(accessToken).mapCatching { encryptedYaml ->
      val payload =
        withContext(Dispatchers.Default) {
          YamlCryptoEngine.decryptYamlConfig(encryptedYaml, passphrase.toCharArray())
        }
      val referencedAssets = InstitutionAssetStore.collectReferencedAssetNames(payload.institutions)
      referencedAssets.forEach { assetName ->
        if (assetStore.resolveExistingFile(assetName) == null) {
          driveSyncManager.downloadStaticAsset(accessToken, assetName).onSuccess { bytes ->
            assetStore.writeAssetBytes(assetName, bytes)
          }
        }
      }
      savePayload(payload.accounts, payload.connections, payload.institutions)
      saveLinkedApps(emptyMap())
      markDriveAuthorized(true)
      recordSyncedNow()
      payload
    }
  }

  fun mergeSyncedAccounts(
    existingAccounts: List<AccountItem>,
    existingInstitutions: List<InstitutionItem>,
    connectionId: String,
    fetchedRecords: List<ProviderAccountRecord>,
    excludedExternalAccountIds: Set<String> = emptySet(),
    permanentlyRemovedExternalAccountIds: Set<String> = emptySet(),
  ): AccountMergeResult =
    mergeProviderAccounts(
      existingAccounts,
      existingInstitutions,
      connectionId,
      fetchedRecords,
      excludedExternalAccountIds,
      permanentlyRemovedExternalAccountIds,
    )

  suspend fun refreshLiveConnections(
    currentAccounts: List<AccountItem>,
    currentInstitutions: List<InstitutionItem>,
    connections: List<LinkedConnection>,
  ): RefreshOutcome {
    var workingAccounts = currentAccounts
    var workingInstitutions = currentInstitutions
    val updatedConnections = mutableListOf<LinkedConnection>()
    var successCount = 0
    var newAccountCount = 0
    val errors = mutableListOf<String>()

    for (conn in connections) {
      val institution = workingInstitutions.firstOrNull { it.id == conn.institutionId }
      var logoBase64 = institution?.logoBase64
      var logoUrl = institution?.logoUrl
      if (conn.provider == SyncProvider.PLAID && logoBase64.isNullOrBlank() && logoUrl.isNullOrBlank()) {
        val visuals = plaidClient.fetchInstitutionVisuals(conn.credential, conn.providerInstitutionId).getOrNull()
        if (visuals != null) {
          logoBase64 = visuals.logoBase64
          logoUrl = visuals.logoUrl
        }
      }

      val result =
        when (conn.provider) {
          SyncProvider.PLAID ->
            plaidClient.fetchBalances(
              accessToken = conn.credential,
              connectionId = conn.id,
              institutionIdHint = conn.institutionId.orEmpty(),
              institutionNameHint = institution?.name ?: "Connected Institution",
              logoBase64 = logoBase64,
              logoUrl = logoUrl,
            )
          SyncProvider.SIMPLEFIN ->
            simpleFinClient.fetchAccounts(accessUrl = conn.credential, connectionId = conn.id)
          SyncProvider.MANUAL, SyncProvider.EXPERIAN, SyncProvider.CUSTOM -> Result.success(emptyList())
        }

      result
        .onSuccess { fetched ->
          val merge =
            mergeSyncedAccounts(
              workingAccounts,
              workingInstitutions,
              conn.id,
              fetched,
              conn.excludedExternalAccountIds.toSet(),
              conn.permanentlyRemovedExternalAccountIds.toSet(),
            )
          workingAccounts = merge.accounts
          workingInstitutions = merge.institutions
          newAccountCount += merge.addedAccounts.size
          updatedConnections += conn.copy(lastSyncedEpochMs = System.currentTimeMillis())
          successCount++
        }
        .onFailure { err ->
          updatedConnections += conn
          errors += "${institution?.name ?: conn.provider.name}: ${err.message ?: "sync error"}"
        }
    }

    savePayload(workingAccounts, updatedConnections, workingInstitutions)
    return RefreshOutcome(
      accounts = workingAccounts,
      connections = updatedConnections,
      institutions = workingInstitutions,
      refreshedCount = successCount,
      newAccountCount = newAccountCount,
      errors = errors,
    )
  }

  data class RefreshOutcome(
    val accounts: List<AccountItem>,
    val connections: List<LinkedConnection>,
    val institutions: List<InstitutionItem>,
    val refreshedCount: Int,
    val newAccountCount: Int,
    val errors: List<String>,
  )

  private suspend fun recordSyncedNow() {
    context.ravenSyncDataStore.edit { prefs ->
      prefs[Keys.LAST_SYNCED_MS] = System.currentTimeMillis()
    }
  }
}
