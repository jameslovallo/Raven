package com.example.data.crypto

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.example.data.model.AccountItem
import com.example.data.model.InstitutionItem
import com.example.data.model.LinkedConnection
import java.io.File
import java.nio.charset.StandardCharsets
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Hardware-backed Android Keystore vault storing Raven's local account ledger and encrypted live
 * connection credentials inside the app's private files directory.
 */
class LocalVaultStorage(private val context: Context) {

  private val vaultFile: File
    get() = File(context.filesDir, VAULT_FILE_NAME)

  fun loadPayload(): RavenConfigPayload {
    if (!vaultFile.exists()) return RavenConfigPayload(emptyList(), emptyList())
    val payload = vaultFile.readText(StandardCharsets.UTF_8).trim()
    if (payload.isEmpty()) return RavenConfigPayload(emptyList(), emptyList())

    val yamlText =
      if (payload.startsWith(KEYSTORE_PREFIX)) {
        val parts = payload.removePrefix(KEYSTORE_PREFIX).split(":", limit = 2)
        if (parts.size != 2) return RavenConfigPayload(emptyList(), emptyList())
        val iv = Base64.decode(parts[0], Base64.NO_WRAP)
        val ciphertext = Base64.decode(parts[1], Base64.NO_WRAP)
        val key = getOrCreateKeystoreKey() ?: return RavenConfigPayload(emptyList(), emptyList())
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
        String(cipher.doFinal(ciphertext), StandardCharsets.UTF_8)
      } else {
        payload
      }
    return runCatching { YamlCryptoEngine.decodeConfigYaml(yamlText) }
      .getOrDefault(RavenConfigPayload(emptyList(), emptyList()))
  }

  fun savePayload(
    accounts: List<AccountItem>,
    connections: List<LinkedConnection>,
    institutions: List<InstitutionItem>,
  ) {
    val yamlText = YamlCryptoEngine.encodeConfigYaml(accounts, connections, institutions = institutions)
    val key = getOrCreateKeystoreKey()
    val toWrite =
      if (key != null) {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key)
        val ivB64 = Base64.encodeToString(cipher.iv, Base64.NO_WRAP)
        val ctB64 =
          Base64.encodeToString(
            cipher.doFinal(yamlText.toByteArray(StandardCharsets.UTF_8)),
            Base64.NO_WRAP,
          )
        "$KEYSTORE_PREFIX$ivB64:$ctB64"
      } else {
        yamlText
      }
    vaultFile.writeText(toWrite, StandardCharsets.UTF_8)
  }

  fun encryptSecretString(plain: String): String? {
    val key = getOrCreateKeystoreKey() ?: return null
    val cipher = Cipher.getInstance("AES/GCM/NoPadding")
    cipher.init(Cipher.ENCRYPT_MODE, key)
    val ivB64 = Base64.encodeToString(cipher.iv, Base64.NO_WRAP)
    val ctB64 =
      Base64.encodeToString(
        cipher.doFinal(plain.toByteArray(StandardCharsets.UTF_8)),
        Base64.NO_WRAP,
      )
    return "$ivB64:$ctB64"
  }

  fun decryptSecretString(encoded: String?): String? {
    if (encoded.isNullOrBlank()) return null
    val parts = encoded.split(":", limit = 2)
    if (parts.size != 2) return null
    val key = getOrCreateKeystoreKey() ?: return null
    return runCatching {
      val iv = Base64.decode(parts[0], Base64.NO_WRAP)
      val ct = Base64.decode(parts[1], Base64.NO_WRAP)
      val cipher = Cipher.getInstance("AES/GCM/NoPadding")
      cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
      String(cipher.doFinal(ct), StandardCharsets.UTF_8)
    }.getOrNull()
  }

  private fun getOrCreateKeystoreKey(): SecretKey? {
    return runCatching {
      val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
      (keyStore.getKey(KEY_ALIAS, null) as? SecretKey) ?: generateKey()
    }.getOrNull()
  }

  private fun generateKey(): SecretKey {
    val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
    val spec =
      KeyGenParameterSpec.Builder(
          KEY_ALIAS,
          KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
        .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
        .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
        .setKeySize(256)
        .build()
    generator.init(spec)
    return generator.generateKey()
  }

  companion object {
    private const val KEY_ALIAS = "raven_local_vault_aes256"
    private const val VAULT_FILE_NAME = "raven_vault.yml.enc"
    private const val KEYSTORE_PREFIX = "KS1:"
  }
}
