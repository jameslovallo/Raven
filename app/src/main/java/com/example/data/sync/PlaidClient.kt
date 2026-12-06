package com.example.data.sync

import com.example.BuildConfig
import com.example.data.model.AccountCategory
import com.example.data.model.AccountItem
import com.example.data.model.InstitutionCatalog
import com.example.data.model.SyncProvider
import com.squareup.moshi.Json
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.abs
import kotlin.math.roundToLong
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.Body
import retrofit2.http.POST

enum class PlaidProductFocus(val label: String, val products: List<String>, val optionalProducts: List<String>) {
  ALL(
    label = "All accounts",
    products = listOf("transactions"),
    optionalProducts = listOf("investments", "liabilities"),
  ),
  RETIREMENT(
    label = "Retirement & Investments",
    products = listOf("investments"),
    optionalProducts = listOf("transactions"),
  ),
  LOANS(
    label = "Loans & Mortgage",
    products = listOf("liabilities"),
    optionalProducts = listOf("transactions"),
  ),
}

interface PlaidRetrofitService {
  @POST("link/token/create")
  suspend fun createLinkToken(@Body request: PlaidLinkTokenRequest): PlaidLinkTokenResponse

  @POST("item/public_token/exchange")
  suspend fun exchangePublicToken(@Body request: PlaidExchangeRequest): PlaidExchangeResponse

  @POST("accounts/balance/get")
  suspend fun getBalances(@Body request: PlaidBalanceRequest): PlaidBalanceResponse
}

data class PlaidUser(@Json(name = "client_user_id") val clientUserId: String)

data class PlaidLinkTokenRequest(
  @Json(name = "client_id") val clientId: String,
  @Json(name = "secret") val secret: String,
  @Json(name = "client_name") val clientName: String = "Raven",
  @Json(name = "country_codes") val countryCodes: List<String> = listOf("US"),
  @Json(name = "language") val language: String = "en",
  @Json(name = "user") val user: PlaidUser = PlaidUser("raven-primary-user"),
  @Json(name = "products") val products: List<String>,
  @Json(name = "optional_products") val optionalProducts: List<String>,
  @Json(name = "android_package_name") val androidPackageName: String,
)

data class PlaidLinkTokenResponse(@Json(name = "link_token") val linkToken: String)

data class PlaidExchangeRequest(
  @Json(name = "client_id") val clientId: String,
  @Json(name = "secret") val secret: String,
  @Json(name = "public_token") val publicToken: String,
)

data class PlaidExchangeResponse(
  @Json(name = "access_token") val accessToken: String,
  @Json(name = "item_id") val itemId: String,
)

data class PlaidBalanceRequest(
  @Json(name = "client_id") val clientId: String,
  @Json(name = "secret") val secret: String,
  @Json(name = "access_token") val accessToken: String,
)

data class PlaidBalancesDto(
  @Json(name = "current") val current: Double?,
  @Json(name = "available") val available: Double?,
  @Json(name = "iso_currency_code") val isoCurrencyCode: String?,
)

data class PlaidAccountDto(
  @Json(name = "account_id") val accountId: String,
  @Json(name = "name") val name: String,
  @Json(name = "official_name") val officialName: String?,
  @Json(name = "type") val type: String,
  @Json(name = "subtype") val subtype: String?,
  @Json(name = "balances") val balances: PlaidBalancesDto,
)

data class PlaidBalanceResponse(@Json(name = "accounts") val accounts: List<PlaidAccountDto>)

class PlaidClient(
  private val clientId: String = BuildConfig.PLAID_CLIENT_ID,
  private val secret: String = BuildConfig.PLAID_SECRET,
  private val environment: String = BuildConfig.PLAID_ENV,
) {
  private val baseUrl: String
    get() =
      when (environment.trim().lowercase(Locale.US)) {
        "sandbox" -> "https://sandbox.plaid.com/"
        "development" -> "https://development.plaid.com/"
        else -> "https://production.plaid.com/"
      }

  private val api: PlaidRetrofitService by lazy {
    val okHttp =
      OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()
    val moshi = Moshi.Builder().add(KotlinJsonAdapterFactory()).build()
    Retrofit.Builder()
      .baseUrl(baseUrl)
      .client(okHttp)
      .addConverterFactory(MoshiConverterFactory.create(moshi))
      .build()
      .create(PlaidRetrofitService::class.java)
  }

  fun isConfigured(): Boolean {
    return clientId.isNotBlank() &&
      secret.isNotBlank() &&
      clientId != "MY_PLAID_CLIENT_ID" &&
      secret != "MY_PLAID_SECRET"
  }

  private fun requireConfigured() {
    if (!isConfigured()) {
      throw IllegalStateException(
        "Plaid credentials are not configured. Set PLAID_CLIENT_ID and PLAID_SECRET in the AI Studio Secrets panel."
      )
    }
  }

  suspend fun createLinkToken(focus: PlaidProductFocus = PlaidProductFocus.ALL): Result<String> =
    runCatching {
      requireConfigured()
      api
        .createLinkToken(
          PlaidLinkTokenRequest(
            clientId = clientId,
            secret = secret,
            products = focus.products,
            optionalProducts = focus.optionalProducts,
            androidPackageName = BuildConfig.APPLICATION_ID,
          )
        )
        .linkToken
    }

  suspend fun exchangePublicToken(publicToken: String): Result<PlaidExchangeResponse> =
    runCatching {
      requireConfigured()
      api.exchangePublicToken(
        PlaidExchangeRequest(clientId = clientId, secret = secret, publicToken = publicToken)
      )
    }

  suspend fun fetchBalances(
    accessToken: String,
    connectionId: String,
    institutionIdHint: String,
    institutionNameHint: String,
  ): Result<List<AccountItem>> = runCatching {
    requireConfigured()
    val response =
      api.getBalances(
        PlaidBalanceRequest(clientId = clientId, secret = secret, accessToken = accessToken)
      )
    val matchedBrand = InstitutionCatalog.matchByInstitutionName(institutionNameHint)
    val resolvedInstId = matchedBrand?.id ?: institutionIdHint.ifBlank { "custom" }
    val resolvedInstName = matchedBrand?.name ?: institutionNameHint.ifBlank { "Institution" }
    val now = System.currentTimeMillis()

    response.accounts.map { dto ->
      val category = mapPlaidCategory(dto.type, dto.subtype)
      val rawBalance = dto.balances.current ?: dto.balances.available ?: 0.0
      AccountItem(
        id = "plaid_${dto.accountId}",
        institutionId = resolvedInstId,
        institutionName = resolvedInstName,
        accountLabel = dto.officialName ?: dto.name,
        category = category,
        balanceCents = abs((rawBalance * 100.0).roundToLong()),
        currency = dto.balances.isoCurrencyCode ?: "USD",
        updatedAtEpochMs = now,
        provider = SyncProvider.PLAID,
        connectionId = connectionId,
        externalAccountId = dto.accountId,
      )
    }
  }

  private fun mapPlaidCategory(type: String, subtype: String?): AccountCategory {
    val t = type.lowercase(Locale.US)
    val s = subtype?.lowercase(Locale.US).orEmpty()
    return when {
      t == "credit" -> AccountCategory.CREDIT_CARDS
      t == "loan" -> AccountCategory.LOANS_MORTGAGE
      t == "investment" -> AccountCategory.RETIREMENT
      s.contains("savings") || s.contains("money market") || s.contains("cd") ->
        AccountCategory.SAVINGS
      else -> AccountCategory.CHECKING
    }
  }
}
