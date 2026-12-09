package com.example.data.sync

import android.util.Base64
import com.example.data.model.AccountCategory
import com.example.data.model.AccountItem
import com.example.data.model.InstitutionCatalog
import com.example.data.model.InstitutionItem
import com.example.data.model.ProviderAccountRecord
import com.example.data.model.SyncProvider
import com.example.data.model.customInstitutionId
import com.example.data.model.institutionIconUrl
import java.io.IOException
import java.net.URI
import java.nio.charset.StandardCharsets
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.abs
import kotlin.math.roundToLong
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Credentials
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject

/**
 * SimpleFIN Bridge (MX-backed open-banking aggregator) client used as a fallback sync service for
 * credit unions, student loan servicers, retirement providers, and mortgage lenders.
 */
class SimpleFinClient(
  private val okHttpClient: OkHttpClient =
    OkHttpClient.Builder()
      .connectTimeout(20, TimeUnit.SECONDS)
      .readTimeout(30, TimeUnit.SECONDS)
      .build()
) {

  suspend fun claimSetupToken(setupToken: String): Result<String> =
    withContext(Dispatchers.IO) {
      runCatching {
        val cleaned = setupToken.trim()
        require(cleaned.isNotEmpty()) { "SimpleFIN Setup Token cannot be empty" }
        val claimUrl =
          String(Base64.decode(cleaned, Base64.DEFAULT), StandardCharsets.UTF_8).trim()
        val parsed = URI(claimUrl)
        require(parsed.scheme.equals("https", ignoreCase = true)) {
          "Invalid SimpleFIN setup token URL"
        }

        val request =
          Request.Builder().url(claimUrl).post(ByteArray(0).toRequestBody(null)).build()
        okHttpClient.newCall(request).execute().use { response ->
          if (!response.isSuccessful) {
            throw IOException("SimpleFIN token claim failed (${response.code})")
          }
          val accessUrl = response.body?.string()?.trim().orEmpty()
          require(accessUrl.startsWith("https://")) { "Invalid SimpleFIN access URL returned" }
          accessUrl
        }
      }
    }

  suspend fun fetchAccounts(accessUrl: String, connectionId: String): Result<List<ProviderAccountRecord>> =
    withContext(Dispatchers.IO) {
      runCatching {
        val uri = URI(accessUrl.trim())
        val userInfo = uri.userInfo ?: throw IllegalArgumentException("Missing SimpleFIN credentials")
        val parts = userInfo.split(":", limit = 2)
        val username = parts.getOrElse(0) { "" }
        val password = parts.getOrElse(1) { "" }
        val cleanBase =
          URI(uri.scheme, null, uri.host, uri.port, uri.path, null, null)
            .toString()
            .trimEnd('/')
        val accountsUrl = "$cleanBase/accounts"

        val request =
          Request.Builder()
            .url(accountsUrl)
            .header("Authorization", Credentials.basic(username, password))
            .get()
            .build()

        okHttpClient.newCall(request).execute().use { response ->
          if (!response.isSuccessful) {
            throw IOException("SimpleFIN sync failed (${response.code})")
          }
          val body = response.body?.string() ?: throw IOException("Empty SimpleFIN response")
          parseAccountsJson(body, connectionId)
        }
      }
    }

  internal fun parseAccountsJson(jsonBody: String, connectionId: String): List<ProviderAccountRecord> {
    val root = JSONObject(jsonBody)
    val errors = root.optJSONArray("errors")
    if (errors != null && errors.length() > 0 && root.optJSONArray("accounts")?.length() == 0) {
      throw IOException(errors.optString(0, "SimpleFIN returned an error"))
    }
    val rawAccounts = root.optJSONArray("accounts") ?: return emptyList()
    val now = System.currentTimeMillis()
    val result = mutableListOf<ProviderAccountRecord>()

    for (i in 0 until rawAccounts.length()) {
      val obj = rawAccounts.optJSONObject(i) ?: continue
      val extId = obj.optString("id").ifBlank { "sf_$i" }
      val accountName = obj.optString("name").ifBlank { "Account" }
      val currency = obj.optString("currency", "USD").ifBlank { "USD" }
      val orgObj = obj.optJSONObject("org")
      val orgDomainOrUrl =
        orgObj?.optString("domain")?.takeIf { it.isNotBlank() }
          ?: orgObj?.optString("url")?.takeIf { it.isNotBlank() }
      val orgName = orgObj?.optString("name").orEmpty().ifBlank {
        orgDomainOrUrl.orEmpty().ifBlank { "SimpleFIN Institution" }
      }
      val balanceDouble = obj.optString("balance", "0").toDoubleOrNull() ?: 0.0
      val matchedBrand = InstitutionCatalog.matchByInstitutionName(orgName)
      val category = inferCategory(orgName, accountName, balanceDouble, matchedBrand?.defaultCategory)
      val logoUrl = institutionIconUrl(orgDomainOrUrl ?: matchedBrand?.domain)
      val institutionId = matchedBrand?.id ?: customInstitutionId(orgName)

      result +=
        ProviderAccountRecord(
          account =
            AccountItem(
              id = "sf_$extId",
              institutionId = institutionId,
              accountLabel = accountName,
              category = category,
              balanceCents = abs((balanceDouble * 100.0).roundToLong()),
              currency = currency,
              updatedAtEpochMs = now,
              provider = SyncProvider.SIMPLEFIN,
              connectionId = connectionId,
              externalAccountId = extId,
            ),
          institution =
            InstitutionItem(
              id = institutionId,
              name = matchedBrand?.name ?: orgName,
              logoUrl = logoUrl,
            ),
        )
    }
    return result
  }

  private fun inferCategory(
    orgName: String,
    accountName: String,
    balance: Double,
    brandDefault: AccountCategory?,
  ): AccountCategory {
    val combined = "$orgName $accountName".lowercase(Locale.US)
    return when {
      combined.contains("401k") ||
        combined.contains("401(k)") ||
        combined.contains("ira") ||
        combined.contains("403b") ||
        combined.contains("retirement") ||
        combined.contains("pension") ||
        combined.contains("brokerage") -> AccountCategory.RETIREMENT
      combined.contains("loan") ||
        combined.contains("mortgage") ||
        combined.contains("aidvantage") ||
        combined.contains("uas") ||
        combined.contains("onity") ||
        combined.contains("mohela") ||
        combined.contains("nelnet") -> AccountCategory.LOANS_MORTGAGE
      combined.contains("credit") ||
        combined.contains("card") ||
        combined.contains("visa") ||
        combined.contains("mastercard") ||
        combined.contains("amex") ||
        combined.contains("sapphire") ||
        combined.contains("aaa") -> AccountCategory.CREDIT_CARDS
      combined.contains("saving") || combined.contains("hysa") || combined.contains("money market") ->
        AccountCategory.SAVINGS
      combined.contains("checking") || combined.contains("share draft") -> AccountCategory.CHECKING
      brandDefault != null -> brandDefault
      balance < 0.0 -> AccountCategory.CREDIT_CARDS
      else -> AccountCategory.CHECKING
    }
  }
}
