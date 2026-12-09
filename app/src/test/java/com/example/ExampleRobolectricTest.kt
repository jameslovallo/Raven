package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.crypto.YamlCryptoEngine
import com.example.data.manual.EXPERIAN_REPORT_URL
import com.example.data.model.AccountCategory
import com.example.data.model.AccountItem
import com.example.data.model.LinkedConnection
import com.example.data.model.InstitutionDestination
import com.example.data.model.InstitutionItem
import com.example.data.model.SyncProvider
import com.example.data.sync.SimpleFinClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
          accountLabel = "Spartan Checking",
          category = AccountCategory.CHECKING,
          balanceCents = 425000L,
          provider = SyncProvider.PLAID,
          connectionId = "plaid_item_1",
          externalAccountId = "ext_1",
        ),
        AccountItem(
          id = "2",
          institutionId = "aidvantage",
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
          credential = "access-production-sample-token",
        ),
        LinkedConnection(
          id = "sf_conn_1",
          provider = SyncProvider.SIMPLEFIN,
          institutionId = null,
          credential = "https://user:pass@beta-bridge.simplefin.org/simplefin",
        ),
      )

    val encrypted =
      YamlCryptoEngine.encryptYamlConfig(
        accounts = accounts,
        passphrase = "raven-secret-pass".toCharArray(),
        connections = connections,
        institutions =
          listOf(
            InstitutionItem(
              id = "msufcu",
              name = "MSU Federal Credit Union",
              logoBase64 = "iVBORw0KGgoAAAANSUhEUg==",
              logoUrl = "https://t2.gstatic.com/faviconV2?client=SOCIAL&type=FAVICON&fallback_opts=TYPE,SIZE,URL&url=https://msufcu.org&size=256",
            ),
            InstitutionItem(
              id = "aidvantage",
              name = "Aidvantage",
              destination = InstitutionDestination.App("org.example.aidvantage"),
            ),
          ),
      )
    assertTrue(encrypted.contains("format: raven-encrypted-yaml-v1"))
    assertTrue(encrypted.contains("cipher: AES-256-GCM"))

    val decrypted =
      YamlCryptoEngine.decryptYamlConfig(encrypted, "raven-secret-pass".toCharArray())
    assertEquals(2, decrypted.accounts.size)
    assertEquals(2, decrypted.connections.size)
    assertEquals(SyncProvider.PLAID, decrypted.connections[0].provider)
    assertEquals(SyncProvider.SIMPLEFIN, decrypted.connections[1].provider)
    assertEquals("iVBORw0KGgoAAAANSUhEUg==", decrypted.institutions.first { it.id == "msufcu" }.logoBase64)
    assertEquals(
      InstitutionDestination.App("org.example.aidvantage"),
      decrypted.institutions.first { it.id == "aidvantage" }.destination,
    )
    assertEquals(1850000L, decrypted.accounts[1].balanceCents)
  }

  @Test
  fun `v1 manual Experian metadata migrates to canonical institution and provider types`() {
    val legacyYaml =
      """
      schema: raven-config-v1
      accounts:
        - id: experian_1
          institutionId: independent_bank
          institutionName: My Independent Card
          accountLabel: Cashback
          category: CREDIT_CARDS
          balanceCents: 320000
          provider: MANUAL
          manualSourceUrl: $EXPERIAN_REPORT_URL
          externalAccountId: legacy_123
      connections: []
      linkedApps:
        experian_1: org.example.bank
      """.trimIndent()

    val migrated = YamlCryptoEngine.decodeConfigYaml(legacyYaml)
    val account = migrated.accounts.single()
    val institution = migrated.institutions.single()

    assertEquals(SyncProvider.EXPERIAN, account.provider)
    assertEquals("independent_bank", account.institutionId)
    assertEquals("My Independent Card", institution.name)
    assertEquals(InstitutionDestination.App("org.example.bank"), institution.destination)
    assertTrue(migrated.wasLegacySchema)
    assertFalse(YamlCryptoEngine.encodeConfigYaml(migrated.accounts, migrated.connections, institutions = migrated.institutions)
      .contains("linkedApps"))
  }

  @Test
  fun `encrypted yaml config preserves institution destination, hidden flags, and permanent removals`() {
    val accounts =
      listOf(
        AccountItem(
          id = "man_1",
          institutionId = "custom",
          accountLabel = "Auto Loan",
          category = AccountCategory.LOANS_MORTGAGE,
          balanceCents = 920000L,
          provider = SyncProvider.MANUAL,
          isHidden = true,
          paymentDayOfMonth = 15,
        )
      )
    val connections =
      listOf(
        LinkedConnection(
          id = "sf_conn_1",
          provider = SyncProvider.SIMPLEFIN,
          institutionId = null,
          credential = "https://u:p@bridge.example/simplefin",
          permanentlyRemovedExternalAccountIds = listOf("removed_org_acc_1"),
        )
      )
    val institutions =
      listOf(
        InstitutionItem(
          id = "custom",
          name = "Local Credit Union",
          destination = InstitutionDestination.Website("https://lcu.example.org/login"),
        )
      )

    val encrypted =
      YamlCryptoEngine.encryptYamlConfig(
        accounts = accounts,
        passphrase = "device-sync-pass".toCharArray(),
        connections = connections,
        institutions = institutions,
      )
    val decrypted =
      YamlCryptoEngine.decryptYamlConfig(encrypted, "device-sync-pass".toCharArray())

    assertEquals(institutions, decrypted.institutions)
    val restoredAccount = decrypted.accounts.single()
    assertTrue(restoredAccount.isHidden)
    assertEquals("custom", restoredAccount.institutionId)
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
    assertEquals("empower", parsed[0].account.institutionId)
    assertEquals(AccountCategory.RETIREMENT, parsed[0].account.category)
    assertEquals(12_450_075L, parsed[0].account.balanceCents)
    assertTrue(parsed[0].institution.logoUrl?.contains("empower.com") == true)

    assertEquals("aidvantage", parsed[1].account.institutionId)
    assertEquals(AccountCategory.LOANS_MORTGAGE, parsed[1].account.category)
    assertEquals(1_420_050L, parsed[1].account.balanceCents)
    assertTrue(parsed[1].institution.logoUrl?.contains("aidvantage.com") == true)
  }
}
