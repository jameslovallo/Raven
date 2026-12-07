package com.example.data.sync

import android.content.Context
import android.content.Intent
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Minimal-permission Google Drive sync manager using ONLY the `drive.appdata` scope, limiting
 * access strictly to Raven's hidden app data folder in Google Drive.
 */
class GoogleDriveAppDataSyncManager(
  private val context: Context,
  private val okHttpClient: OkHttpClient = OkHttpClient(),
) {

  sealed class AuthOutcome {
    data class Token(val accessToken: String) : AuthOutcome()
    data class NeedsResolution(val result: AuthorizationResult) : AuthOutcome()
  }

  suspend fun requestAppDataAuthorization(): Result<AuthOutcome> =
    runCatching {
      val request =
        AuthorizationRequest.builder()
          .setRequestedScopes(listOf(Scope(SCOPE_DRIVE_APPDATA)))
          .build()
      val result =
        suspendCancellableCoroutine { cont ->
          Identity.getAuthorizationClient(context)
            .authorize(request)
            .addOnSuccessListener { authResult -> cont.resume(authResult) }
            .addOnFailureListener { err -> cont.resumeWithException(err) }
        }
      if (result.hasResolution()) {
        AuthOutcome.NeedsResolution(result)
      } else {
        val token =
          result.accessToken
            ?: throw IllegalStateException("No OAuth access token returned by Google Play Services")
        AuthOutcome.Token(token)
      }
    }

  fun extractTokenFromIntent(data: Intent?): Result<String> =
    runCatching {
      val authResult = Identity.getAuthorizationClient(context).getAuthorizationResultFromIntent(data)
      authResult.accessToken
        ?: throw IllegalStateException("Drive authorization was cancelled or yielded no token")
    }

  suspend fun uploadEncryptedConfig(accessToken: String, encryptedYaml: String): Result<String> =
    withContext(Dispatchers.IO) {
      runCatching {
        val existingId = findConfigFileId(accessToken)
        if (existingId != null) {
          patchFile(accessToken, existingId, encryptedYaml)
          existingId
        } else {
          createFileInAppDataFolder(accessToken, encryptedYaml)
        }
      }
    }

  suspend fun downloadEncryptedConfig(accessToken: String): Result<String> =
    withContext(Dispatchers.IO) {
      runCatching {
        val fileId =
          findConfigFileId(accessToken)
            ?: throw IllegalStateException("No encrypted Raven config found in Google Drive AppData")
        val request =
          Request.Builder()
            .url("https://www.googleapis.com/drive/v3/files/$fileId?alt=media")
            .header("Authorization", "Bearer $accessToken")
            .get()
            .build()
        okHttpClient.newCall(request).execute().use { response ->
          if (!response.isSuccessful) {
            throw IOException("Drive download failed (${response.code})")
          }
          response.body?.string()
            ?: throw IOException("Empty response body from Google Drive")
        }
      }
    }

  suspend fun uploadStaticAsset(
    accessToken: String,
    assetName: String,
    bytes: ByteArray,
  ): Result<Unit> =
    withContext(Dispatchers.IO) {
      runCatching {
        if (findNamedFileId(accessToken, assetName) != null) return@runCatching
        val boundary = "raven_asset_boundary_${System.currentTimeMillis()}"
        val metadataJson =
          JSONObject()
            .put("name", assetName)
            .put("parents", org.json.JSONArray().put("appDataFolder"))
            .toString()

        val headerBytes =
          buildString {
            append("--$boundary\r\n")
            append("Content-Type: application/json; charset=UTF-8\r\n\r\n")
            append(metadataJson)
            append("\r\n--$boundary\r\n")
            append("Content-Type: image/png\r\n\r\n")
          }.toByteArray()
        val footerBytes = "\r\n--$boundary--\r\n".toByteArray()
        val combined = ByteArray(headerBytes.size + bytes.size + footerBytes.size)
        System.arraycopy(headerBytes, 0, combined, 0, headerBytes.size)
        System.arraycopy(bytes, 0, combined, headerBytes.size, bytes.size)
        System.arraycopy(footerBytes, 0, combined, headerBytes.size + bytes.size, footerBytes.size)

        val request =
          Request.Builder()
            .url("https://www.googleapis.com/upload/drive/v3/files?uploadType=multipart&fields=id")
            .header("Authorization", "Bearer $accessToken")
            .post(combined.toRequestBody("multipart/related; boundary=$boundary".toMediaType()))
            .build()
        okHttpClient.newCall(request).execute().use { response ->
          if (!response.isSuccessful) {
            throw IOException("Drive asset upload failed (${response.code})")
          }
        }
      }
    }

  suspend fun downloadStaticAsset(accessToken: String, assetName: String): Result<ByteArray> =
    withContext(Dispatchers.IO) {
      runCatching {
        val fileId =
          findNamedFileId(accessToken, assetName)
            ?: throw IOException("Asset $assetName not found in Drive AppData")
        val request =
          Request.Builder()
            .url("https://www.googleapis.com/drive/v3/files/$fileId?alt=media")
            .header("Authorization", "Bearer $accessToken")
            .get()
            .build()
        okHttpClient.newCall(request).execute().use { response ->
          if (!response.isSuccessful) {
            throw IOException("Drive asset download failed (${response.code})")
          }
          response.body?.bytes() ?: throw IOException("Empty asset response from Drive")
        }
      }
    }

  private fun findConfigFileId(accessToken: String): String? =
    findNamedFileId(accessToken, LocalFolderSyncManager.CONFIG_FILE_NAME)

  private fun findNamedFileId(accessToken: String, fileName: String): String? {
    val encodedName = java.net.URLEncoder.encode(fileName, "UTF-8")
    val url =
      "https://www.googleapis.com/drive/v3/files" +
        "?spaces=appDataFolder" +
        "&q=name%3D%27$encodedName%27+and+trashed%3Dfalse" +
        "&fields=files(id,name,modifiedTime)"
    val request =
      Request.Builder().url(url).header("Authorization", "Bearer $accessToken").get().build()
    okHttpClient.newCall(request).execute().use { response ->
      if (!response.isSuccessful) {
        throw IOException("Drive search failed (${response.code})")
      }
      val body = response.body?.string() ?: return null
      val files = JSONObject(body).optJSONArray("files") ?: return null
      if (files.length() == 0) return null
      return files.getJSONObject(0).getString("id")
    }
  }

  private fun createFileInAppDataFolder(accessToken: String, encryptedYaml: String): String {
    val boundary = "raven_appdata_boundary_${System.currentTimeMillis()}"
    val metadataJson =
      JSONObject()
        .put("name", LocalFolderSyncManager.CONFIG_FILE_NAME)
        .put("parents", org.json.JSONArray().put("appDataFolder"))
        .toString()

    val multipartBody =
      buildString {
          append("--$boundary\r\n")
          append("Content-Type: application/json; charset=UTF-8\r\n\r\n")
          append(metadataJson)
          append("\r\n--$boundary\r\n")
          append("Content-Type: text/plain; charset=UTF-8\r\n\r\n")
          append(encryptedYaml)
          append("\r\n--$boundary--\r\n")
        }
        .toRequestBody("multipart/related; boundary=$boundary".toMediaType())

    val request =
      Request.Builder()
        .url("https://www.googleapis.com/upload/drive/v3/files?uploadType=multipart&fields=id")
        .header("Authorization", "Bearer $accessToken")
        .post(multipartBody)
        .build()

    okHttpClient.newCall(request).execute().use { response ->
      if (!response.isSuccessful) {
        throw IOException("Drive upload failed (${response.code})")
      }
      val body = response.body?.string() ?: throw IOException("Empty upload response")
      return JSONObject(body).getString("id")
    }
  }

  private fun patchFile(accessToken: String, fileId: String, encryptedYaml: String) {
    val body = encryptedYaml.toRequestBody("text/plain; charset=UTF-8".toMediaType())
    val request =
      Request.Builder()
        .url("https://www.googleapis.com/upload/drive/v3/files/$fileId?uploadType=media")
        .header("Authorization", "Bearer $accessToken")
        .patch(body)
        .build()
    okHttpClient.newCall(request).execute().use { response ->
      if (!response.isSuccessful) {
        throw IOException("Drive update failed (${response.code})")
      }
    }
  }

  companion object {
    const val SCOPE_DRIVE_APPDATA = "https://www.googleapis.com/auth/drive.appdata"
  }
}
