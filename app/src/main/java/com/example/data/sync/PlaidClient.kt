package com.example.data.sync

import com.example.BuildConfig
import com.example.data.model.AccountCategory
import com.example.data.model.AccountItem
import com.example.data.model.InstitutionCatalog
import com.example.data.model.InstitutionItem
import com.example.data.model.ProviderAccountRecord
import com.example.data.model.SyncProvider
import com.example.data.model.institutionIconUrl
import com.example.data.model.customInstitutionId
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

  @POST("link/token/get")
  suspend fun getLinkToken(@Body request: PlaidLinkTokenGetRequest): PlaidLinkTokenGetResponse

  @POST("item/public_token/exchange")
  suspend fun exchangePublicToken(@Body request: PlaidExchangeRequest): PlaidExchangeResponse

  @POST("accounts/balance/get")
  suspend fun getBalances(@Body request: PlaidBalanceRequest): PlaidBalanceResponse

  @POST("item/get")
  suspend fun getItem(@Body request: PlaidItemGetRequest): PlaidItemGetResponse

  @POST("institutions/get_by_id")
  suspend fun getInstitutionById(
    @Body request: PlaidInstitutionByIdRequest
  ): PlaidInstitutionByIdResponse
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
  @Json(name = "android_package_name") val androidPackageName: String? = null,
  /** Present only for Hosted Link; asks Plaid to also return `hosted_link_url`. */
  @Json(name = "hosted_link") val hostedLink: PlaidHostedLinkOptions? = null,
)

/** `hosted_link` options. Empty is valid; the session result is read with /link/token/get. */
class PlaidHostedLinkOptions

data class PlaidLinkTokenResponse(
  @Json(name = "link_token") val linkToken: String,
  @Json(name = "hosted_link_url") val hostedLinkUrl: String? = null,
)

data class PlaidLinkTokenGetRequest(
  @Json(name = "client_id") val clientId: String,
  @Json(name = "secret") val secret: String,
  @Json(name = "link_token") val linkToken: String,
)

data class PlaidLinkInstitutionDto(
  @Json(name = "institution_id") val institutionId: String? = null,
  @Json(name = "name") val name: String? = null,
)

data class PlaidItemAddResultDto(
  @Json(name = "public_token") val publicToken: String? = null,
  @Json(name = "institution") val institution: PlaidLinkInstitutionDto? = null,
)

data class PlaidLinkResultsDto(
  @Json(name = "item_add_results") val itemAddResults: List<PlaidItemAddResultDto>? = null,
)

data class PlaidOnSuccessMetadataDto(
  @Json(name = "institution") val institution: PlaidLinkInstitutionDto? = null,
)

data class PlaidOnSuccessDto(
  @Json(name = "public_token") val publicToken: String? = null,
  @Json(name = "metadata") val metadata: PlaidOnSuccessMetadataDto? = null,
)

data class PlaidLinkSessionDto(
  @Json(name = "link_session_id") val linkSessionId: String? = null,
  @Json(name = "finished_at") val finishedAt: String? = null,
  @Json(name = "results") val results: PlaidLinkResultsDto? = null,
  @Json(name = "on_success") val onSuccess: PlaidOnSuccessDto? = null,
  @Json(name = "exit_reason") val exitReason: String? = null,
)

data class PlaidLinkTokenGetResponse(
  @Json(name = "link_sessions") val linkSessions: List<PlaidLinkSessionDto>? = null
)

/** A Hosted Link session: open [url] in a browser view, then poll with [linkToken]. */
data class PlaidHostedSession(val linkToken: String, val url: String)

/** What /link/token/get says about a Hosted Link session. */
sealed interface HostedLinkOutcome {
  data object Pending : HostedLinkOutcome

  data class Success(
    val publicToken: String,
    val institutionId: String?,
    val institutionName: String?,
  ) : HostedLinkOutcome

  /** The session ended without linking an account (user closed Link or it errored). */
  data object Exited : HostedLinkOutcome
}

/** Interprets /link/token/get. Prefers `results.item_add_results`, falls back to `on_success`. */
fun parseHostedLinkOutcome(response: PlaidLinkTokenGetResponse): HostedLinkOutcome {
  val sessions = response.linkSessions.orEmpty()
  for (session in sessions) {
    val fromResults = session.results?.itemAddResults?.firstOrNull { !it.publicToken.isNullOrBlank() }
    if (fromResults != null) {
      return HostedLinkOutcome.Success(
        publicToken = fromResults.publicToken!!,
        institutionId = fromResults.institution?.institutionId,
        institutionName = fromResults.institution?.name,
      )
    }
    val legacy = session.onSuccess?.publicToken?.takeIf { it.isNotBlank() }
    if (legacy != null) {
      val inst = session.onSuccess.metadata?.institution
      return HostedLinkOutcome.Success(legacy, inst?.institutionId, inst?.name)
    }
  }
  return if (sessions.any { !it.finishedAt.isNullOrBlank() }) HostedLinkOutcome.Exited
  else HostedLinkOutcome.Pending
}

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

data class PlaidItemGetRequest(
  @Json(name = "client_id") val clientId: String,
  @Json(name = "secret") val secret: String,
  @Json(name = "access_token") val accessToken: String,
)

data class PlaidItemDto(@Json(name = "institution_id") val institutionId: String?)

data class PlaidItemGetResponse(@Json(name = "item") val item: PlaidItemDto)

data class PlaidInstitutionOptions(
  @Json(name = "include_optional_metadata") val includeOptionalMetadata: Boolean = true
)

data class PlaidInstitutionByIdRequest(
  @Json(name = "client_id") val clientId: String,
  @Json(name = "secret") val secret: String,
  @Json(name = "institution_id") val institutionId: String,
  @Json(name = "country_codes") val countryCodes: List<String> = listOf("US"),
  @Json(name = "options") val options: PlaidInstitutionOptions = PlaidInstitutionOptions(true),
)

data class PlaidInstitutionMetadata(
  @Json(name = "institution_id") val institutionId: String?,
  @Json(name = "name") val name: String?,
  @Json(name = "logo") val logo: String?,
  @Json(name = "url") val url: String?,
  @Json(name = "primary_color") val primaryColor: String?,
)

data class PlaidInstitutionByIdResponse(
  @Json(name = "institution") val institution: PlaidInstitutionMetadata
)

data class PlaidInstitutionVisuals(
  val plaidInstitutionId: String?,
  val name: String?,
  val logoBase64: String?,
  val logoUrl: String?,
)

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

  /**
   * Creates a Hosted Link session. Fails when Plaid does not return `hosted_link_url` so callers
   * can fall back to the native Link SDK.
   */
  suspend fun createHostedLink(
    focus: PlaidProductFocus = PlaidProductFocus.ALL
  ): Result<PlaidHostedSession> = runCatching {
    requireConfigured()
    val response =
      api.createLinkToken(
        PlaidLinkTokenRequest(
          clientId = clientId,
          secret = secret,
          products = focus.products,
          optionalProducts = focus.optionalProducts,
          hostedLink = PlaidHostedLinkOptions(),
        )
      )
    val url = response.hostedLinkUrl?.takeIf { it.startsWith("https://") }
      ?: throw IllegalStateException("Plaid did not return a Hosted Link URL")
    PlaidHostedSession(linkToken = response.linkToken, url = url)
  }

  suspend fun getHostedLinkOutcome(linkToken: String): Result<HostedLinkOutcome> = runCatching {
    requireConfigured()
    parseHostedLinkOutcome(
      api.getLinkToken(PlaidLinkTokenGetRequest(clientId, secret, linkToken))
    )
  }

  suspend fun exchangePublicToken(publicToken: String): Result<PlaidExchangeResponse> =
    runCatching {
      requireConfigured()
      api.exchangePublicToken(
        PlaidExchangeRequest(clientId = clientId, secret = secret, publicToken = publicToken)
      )
    }

  suspend fun fetchInstitutionVisuals(
    accessToken: String,
    plaidInstitutionIdHint: String? = null,
  ): Result<PlaidInstitutionVisuals> = runCatching {
    requireConfigured()
    val resolvedPlaidInstId =
      plaidInstitutionIdHint?.takeIf { it.isNotBlank() }
        ?: api
          .getItem(PlaidItemGetRequest(clientId = clientId, secret = secret, accessToken = accessToken))
          .item
          .institutionId
          ?.takeIf { it.isNotBlank() }

    if (resolvedPlaidInstId.isNullOrBlank()) {
      return@runCatching PlaidInstitutionVisuals(null, null, null, null)
    }

    val inst =
      api
        .getInstitutionById(
          PlaidInstitutionByIdRequest(
            clientId = clientId,
            secret = secret,
            institutionId = resolvedPlaidInstId,
          )
        )
        .institution

    PlaidInstitutionVisuals(
      plaidInstitutionId = inst.institutionId ?: resolvedPlaidInstId,
      name = inst.name,
      logoBase64 = inst.logo?.trim()?.takeIf { it.isNotBlank() },
      logoUrl = institutionIconUrl(inst.url),
    )
  }

  suspend fun fetchBalances(
    accessToken: String,
    connectionId: String,
    institutionIdHint: String,
    institutionNameHint: String,
    logoBase64: String? = null,
    logoUrl: String? = null,
  ): Result<List<ProviderAccountRecord>> = runCatching {
    requireConfigured()
    val response =
      api.getBalances(
        PlaidBalanceRequest(clientId = clientId, secret = secret, accessToken = accessToken)
      )
    val matchedBrand = InstitutionCatalog.matchByInstitutionName(institutionNameHint)
    val resolvedInstId =
      institutionIdHint.takeIf { it.isNotBlank() }
        ?: matchedBrand?.id
        ?: customInstitutionId(institutionNameHint)
    val resolvedInstName = matchedBrand?.name ?: institutionNameHint.ifBlank { "Institution" }
    val resolvedLogoUrl = logoUrl ?: institutionIconUrl(matchedBrand?.domain)
    val institution =
      InstitutionItem(
        id = resolvedInstId,
        name = resolvedInstName,
        logoBase64 = logoBase64,
        logoUrl = resolvedLogoUrl,
      )
    val now = System.currentTimeMillis()

    response.accounts.map { dto ->
      val category = mapPlaidCategory(dto.type, dto.subtype)
      val rawBalance = dto.balances.current ?: dto.balances.available ?: 0.0
      ProviderAccountRecord(
        account =
          AccountItem(
            id = "plaid_${dto.accountId}",
            institutionId = resolvedInstId,
            accountLabel = dto.officialName ?: dto.name,
            category = category,
            balanceCents = abs((rawBalance * 100.0).roundToLong()),
            currency = dto.balances.isoCurrencyCode ?: "USD",
            updatedAtEpochMs = now,
            provider = SyncProvider.PLAID,
            connectionId = connectionId,
            externalAccountId = dto.accountId,
          ),
        institution = institution,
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
