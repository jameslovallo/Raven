package com.example.data.crypto

import android.util.Base64
import com.example.data.model.AccountCategory
import com.example.data.model.AccountItem
import com.example.data.model.CustomScrapeMetadata
import com.example.data.model.InstitutionDestination
import com.example.data.model.InstitutionItem
import com.example.data.model.LinkedConnection
import com.example.data.model.ReminderFrequency
import com.example.data.model.ScrapedFieldSpec
import com.example.data.model.SyncProvider
import com.example.data.model.canonicalInstitutionId
import com.example.data.manual.ExperianImportParser
import java.nio.charset.StandardCharsets
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec
import org.yaml.snakeyaml.DumperOptions
import org.yaml.snakeyaml.LoaderOptions
import org.yaml.snakeyaml.Yaml
import org.yaml.snakeyaml.constructor.SafeConstructor

data class RavenConfigPayload(
  val accounts: List<AccountItem>,
  val connections: List<LinkedConnection> = emptyList(),
  val linkedApps: Map<String, String> = emptyMap(),
  val hasLinkedAppsSection: Boolean = false,
  val institutions: List<InstitutionItem> = emptyList(),
  val wasLegacySchema: Boolean = false,
)

object YamlCryptoEngine {
  private const val OUTER_FORMAT = "raven-encrypted-yaml-v1"
  private const val INNER_SCHEMA = "raven-config-v2"
  private const val LEGACY_SCHEMA = "raven-config-v1"
  private const val CIPHER_NAME = "AES-256-GCM"
  private const val KDF_NAME = "PBKDF2WithHmacSHA256"
  private const val DEFAULT_ITERATIONS = 120_000
  private const val SALT_BYTES = 16
  private const val IV_BYTES = 12
  private const val TAG_BITS = 128
  private const val KEY_BITS = 256

  private val secureRandom = SecureRandom()

  fun encodeConfigYaml(
    accounts: List<AccountItem>,
    connections: List<LinkedConnection> = emptyList(),
    institutions: List<InstitutionItem> = emptyList(),
  ): String {
    val accountMaps =
      accounts.map { account ->
        linkedMapOf<String, Any>(
          "id" to account.id,
          "institutionId" to account.institutionId,
          "accountLabel" to account.accountLabel,
          "category" to account.category.name,
          "balanceCents" to account.balanceCents,
          "currency" to account.currency,
          "updatedAtEpochMs" to account.updatedAtEpochMs,
          "sourceReportedAtEpochMs" to (account.sourceReportedAtEpochMs ?: 0L),
          "provider" to account.provider.name,
          "connectionId" to (account.connectionId ?: ""),
          "externalAccountId" to (account.externalAccountId ?: ""),
          "isHidden" to account.isHidden,
          "paymentDayOfMonth" to (account.paymentDayOfMonth ?: 0),
          "reminderAnchorDate" to (account.reminderAnchorDate ?: ""),
          "reminderFrequency" to (account.reminderFrequency?.name ?: ""),
        ).apply {
          account.customScrape?.let { scrape ->
            val scrapeMap = linkedMapOf<String, Any>()
            scrape.label?.let { putSpec(scrapeMap, "label", it) }
            scrape.balance?.let { putSpec(scrapeMap, "balance", it) }
            scrape.dueDate?.let { putSpec(scrapeMap, "dueDate", it) }
            if (scrapeMap.isNotEmpty()) {
              put("customScrape", scrapeMap)
            }
          }
        }
      }
    val connectionMaps =
      connections.map { conn ->
        linkedMapOf<String, Any>(
          "id" to conn.id,
          "provider" to conn.provider.name,
          "institutionId" to (conn.institutionId ?: ""),
          "providerInstitutionId" to (conn.providerInstitutionId ?: ""),
          "credential" to conn.credential,
          "lastSyncedEpochMs" to conn.lastSyncedEpochMs,
          "excludedExternalAccountIds" to conn.excludedExternalAccountIds,
          "permanentlyRemovedExternalAccountIds" to conn.permanentlyRemovedExternalAccountIds,
        )
      }
    val institutionMaps =
      institutions.map { institution ->
        val destinationType: String
        val destinationValue: String
        when (val destination = institution.destination) {
          InstitutionDestination.None -> {
            destinationType = "NONE"
            destinationValue = ""
          }
          is InstitutionDestination.App -> {
            destinationType = "APP"
            destinationValue = destination.packageName
          }
          is InstitutionDestination.Website -> {
            destinationType = "WEBSITE"
            destinationValue = destination.url
          }
        }
        linkedMapOf<String, Any>(
          "id" to institution.id,
          "name" to institution.name,
          "logoBase64" to (institution.logoBase64 ?: ""),
          "logoUrl" to (institution.logoUrl ?: ""),
          "logoAssetName" to (institution.logoAssetName ?: ""),
          "destinationType" to destinationType,
          "destinationValue" to destinationValue,
        )
      }
    val root =
      linkedMapOf<String, Any>(
        "schema" to INNER_SCHEMA,
        "accounts" to accountMaps,
        "connections" to connectionMaps,
        "institutions" to institutionMaps,
      )
    val options =
      DumperOptions().apply {
        defaultFlowStyle = DumperOptions.FlowStyle.BLOCK
        isPrettyFlow = true
        indent = 2
      }
    return Yaml(options).dump(root)
  }

  @Suppress("UNCHECKED_CAST")
  fun decodeConfigYaml(yamlText: String): RavenConfigPayload {
    val loader = Yaml(SafeConstructor(LoaderOptions()))
    val parsed =
      loader.load<Any?>(yamlText) as? Map<String, Any?>
        ?: throw IllegalArgumentException("Invalid YAML structure")
    val schema = parsed["schema"] as? String
    if (schema != INNER_SCHEMA && schema != LEGACY_SCHEMA) {
      throw IllegalArgumentException("Unsupported Raven YAML schema: $schema")
    }
    val isLegacy = schema == LEGACY_SCHEMA
    val rawAccounts = parsed["accounts"] as? List<Map<String, Any?>> ?: emptyList()
    val legacyInstitutions = linkedMapOf<String, InstitutionItem>()
    val legacyAccountInstitutionIds = mutableMapOf<String, String>()
    val accounts =
      rawAccounts.mapNotNull { entry ->
        val id = entry["id"]?.toString()?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
        val legacyName = entry["institutionName"]?.toString()?.ifBlank { null } ?: "Institution"
        val legacySourceUrl = entry["manualSourceUrl"]?.toString()?.takeIf { it.isNotBlank() }
        val isLegacyExperian = isLegacy && ExperianImportParser.isExperianReportUrl(legacySourceUrl)
        val storedInstitutionId = entry["institutionId"]?.toString()?.takeIf { it.isNotBlank() }
        val institutionId =
          when {
            isLegacyExperian && storedInstitutionId != null -> storedInstitutionId
            isLegacy -> canonicalInstitutionId(legacyName)
            else -> storedInstitutionId ?: "institution"
          }
        legacyAccountInstitutionIds[id] = institutionId
        if (isLegacy) {
          val legacyUrl = legacySourceUrl
          val isExperian = ExperianImportParser.isExperianReportUrl(legacyUrl)
          val oldInstitutionId = entry["institutionId"]?.toString().orEmpty()
          val destination =
            if (!isExperian && legacyUrl != null) InstitutionDestination.Website(legacyUrl)
            else InstitutionDestination.None
          val candidate =
            InstitutionItem(
              id = institutionId,
              name = legacyName,
              logoBase64 = entry["logoBase64"]?.toString()?.takeIf { it.isNotBlank() },
              logoUrl = entry["logoUrl"]?.toString()?.takeIf { it.isNotBlank() },
              logoAssetName = entry["logoAssetName"]?.toString()?.takeIf { it.isNotBlank() },
              destination = destination,
            )
          val prior = legacyInstitutions[institutionId]
          legacyInstitutions[institutionId] =
            when {
              prior == null -> candidate
              prior.destination == InstitutionDestination.None && candidate.destination != InstitutionDestination.None ->
                candidate.copy(
                  logoBase64 = candidate.logoBase64 ?: prior.logoBase64,
                  logoUrl = candidate.logoUrl ?: prior.logoUrl,
                  logoAssetName = candidate.logoAssetName ?: prior.logoAssetName,
                )
              else -> prior
            }
          if (oldInstitutionId.isNotBlank()) legacyAccountInstitutionIds["legacy:$oldInstitutionId"] = institutionId
        }
        val accountLabel = entry["accountLabel"]?.toString().orEmpty()
        val categoryName = entry["category"]?.toString() ?: AccountCategory.CHECKING.name
        val category =
          runCatching { AccountCategory.valueOf(categoryName) }
            .getOrDefault(AccountCategory.CHECKING)
        val balanceCents = (entry["balanceCents"] as? Number)?.toLong() ?: 0L
        val currency = entry["currency"]?.toString() ?: "USD"
        val updatedAt =
          (entry["updatedAtEpochMs"] as? Number)?.toLong() ?: System.currentTimeMillis()
        val providerName = entry["provider"]?.toString() ?: SyncProvider.MANUAL.name
        val provider =
          when {
            isLegacy && providerName == SyncProvider.MANUAL.name &&
              ExperianImportParser.isExperianReportUrl(legacySourceUrl) -> SyncProvider.EXPERIAN
            else -> runCatching { SyncProvider.valueOf(providerName) }.getOrDefault(SyncProvider.MANUAL)
          }
        val connectionId = entry["connectionId"]?.toString()?.takeIf { it.isNotBlank() }
        val externalAccountId = entry["externalAccountId"]?.toString()?.takeIf { it.isNotBlank() }
        val reminderFrequency =
          entry["reminderFrequency"]?.toString()?.takeIf { it.isNotBlank() }?.let {
            runCatching { ReminderFrequency.valueOf(it) }.getOrNull()
          }
        val reminderAnchorDate =
          entry["reminderAnchorDate"]?.toString()?.takeIf { it.isNotBlank() }
        AccountItem(
          id = id,
          institutionId = institutionId,
          accountLabel = accountLabel,
          category = category,
          balanceCents = balanceCents,
          currency = currency,
          updatedAtEpochMs = updatedAt,
          sourceReportedAtEpochMs =
            (entry["sourceReportedAtEpochMs"] as? Number)?.toLong()?.takeIf { it > 0L },
          provider = provider,
          connectionId = connectionId,
          externalAccountId = externalAccountId,
          isHidden = entry["isHidden"] as? Boolean ?: false,
          paymentDayOfMonth = (entry["paymentDayOfMonth"] as? Number)?.toInt()?.takeIf { it in 1..31 },
          reminderAnchorDate = reminderAnchorDate,
          reminderFrequency = reminderFrequency,
          customScrape = decodeCustomScrape(entry["customScrape"] as? Map<String, Any?>),
        )
      }

    val rawConnections = parsed["connections"] as? List<Map<String, Any?>> ?: emptyList()
    val connections =
      rawConnections.mapNotNull { entry ->
        val id = entry["id"]?.toString()?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
        val providerName = entry["provider"]?.toString() ?: return@mapNotNull null
        val provider = runCatching { SyncProvider.valueOf(providerName) }.getOrNull()
          ?: return@mapNotNull null
        val credential = entry["credential"]?.toString()?.takeIf { it.isNotBlank() }
          ?: return@mapNotNull null
        val legacyName = entry["institutionName"]?.toString()?.ifBlank { null }
        val institutionId =
          when {
            isLegacy && provider != SyncProvider.PLAID -> null
            isLegacy ->
              accounts.firstOrNull { it.connectionId == id }?.institutionId
                ?: legacyName?.let(::canonicalInstitutionId)
            else -> entry["institutionId"]?.toString()?.takeIf { it.isNotBlank() }
          }
        val providerInstitutionId =
          entry["providerInstitutionId"]?.toString()?.takeIf { it.isNotBlank() }
            ?: if (isLegacy && provider == SyncProvider.PLAID) {
              entry["institutionId"]?.toString()?.takeIf { it.isNotBlank() }
            } else {
              null
            }
        if (isLegacy && provider == SyncProvider.PLAID && institutionId != null && legacyName != null) {
          val prior = legacyInstitutions[institutionId]
          legacyInstitutions[institutionId] =
            if (prior == null) {
              InstitutionItem(
                id = institutionId,
                name = legacyName,
                logoBase64 = entry["logoBase64"]?.toString()?.takeIf { it.isNotBlank() },
                logoUrl = entry["logoUrl"]?.toString()?.takeIf { it.isNotBlank() },
                logoAssetName = entry["logoAssetName"]?.toString()?.takeIf { it.isNotBlank() },
              )
            } else {
              prior.copy(
                logoBase64 = prior.logoBase64 ?: entry["logoBase64"]?.toString()?.takeIf { it.isNotBlank() },
                logoUrl = prior.logoUrl ?: entry["logoUrl"]?.toString()?.takeIf { it.isNotBlank() },
                logoAssetName = prior.logoAssetName ?: entry["logoAssetName"]?.toString()?.takeIf { it.isNotBlank() },
              )
            }
        }
        val lastSynced =
          (entry["lastSyncedEpochMs"] as? Number)?.toLong() ?: System.currentTimeMillis()
        val excluded =
          (entry["excludedExternalAccountIds"] as? List<*>)
            ?.mapNotNull { it?.toString()?.takeIf { value -> value.isNotBlank() } }
            .orEmpty()
        val permanentlyRemoved =
          (entry["permanentlyRemovedExternalAccountIds"] as? List<*>)
            ?.mapNotNull { it?.toString()?.takeIf { value -> value.isNotBlank() } }
            .orEmpty()
        LinkedConnection(
          id = id,
          provider = provider,
          institutionId = institutionId,
          providerInstitutionId = providerInstitutionId,
          credential = credential,
          lastSyncedEpochMs = lastSynced,
          excludedExternalAccountIds = excluded,
          permanentlyRemovedExternalAccountIds = permanentlyRemoved,
        )
      }

    val hasLinkedAppsSection = parsed.containsKey("linkedApps")
    val rawLinkedApps = parsed["linkedApps"] as? Map<*, *>
    val linkedApps =
      rawLinkedApps
        ?.entries
        ?.mapNotNull { (k, v) ->
          val key = k?.toString()?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
          val value = v?.toString() ?: return@mapNotNull null
          key to value
        }
        ?.toMap()
        .orEmpty()

    val rawInstitutions = parsed["institutions"] as? List<Map<String, Any?>> ?: emptyList()
    val decodedInstitutions =
      rawInstitutions.mapNotNull { entry ->
        val id = entry["id"]?.toString()?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
        val name = entry["name"]?.toString()?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
        val destinationValue = entry["destinationValue"]?.toString().orEmpty()
        val destination =
          when (entry["destinationType"]?.toString()) {
            "APP" -> destinationValue.takeIf { it.isNotBlank() }?.let { InstitutionDestination.App(it) }
            "WEBSITE" -> destinationValue.takeIf { it.isNotBlank() }?.let { InstitutionDestination.Website(it) }
            else -> null
          } ?: InstitutionDestination.None
        InstitutionItem(
          id = id,
          name = name,
          logoBase64 = entry["logoBase64"]?.toString()?.takeIf { it.isNotBlank() },
          logoUrl = entry["logoUrl"]?.toString()?.takeIf { it.isNotBlank() },
          logoAssetName = entry["logoAssetName"]?.toString()?.takeIf { it.isNotBlank() },
          destination = destination,
        )
      }

    val institutionsById =
      (if (isLegacy) legacyInstitutions.values else decodedInstitutions).associateBy { it.id }.toMutableMap()
    accounts.forEach { account ->
      if (account.institutionId !in institutionsById) {
        val brand = com.example.data.model.InstitutionCatalog.findById(account.institutionId)
        institutionsById[account.institutionId] =
          InstitutionItem(
            id = account.institutionId,
            name = brand?.name ?: account.institutionId.removePrefix("custom-").replace('-', ' ')
              .replaceFirstChar { it.uppercase() },
          )
      }
    }
    val institutionsWithDestinations =
      institutionsById.map { (id, institution) ->
        val legacyId =
          legacyAccountInstitutionIds.entries
            .firstOrNull { (key, mappedId) -> key.startsWith("legacy:") && mappedId == id }
            ?.key
            ?.removePrefix("legacy:")
        val linkedPackage =
          linkedApps[id]
            ?: legacyId?.let(linkedApps::get)
            ?: accounts.firstNotNullOfOrNull { account ->
              linkedApps[account.id]?.takeIf { account.institutionId == id }
            }
        if (institution.destination == InstitutionDestination.None && !linkedPackage.isNullOrBlank()) {
          institution.copy(destination = InstitutionDestination.App(linkedPackage))
        } else {
          institution
        }
      }

    return RavenConfigPayload(
      accounts = accounts,
      connections = connections,
      institutions = institutionsWithDestinations,
      linkedApps = linkedApps,
      hasLinkedAppsSection = hasLinkedAppsSection,
      wasLegacySchema = isLegacy,
    )
  }

  fun encryptYamlConfig(
    accounts: List<AccountItem>,
    passphrase: CharArray,
    connections: List<LinkedConnection> = emptyList(),
    institutions: List<InstitutionItem> = emptyList(),
  ): String {
    require(passphrase.isNotEmpty()) { "Sync passphrase cannot be empty" }
    val plaintext =
      encodeConfigYaml(accounts, connections, institutions).toByteArray(StandardCharsets.UTF_8)
    val salt = ByteArray(SALT_BYTES).also { secureRandom.nextBytes(it) }
    val iv = ByteArray(IV_BYTES).also { secureRandom.nextBytes(it) }
    val key = deriveKey(passphrase, salt, DEFAULT_ITERATIONS)

    val cipher = Cipher.getInstance("AES/GCM/NoPadding")
    cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(TAG_BITS, iv))
    val ciphertext = cipher.doFinal(plaintext)

    val envelope =
      linkedMapOf<String, Any>(
        "format" to OUTER_FORMAT,
        "cipher" to CIPHER_NAME,
        "kdf" to KDF_NAME,
        "iterations" to DEFAULT_ITERATIONS,
        "salt" to Base64.encodeToString(salt, Base64.NO_WRAP),
        "iv" to Base64.encodeToString(iv, Base64.NO_WRAP),
        "ciphertext" to Base64.encodeToString(ciphertext, Base64.NO_WRAP),
      )
    val options =
      DumperOptions().apply {
        defaultFlowStyle = DumperOptions.FlowStyle.BLOCK
        isPrettyFlow = true
        indent = 2
      }
    return Yaml(options).dump(envelope)
  }

  @Suppress("UNCHECKED_CAST")
  fun decryptYamlConfig(encryptedYaml: String, passphrase: CharArray): RavenConfigPayload {
    require(passphrase.isNotEmpty()) { "Sync passphrase cannot be empty" }
    val loader = Yaml(SafeConstructor(LoaderOptions()))
    val envelope =
      loader.load<Any?>(encryptedYaml) as? Map<String, Any?>
        ?: throw IllegalArgumentException("Invalid encrypted YAML file")

    val format = envelope["format"]?.toString()
    if (format != OUTER_FORMAT) {
      throw IllegalArgumentException("Unrecognized encrypted config format")
    }
    val iterations = (envelope["iterations"] as? Number)?.toInt() ?: DEFAULT_ITERATIONS
    val saltB64 = envelope["salt"]?.toString() ?: throw IllegalArgumentException("Missing salt")
    val ivB64 = envelope["iv"]?.toString() ?: throw IllegalArgumentException("Missing IV")
    val cipherB64 =
      envelope["ciphertext"]?.toString() ?: throw IllegalArgumentException("Missing ciphertext")

    val salt = Base64.decode(saltB64, Base64.DEFAULT)
    val iv = Base64.decode(ivB64, Base64.DEFAULT)
    val ciphertext = Base64.decode(cipherB64, Base64.DEFAULT)
    val key = deriveKey(passphrase, salt, iterations)

    val cipher = Cipher.getInstance("AES/GCM/NoPadding")
    cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_BITS, iv))
    val plaintext = cipher.doFinal(ciphertext)
    return decodeConfigYaml(String(plaintext, StandardCharsets.UTF_8))
  }

  private fun putSpec(
    target: MutableMap<String, Any>,
    key: String,
    spec: ScrapedFieldSpec,
  ) {
    target[key] =
      linkedMapOf<String, Any>(
        "pageUrl" to spec.pageUrl,
        "selector" to spec.selector,
        "lastValueText" to (spec.lastValueText ?: ""),
      )
  }

  @Suppress("UNCHECKED_CAST")
  private fun decodeFieldSpec(raw: Any?): ScrapedFieldSpec? {
    val map = raw as? Map<String, Any?> ?: return null
    val pageUrl = map["pageUrl"]?.toString()?.takeIf { it.isNotBlank() } ?: return null
    val selector = map["selector"]?.toString()?.takeIf { it.isNotBlank() } ?: return null
    val lastValueText = map["lastValueText"]?.toString()?.takeIf { it.isNotBlank() }
    return ScrapedFieldSpec(
      pageUrl = pageUrl,
      selector = selector,
      lastValueText = lastValueText,
    )
  }

  private fun decodeCustomScrape(raw: Map<String, Any?>?): CustomScrapeMetadata? {
    if (raw == null) return null
    val label = decodeFieldSpec(raw["label"])
    val balance = decodeFieldSpec(raw["balance"])
    val dueDate = decodeFieldSpec(raw["dueDate"])
    if (label == null && balance == null && dueDate == null) return null
    return CustomScrapeMetadata(label = label, balance = balance, dueDate = dueDate)
  }

  private fun deriveKey(passphrase: CharArray, salt: ByteArray, iterations: Int): SecretKeySpec {
    val spec = PBEKeySpec(passphrase, salt, iterations, KEY_BITS)
    return try {
      val factory = SecretKeyFactory.getInstance(KDF_NAME)
      val raw = factory.generateSecret(spec).encoded
      SecretKeySpec(raw, "AES")
    } finally {
      spec.clearPassword()
    }
  }
}
