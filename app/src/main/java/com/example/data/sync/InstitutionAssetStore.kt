package com.example.data.sync

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import com.example.data.model.AccountItem
import com.example.data.model.LinkedConnection
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.UUID
import kotlin.math.max
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Stores user-uploaded institution/account images as static unencrypted PNG files under
 * `filesDir/institution_assets/` so they never bloat or pollute encrypted YAML configs and can be
 * synced directly as plain asset files.
 */
class InstitutionAssetStore(private val context: Context) {

  private val assetsDir: File
    get() = File(context.filesDir, ASSETS_DIR_NAME).apply { mkdirs() }

  fun sanitizeAssetName(assetName: String?): String? {
    val clean = assetName?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    val base = File(clean).name
    if (base.isBlank() || base == "." || base == "..") return null
    return base
  }

  fun resolveExistingFile(assetName: String?): File? {
    val safe = sanitizeAssetName(assetName) ?: return null
    val file = File(assetsDir, safe)
    return file.takeIf { it.isFile && it.length() > 0L }
  }

  fun readAssetBytes(assetName: String): ByteArray? {
    val file = resolveExistingFile(assetName) ?: return null
    return runCatching { file.readBytes() }.getOrNull()
  }

  fun writeAssetBytes(assetName: String, bytes: ByteArray) {
    val safe = sanitizeAssetName(assetName) ?: return
    if (bytes.isEmpty()) return
    File(assetsDir, safe).writeBytes(bytes)
  }

  suspend fun savePickedImage(uri: Uri): Result<String> =
    withContext(Dispatchers.IO) {
      runCatching {
        // Read once so document providers that only expose a single stream open still work and
        // so the image can be inspected and decoded from the same bytes.
        val imageBytes =
          context.contentResolver.openInputStream(uri)?.use { stream -> stream.readBytes() }
            ?: throw IllegalStateException("Unable to read selected image")
        if (imageBytes.isEmpty()) throw IllegalStateException("Unable to read selected image")

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(imageBytes, 0, imageBytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
          throw IllegalStateException("Unsupported image format")
        }

        val maxDim = max(bounds.outWidth, bounds.outHeight)
        var sampleSize = 1
        while (maxDim / sampleSize > MAX_ASSET_DIMENSION_PX * 2) {
          sampleSize *= 2
        }

        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        val decoded = BitmapFactory.decodeByteArray(imageBytes, 0, imageBytes.size, decodeOpts)
          ?: throw IllegalStateException("Unsupported image format")

        val scaled = scaleDownIfNeeded(decoded, MAX_ASSET_DIMENSION_PX)
        val outBytes = ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.PNG, 100, outBytes)
        if (scaled !== decoded) decoded.recycle()
        scaled.recycle()

        val assetName = "img_${UUID.randomUUID().toString().replace("-", "").take(12)}.png"
        File(assetsDir, assetName).writeBytes(outBytes.toByteArray())
        assetName
      }
    }

  private fun scaleDownIfNeeded(bitmap: Bitmap, maxEdge: Int): Bitmap {
    val width = bitmap.width
    val height = bitmap.height
    val longest = max(width, height)
    if (longest <= maxEdge || width <= 0 || height <= 0) return bitmap
    val ratio = maxEdge.toFloat() / longest.toFloat()
    val targetWidth = (width * ratio).roundToInt().coerceAtLeast(1)
    val targetHeight = (height * ratio).roundToInt().coerceAtLeast(1)
    return Bitmap.createScaledBitmap(bitmap, targetWidth, targetHeight, true)
  }

  companion object {
    const val ASSETS_DIR_NAME = "institution_assets"
    const val SYNC_SUBFOLDER_NAME = "assets"
    private const val MAX_ASSET_DIMENSION_PX = 256

    fun resolveAssetFile(context: Context, assetName: String?): File? {
      val clean = assetName?.trim()?.takeIf { it.isNotEmpty() } ?: return null
      val safe = File(clean).name
      if (safe.isBlank() || safe == "." || safe == "..") return null
      val file = File(File(context.filesDir, ASSETS_DIR_NAME), safe)
      return file.takeIf { it.isFile && it.length() > 0L }
    }

    fun collectReferencedAssetNames(
      accounts: List<AccountItem>,
      connections: List<LinkedConnection>,
    ): Set<String> {
      val fromAccounts = accounts.mapNotNull { it.logoAssetName?.takeIf { name -> name.isNotBlank() } }
      val fromConns = connections.mapNotNull { it.logoAssetName?.takeIf { name -> name.isNotBlank() } }
      return (fromAccounts + fromConns).map { File(it).name }.toSet()
    }
  }
}
