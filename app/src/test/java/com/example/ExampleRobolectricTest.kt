package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.crypto.YamlCryptoEngine
import com.example.data.model.AccountCategory
import com.example.data.model.AccountItem
import com.example.data.model.LinkedConnection
import com.example.data.model.SyncProvider
import com.example.data.sync.SimpleFinClient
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
  fun `app name and semantic version format match Raven`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertEquals("Raven", appName)
    assertTrue(
      "Expected semantic version X.Y.Z, got ${BuildConfig.APP_VERSION_NAME}",
      BuildConfig.APP_VERSION_NAME.matches(Regex("^\\d+\\.\\d+\\.\\d+$")),
    )
  }

  @Test
  fun `encrypted yaml config roundtrip preserves accounts and live connections`() {
    val accounts =
      listOf(
        AccountItem(
          id = "1",
          institutionId = "msufcu",
          institutionName = "MSU Federal Credit Union",
          accountLabel = "Spartan Checking",
          category = AccountCategory.CHECKING,
          balanceCents = 425000L,
          provider = SyncProvider.PLAID,
          connectionId = "plaid_item_1",
          externalAccountId = "ext_1",
          logoBase64 = "iVBORw0KGgoAAAANSUhEUg==",
          logoUrl = "https://t2.gstatic.com/faviconV2?client=SOCIAL&type=FAVICON&fallback_opts=TYPE,SIZE,URL&url=https://msufcu.org&size=256",
        ),
        AccountItem(
          id = "2",
          institutionId = "aidvantage",
          institutionName = "Aidvantage",
          accountLabel = "Federal Student Loan",
          category = AccountCategory.LOANS_MORTGAGE,
          balanceCents = 1850000L,
          provider = SyncProvider.SIMPLEFIN,
          connectionId = "sf_conn_1",
          externalAccountId = "sf_ext_2",
        ),
      )

    val connections =
      listOf(
        LinkedConnection(
          id = "plaid_item_1",
          provider = SyncProvider.PLAID,
          institutionId = "msufcu",
          institutionName = "MSU Federal Credit Union",
          credential = "access-production-sample-token",
          logoBase64 = "iVBORw0KGgoAAAANSUhEUg==",
        ),
        LinkedConnection(
          id = "sf_conn_1",
          provider = SyncProvider.SIMPLEFIN,
          institutionId = "aidvantage",
          institutionName = "Aidvantage",
          credential = "https://user:pass@beta-bridge.simplefin.org/simplefin",
        ),
      )

    val encrypted =
      YamlCryptoEngine.encryptYamlConfig(
        accounts = accounts,
        passphrase = "raven-secret-pass".toCharArray(),
        connections = connections,
      )
    assertTrue(encrypted.contains("format: raven-encrypted-yaml-v1"))
    assertTrue(encrypted.contains("cipher: AES-256-GCM"))

    val decrypted =
      YamlCryptoEngine.decryptYamlConfig(encrypted, "raven-secret-pass".toCharArray())
    assertEquals(2, decrypted.accounts.size)
    assertEquals(2, decrypted.connections.size)
    assertEquals(SyncProvider.PLAID, decrypted.connections[0].provider)
    assertEquals(SyncProvider.SIMPLEFIN, decrypted.connections[1].provider)
    assertEquals("iVBORw0KGgoAAAANSUhEUg==", decrypted.accounts[0].logoBase64)
    assertEquals("iVBORw0KGgoAAAANSUhEUg==", decrypted.connections[0].logoBase64)
    assertEquals(1850000L, decrypted.accounts[1].balanceCents)
  }

  @Test
  fun `encrypted yaml config preserves linkedApps, manual fields, hidden flags, and permanent removals`() {
    val accounts =
      listOf(
        AccountItem(
          id = "man_1",
          institutionId = "custom",
          institutionName = "Local Credit Union",
          accountLabel = "Auto Loan",
          category = AccountCategory.LOANS_MORTGAGE,
          balanceCents = 920000L,
          provider = SyncProvider.MANUAL,
          isHidden = true,
          manualSourceUrl = "https://lcu.example.org/login",
          balanceLocator = "{\"text\":\"Balance\"}",
          paymentDayOfMonth = 15,
        )
      )
    val connections =
      listOf(
        LinkedConnection(
          id = "sf_conn_1",
          provider = SyncProvider.SIMPLEFIN,
          institutionId = "empower",
          institutionName = "Empower",
          credential = "https://u:p@bridge.example/simplefin",
          permanentlyRemovedExternalAccountIds = listOf("removed_org_acc_1"),
        )
      )
    val linkedApps = mapOf("man_1" to "org.example.lcu")

    val encrypted =
      YamlCryptoEngine.encryptYamlConfig(
        accounts = accounts,
        passphrase = "device-sync-pass".toCharArray(),
        connections = connections,
        linkedApps = linkedApps,
      )
    val decrypted =
      YamlCryptoEngine.decryptYamlConfig(encrypted, "device-sync-pass".toCharArray())

    assertTrue(decrypted.hasLinkedAppsSection)
    assertEquals(linkedApps, decrypted.linkedApps)
    val restoredAccount = decrypted.accounts.single()
    assertTrue(restoredAccount.isHidden)
    assertEquals("https://lcu.example.org/login", restoredAccount.manualSourceUrl)
    assertEquals("{\"text\":\"Balance\"}", restoredAccount.balanceLocator)
    assertEquals(15, restoredAccount.paymentDayOfMonth)
    assertEquals(
      listOf("removed_org_acc_1"),
      decrypted.connections.single().permanentlyRemovedExternalAccountIds,
    )
  }

  @Test
  fun `simplefin parser maps institutions and categories`() {
    val sampleJson =
      """
      {
        "errors": [],
        "accounts": [
          {
            "id": "acc_1",
            "name": "401(k) Plan",
            "currency": "USD",
            "balance": "124500.75",
            "org": { "name": "Empower Retirement", "domain": "empower.com" }
          },
          {
            "id": "acc_2",
            "name": "Direct Unsubsidized Loan",
            "currency": "USD",
            "balance": "-14200.50",
            "org": { "name": "Aidvantage" }
          }
        ]
      }
      """.trimIndent()

    val parsed = SimpleFinClient().parseAccountsJson(sampleJson, "sf_test")
    assertEquals(2, parsed.size)
    assertEquals("empower", parsed[0].institutionId)
    assertEquals(AccountCategory.RETIREMENT, parsed[0].category)
    assertEquals(12_450_075L, parsed[0].balanceCents)
    assertTrue(parsed[0].logoUrl?.contains("empower.com") == true)

    assertEquals("aidvantage", parsed[1].institutionId)
    assertEquals(AccountCategory.LOANS_MORTGAGE, parsed[1].category)
    assertEquals(1_420_050L, parsed[1].balanceCents)
    assertTrue(parsed[1].logoUrl?.contains("aidvantage.com") == true)
  }
}
