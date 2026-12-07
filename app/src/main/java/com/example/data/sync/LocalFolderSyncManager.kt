package com.example.data.sync

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import java.nio.charset.StandardCharsets
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Zero-permission Storage Access Framework (SAF) sync manager that writes and reads Raven's
 * encrypted YAML config (`raven-accounts.yml.enc`) and unencrypted static assets (`assets/`) in a
 * user-chosen local folder.
 */
class LocalFolderSyncManager(private val context: Context) {

  fun persistFolderPermission(treeUri: Uri): String {
    val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
    runCatching { context.contentResolver.takePersistableUriPermission(treeUri, flags) }
    val dir = DocumentFile.fromTreeUri(context, treeUri)
    return dir?.name ?: treeUri.lastPathSegment ?: "Local Folder"
  }

  suspend fun writeEncryptedConfig(treeUriString: String, encryptedYaml: String): Result<Unit> =
    withContext(Dispatchers.IO) {
      runCatching {
        val treeUri = Uri.parse(treeUriString)
        val dir =
          DocumentFile.fromTreeUri(context, treeUri)
            ?: throw IllegalStateException("Selected folder is no longer accessible")
        val existing = dir.findFile(CONFIG_FILE_NAME)
        val target =
          existing
            ?: dir.createFile("application/octet-stream", CONFIG_FILE_NAME)
            ?: throw IllegalStateException("Unable to create $CONFIG_FILE_NAME in folder")
        context.contentResolver.openOutputStream(target.uri, "wt")?.use { out ->
          out.write(encryptedYaml.toByteArray(StandardCharsets.UTF_8))
          out.flush()
        } ?: throw IllegalStateException("Cannot open output stream for sync file")
      }
    }

  suspend fun readEncryptedConfig(treeUriString: String): Result<String> =
    withContext(Dispatchers.IO) {
      runCatching {
        val treeUri = Uri.parse(treeUriString)
        val dir =
          DocumentFile.fromTreeUri(context, treeUri)
            ?: throw IllegalStateException("Selected folder is no longer accessible")
        val file =
          dir.findFile(CONFIG_FILE_NAME)
            ?: throw IllegalStateException("No $CONFIG_FILE_NAME found in selected folder")
        context.contentResolver.openInputStream(file.uri)?.use { input ->
          input.readBytes().toString(StandardCharsets.UTF_8)
        } ?: throw IllegalStateException("Cannot read $CONFIG_FILE_NAME")
      }
    }

  suspend fun syncAssetsToFolder(
    treeUriString: String,
    assetStore: InstitutionAssetStore,
    referencedAssets: Set<String>,
  ) =
    withContext(Dispatchers.IO) {
      runCatching {
        val dir = DocumentFile.fromTreeUri(context, Uri.parse(treeUriString)) ?: return@runCatching
        val assetsSubdir =
          dir.findFile(InstitutionAssetStore.SYNC_SUBFOLDER_NAME)?.takeIf { it.isDirectory }
            ?: if (referencedAssets.isEmpty()) return@runCatching
            else dir.createDirectory(InstitutionAssetStore.SYNC_SUBFOLDER_NAME) ?: return@runCatching

        referencedAssets.forEach { assetName ->
          val bytes = assetStore.readAssetBytes(assetName) ?: return@forEach
          if (assetsSubdir.findFile(assetName) == null) {
            val target = assetsSubdir.createFile("image/png", assetName) ?: return@forEach
            context.contentResolver.openOutputStream(target.uri, "wt")?.use { out ->
              out.write(bytes)
              out.flush()
            }
          }
        }

        // Prune orphaned assets in the sync subfolder that were previously synced by Raven.
        assetsSubdir.listFiles().forEach { remote ->
          val name = remote.name ?: return@forEach
          if (name.startsWith("img_") && name !in referencedAssets) {
            remote.delete()
          }
        }
      }
    }

  suspend fun pullAssetsFromFolder(
    treeUriString: String,
    assetStore: InstitutionAssetStore,
    referencedAssets: Set<String>,
  ) =
    withContext(Dispatchers.IO) {
      runCatching {
        if (referencedAssets.isEmpty()) return@runCatching
        val dir = DocumentFile.fromTreeUri(context, Uri.parse(treeUriString)) ?: return@runCatching
        val assetsSubdir =
          dir.findFile(InstitutionAssetStore.SYNC_SUBFOLDER_NAME)?.takeIf { it.isDirectory }
            ?: return@runCatching

        referencedAssets.forEach { assetName ->
          if (assetStore.resolveExistingFile(assetName) != null) return@forEach
          val remote = assetsSubdir.findFile(assetName) ?: return@forEach
          val bytes =
            context.contentResolver.openInputStream(remote.uri)?.use { it.readBytes() }
              ?: return@forEach
          assetStore.writeAssetBytes(assetName, bytes)
        }
      }
    }

  companion object {
    const val CONFIG_FILE_NAME = "raven-accounts.yml.enc"
  }
}
