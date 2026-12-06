package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.crypto.YamlCryptoEngine
import com.example.data.model.AccountCategory
import com.example.data.model.AccountItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

  @Test
  fun `app name and initial semantic version match Raven 1_0_0`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertEquals("Raven", appName)
    assertEquals("1.0.0", BuildConfig.APP_VERSION_NAME)
  }

  @Test
  fun `encrypted yaml config roundtrip works under Android Base64`() {
    val accounts =
      listOf(
        AccountItem(
          id = "1",
          institutionId = "chase",
          institutionName = "Chase",
          accountLabel = "Checking",
          category = AccountCategory.CHECKING,
          balanceCents = 425000L,
        ),
        AccountItem(
          id = "2",
          institutionId = "amex",
          institutionName = "American Express",
          accountLabel = "Gold",
          category = AccountCategory.CREDIT_CARDS,
          balanceCents = 115025L,
        ),
        AccountItem(
          id = "3",
          institutionId = "vanguard",
          institutionName = "Vanguard",
          accountLabel = "401k",
          category = AccountCategory.RETIREMENT,
          balanceCents = 8520000L,
        ),
      )

    val encrypted = YamlCryptoEngine.encryptYamlConfig(accounts, "raven-secret-pass".toCharArray())
    assertTrue(encrypted.contains("format: raven-encrypted-yaml-v1"))
    assertTrue(encrypted.contains("cipher: AES-256-GCM"))

    val decrypted = YamlCryptoEngine.decryptYamlConfig(encrypted, "raven-secret-pass".toCharArray())
    assertEquals(3, decrypted.size)
    assertEquals("vanguard", decrypted[2].institutionId)
    assertEquals(8520000L, decrypted[2].balanceCents)
  }
}
