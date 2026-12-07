package com.example.data.crypto

import android.util.Base64
import com.example.data.model.AccountCategory
import com.example.data.model.AccountItem
import com.example.data.model.LinkedConnection
import com.example.data.model.ReminderFrequency
import com.example.data.model.SyncProvider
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
)

object YamlCryptoEngine {
  private const val OUTER_FORMAT = "raven-encrypted-yaml-v1"
  private const val INNER_SCHEMA = "raven-config-v1"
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
    linkedApps: Map<String, String> = emptyMap(),
  ): String {
    val accountMaps =
      accounts.map { account ->
        linkedMapOf<String, Any>(
          "id" to account.id,
          "institutionId" to account.institutionId,
          "institutionName" to account.institutionName,
          "accountLabel" to account.accountLabel,
          "category" to account.category.name,
          "balanceCents" to account.balanceCents,
          "currency" to account.currency,
          "updatedAtEpochMs" to account.updatedAtEpochMs,
          "sourceReportedAtEpochMs" to (account.sourceReportedAtEpochMs ?: 0L),
          "provider" to account.provider.name,
          "connectionId" to (account.connectionId ?: ""),
          "externalAccountId" to (account.externalAccountId ?: ""),
          "logoBase64" to (account.logoBase64 ?: ""),
          "logoUrl" to (account.logoUrl ?: ""),
          "logoAssetName" to (account.logoAssetName ?: ""),
          "isHidden" to account.isHidden,
          "manualSourceUrl" to (account.manualSourceUrl ?: ""),
          "balanceLocator" to (account.balanceLocator ?: ""),
          "paymentDayOfMonth" to (account.paymentDayOfMonth ?: 0),
          "reminderAnchorDate" to (account.reminderAnchorDate ?: ""),
          "reminderFrequency" to (account.reminderFrequency?.name ?: ""),
        )
      }
    val connectionMaps =
      connections.map { conn ->
        linkedMapOf<String, Any>(
          "id" to conn.id,
          "provider" to conn.provider.name,
          "institutionId" to conn.institutionId,
          "institutionName" to conn.institutionName,
          "credential" to conn.credential,
          "lastSyncedEpochMs" to conn.lastSyncedEpochMs,
          "logoBase64" to (conn.logoBase64 ?: ""),
          "logoUrl" to (conn.logoUrl ?: ""),
          "logoAssetName" to (conn.logoAssetName ?: ""),
          "excludedExternalAccountIds" to conn.excludedExternalAccountIds,
          "permanentlyRemovedExternalAccountIds" to conn.permanentlyRemovedExternalAccountIds,
        )
      }
    val root =
      linkedMapOf<String, Any>(
        "schema" to INNER_SCHEMA,
        "updatedAtEpochMs" to System.currentTimeMillis(),
        "accounts" to accountMaps,
        "connections" to connectionMaps,
        "linkedApps" to linkedApps,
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
    if (schema != INNER_SCHEMA) {
      throw IllegalArgumentException("Unsupported Raven YAML schema: $schema")
    }
    val rawAccounts = parsed["accounts"] as? List<Map<String, Any?>> ?: emptyList()
    val accounts =
      rawAccounts.mapNotNull { entry ->
        val id = entry["id"]?.toString()?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
        val institutionId = entry["institutionId"]?.toString() ?: "custom"
        val institutionName = entry["institutionName"]?.toString() ?: "Institution"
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
          runCatching { SyncProvider.valueOf(providerName) }.getOrDefault(SyncProvider.MANUAL)
        val connectionId = entry["connectionId"]?.toString()?.takeIf { it.isNotBlank() }
        val externalAccountId = entry["externalAccountId"]?.toString()?.takeIf { it.isNotBlank() }
        val logoBase64 = entry["logoBase64"]?.toString()?.takeIf { it.isNotBlank() }
        val logoUrl = entry["logoUrl"]?.toString()?.takeIf { it.isNotBlank() }
        val logoAssetName = entry["logoAssetName"]?.toString()?.takeIf { it.isNotBlank() }
        val reminderFrequency =
          entry["reminderFrequency"]?.toString()?.takeIf { it.isNotBlank() }?.let {
            runCatching { ReminderFrequency.valueOf(it) }.getOrNull()
          }
        val reminderAnchorDate =
          entry["reminderAnchorDate"]?.toString()?.takeIf { it.isNotBlank() }
        AccountItem(
          id = id,
          institutionId = institutionId,
          institutionName = institutionName,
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
          logoBase64 = logoBase64,
          logoUrl = logoUrl,
          logoAssetName = logoAssetName,
          isHidden = entry["isHidden"] as? Boolean ?: false,
          manualSourceUrl = entry["manualSourceUrl"]?.toString()?.takeIf { it.isNotBlank() },
          balanceLocator = entry["balanceLocator"]?.toString()?.takeIf { it.isNotBlank() },
          paymentDayOfMonth = (entry["paymentDayOfMonth"] as? Number)?.toInt()?.takeIf { it in 1..31 },
          reminderAnchorDate = reminderAnchorDate,
          reminderFrequency = reminderFrequency,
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
        val institutionId = entry["institutionId"]?.toString() ?: "custom"
        val institutionName = entry["institutionName"]?.toString() ?: "Institution"
        val lastSynced =
          (entry["lastSyncedEpochMs"] as? Number)?.toLong() ?: System.currentTimeMillis()
        val logoBase64 = entry["logoBase64"]?.toString()?.takeIf { it.isNotBlank() }
        val logoUrl = entry["logoUrl"]?.toString()?.takeIf { it.isNotBlank() }
        val logoAssetName = entry["logoAssetName"]?.toString()?.takeIf { it.isNotBlank() }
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
          institutionName = institutionName,
          credential = credential,
          lastSyncedEpochMs = lastSynced,
          logoBase64 = logoBase64,
          logoUrl = logoUrl,
          logoAssetName = logoAssetName,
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

    return RavenConfigPayload(
      accounts = accounts,
      connections = connections,
      linkedApps = linkedApps,
      hasLinkedAppsSection = hasLinkedAppsSection,
    )
  }

  fun encryptYamlConfig(
    accounts: List<AccountItem>,
    passphrase: CharArray,
    connections: List<LinkedConnection> = emptyList(),
    linkedApps: Map<String, String> = emptyMap(),
  ): String {
    require(passphrase.isNotEmpty()) { "Sync passphrase cannot be empty" }
    val plaintext = encodeConfigYaml(accounts, connections, linkedApps).toByteArray(StandardCharsets.UTF_8)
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
