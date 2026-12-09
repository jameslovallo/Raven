package com.example

import com.example.core.AccountEditLogic
import com.example.data.crypto.YamlCryptoEngine
import com.example.data.manual.EXPERIAN_CONNECTION_ID
import com.example.data.manual.ExperianAccountDraft
import com.example.data.model.AccountCategory
import com.example.data.model.AccountItem
import com.example.data.model.InstitutionItem
import com.example.data.model.InstitutionCatalog
import com.example.data.model.LinkedConnection
import com.example.data.model.ProviderAccountRecord
import com.example.data.model.ReminderFrequency
import com.example.data.model.SyncProvider
import com.example.data.model.customInstitutionId
import com.example.data.model.computeTotalAssetsCents
import com.example.data.model.computeTotalDebtsCents
import com.example.data.model.groupAccountsByCategory
import com.example.data.model.visibleOnly
import com.example.data.sync.mergeProviderAccounts as mergeProviderRecords
import com.example.ui.components.NO_LINKED_APP
import com.example.ui.components.migrateInstitutionLinksToAccounts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AccountMergeTest {

  private fun sf(
    ext: String,
    balance: Long = 100,
    label: String = "Account $ext",
    category: AccountCategory = AccountCategory.CHECKING,
    connection: String = "sf_a",
  ) =
    AccountItem(
      id = "sf_$ext",
      institutionId = "custom",
      accountLabel = label,
      category = category,
      balanceCents = balance,
      provider = SyncProvider.SIMPLEFIN,
      connectionId = connection,
      externalAccountId = ext,
    )

  private fun mergeProviderAccounts(
    existingAccounts: List<AccountItem>,
    connectionId: String,
    fetchedAccounts: List<AccountItem>,
    excludedExternalAccountIds: Set<String> = emptySet(),
    permanentlyRemovedExternalAccountIds: Set<String> = emptySet(),
    existingInstitutions: List<InstitutionItem> = listOf(InstitutionItem("custom", "Bank")),
  ) =
    mergeProviderRecords(
      existingAccounts = existingAccounts,
      existingInstitutions = existingInstitutions,
      connectionId = connectionId,
      fetchedRecords =
        fetchedAccounts.map { account ->
          ProviderAccountRecord(
            account,
            InstitutionItem(account.institutionId, institutionDisplayName(account.institutionId)),
          )
        },
      excludedExternalAccountIds = excludedExternalAccountIds,
      permanentlyRemovedExternalAccountIds = permanentlyRemovedExternalAccountIds,
    )

  private fun institutionDisplayName(id: String): String =
    InstitutionCatalog.findById(id)?.name
      ?: id.removePrefix("custom-").split('-', '_').joinToString(" ") { word ->
        word.replaceFirstChar { it.uppercase() }
      }

  @Test
  fun `new accounts from SimpleFIN are added and existing ones updated without duplicates`() {
    val existing = listOf(sf("1", balance = 100, label = "My checking", category = AccountCategory.SAVINGS))
    val fetched = listOf(sf("1", balance = 250, label = "Checking"), sf("2", balance = 900))

    val result = mergeProviderAccounts(existing, "sf_a", fetched)

    assertEquals(listOf("sf_1", "sf_2"), result.accounts.map { it.id })
    assertEquals(listOf("sf_2"), result.addedAccounts.map { it.id })
    val updated = result.accounts.first { it.id == "sf_1" }
    assertEquals(250, updated.balanceCents)
    assertEquals("My checking", updated.accountLabel)
    assertEquals(AccountCategory.SAVINGS, updated.category)
  }

  @Test
  fun `refreshing twice does not duplicate accounts`() {
    val fetched = listOf(sf("1"), sf("2"))
    val first = mergeProviderAccounts(emptyList(), "sf_a", fetched)
    val second = mergeProviderAccounts(first.accounts, "sf_a", fetched)
    assertEquals(2, second.accounts.size)
    assertTrue(second.addedAccounts.isEmpty())
  }

  @Test
  fun `legacy removed accounts come back hidden instead of visible`() {
    val existing = listOf(sf("1"))
    val fetched = listOf(sf("1"), sf("2"), sf("3"))

    val result = mergeProviderAccounts(existing, "sf_a", fetched, setOf("2"))

    assertEquals(listOf("sf_1", "sf_2", "sf_3"), result.accounts.map { it.id })
    assertEquals(listOf(false, true, false), result.accounts.map { it.isHidden })
  }

  @Test
  fun `hidden accounts keep syncing and stay hidden`() {
    val existing = listOf(sf("1", balance = 100).copy(isHidden = true))
    val result = mergeProviderAccounts(existing, "sf_a", listOf(sf("1", balance = 777)))

    val account = result.accounts.single()
    assertEquals(777, account.balanceCents)
    assertTrue(account.isHidden)
    assertTrue(result.addedAccounts.isEmpty())
  }

  @Test
  fun `custom institution title and image survive refresh and apply to new accounts`() {
    val creditUnionId = customInstitutionId("Credit Union")
    val existing =
      listOf(
        sf("1").copy(
          institutionId = "custom",
        )
      )
    val fetched =
      listOf(
        sf("1", balance = 300).copy(institutionId = creditUnionId),
        sf("2").copy(institutionId = creditUnionId),
      )

    val result =
      mergeProviderAccounts(
        existing,
        "sf_a",
        fetched,
        existingInstitutions = listOf(InstitutionItem("custom", "My Credit Union", logoAssetName = "custom-logo.png")),
      )

    assertEquals("custom", result.accounts[0].institutionId)
    assertEquals("custom", result.accounts[1].institutionId)
    assertEquals("My Credit Union", result.institutions.single().name)
    assertEquals("custom-logo.png", result.institutions.single().logoAssetName)
  }

  @Test
  fun `new plaid accounts inherit saved institution title and image`() {
    val fresh =
      AccountItem(
        id = "new_account",
        institutionId = "chase",
        accountLabel = "New Checking",
        category = AccountCategory.CHECKING,
        balanceCents = 100L,
        provider = SyncProvider.PLAID,
        connectionId = "plaid_1",
        externalAccountId = "new_ext",
      )

    val result =
      mergeProviderAccounts(
        existingAccounts = emptyList(),
        connectionId = "plaid_1",
        fetchedAccounts = listOf(fresh),
        existingInstitutions = listOf(InstitutionItem("chase", "My Chase", logoAssetName = "chase-custom.png")),
      )

    assertEquals("My Chase", result.institutions.single().name)
    assertEquals("chase-custom.png", result.institutions.single().logoAssetName)
  }

  @Test
  fun `new SimpleFIN accounts inherit only their own custom institution settings`() {
    val bankAId = customInstitutionId("Bank A")
    val bankBId = customInstitutionId("Bank B")
    val existing =
      listOf(
        sf("old_a").copy(
          institutionId = bankAId,
        )
      )
    val fetched =
      listOf(
        sf("new_a").copy(institutionId = bankAId),
        sf("new_b").copy(institutionId = bankBId),
      )

    val result =
      mergeProviderAccounts(
        existing,
        "sf_a",
        fetched,
        existingInstitutions = listOf(InstitutionItem(bankAId, "My Bank A", logoAssetName = "bank-a.png")),
      )
    assertEquals(bankAId, result.accounts.single { it.externalAccountId == "new_a" }.institutionId)
    assertEquals(bankBId, result.accounts.single { it.externalAccountId == "new_b" }.institutionId)
    assertEquals("My Bank A", result.institutions.first { it.id == bankAId }.name)
    assertEquals("bank-a.png", result.institutions.first { it.id == bankAId }.logoAssetName)
    assertEquals("Bank B", result.institutions.first { it.id == bankBId }.name)
    assertNull(result.institutions.first { it.id == bankBId }.logoAssetName)
  }

  @Test
  fun `hidden accounts are excluded from the overview and totals`() {
    val accounts =
      listOf(
        sf("1", balance = 1000),
        sf("2", balance = 5000).copy(isHidden = true),
        sf("3", balance = 300, category = AccountCategory.CREDIT_CARDS),
      )
    val visible = accounts.visibleOnly()

    assertEquals(listOf("sf_1", "sf_3"), visible.map { it.id })
    assertEquals(1000, computeTotalAssetsCents(visible))
    assertEquals(300, computeTotalDebtsCents(visible))
    assertEquals(
      listOf(AccountCategory.CHECKING, AccountCategory.CREDIT_CARDS),
      groupAccountsByCategory(visible).map { it.category },
    )
  }

  @Test
  fun `institution app links migrate to every account of that institution`() {
    val accounts =
      listOf(
        sf("1").copy(institutionId = "chase"),
        sf("2").copy(institutionId = "chase"),
        sf("3").copy(institutionId = "fidelity"),
        sf("4").copy(institutionId = "empower"),
      )
    val legacy = mapOf("chase" to "com.chase.sig.android", "fidelity" to NO_LINKED_APP, "gone" to "x.y")

    val migrated = migrateInstitutionLinksToAccounts(legacy, accounts)

    assertEquals(
      mapOf(
        "sf_1" to "com.chase.sig.android",
        "sf_2" to "com.chase.sig.android",
        "sf_3" to NO_LINKED_APP,
      ),
      migrated,
    )
  }

  @Test
  fun `accounts missing from the provider response are kept untouched`() {
    val existing = listOf(sf("1", balance = 100), sf("2", balance = 200))
    val result = mergeProviderAccounts(existing, "sf_a", listOf(sf("1", balance = 150)))

    assertEquals(listOf("sf_1", "sf_2"), result.accounts.map { it.id })
    assertEquals(150, result.accounts[0].balanceCents)
    assertEquals(200, result.accounts[1].balanceCents)
  }

  @Test
  fun `other connections and manual accounts are untouched`() {
    val manual =
      AccountItem(
        id = "m1",
        institutionId = "custom",
        category = AccountCategory.CHECKING,
        balanceCents = 5,
      )
    val other = sf("9", connection = "sf_b")
    val result = mergeProviderAccounts(listOf(manual, other), "sf_a", listOf(sf("1")))

    assertEquals(listOf("m1", "sf_9", "sf_1"), result.accounts.map { it.id })
  }

  @Test
  fun `re-claimed token adopts the same provider account instead of duplicating it`() {
    val existing = listOf(sf("1", connection = "sf_old"))
    val result = mergeProviderAccounts(existing, "sf_new", listOf(sf("1", balance = 300, connection = "sf_new")))

    assertEquals(1, result.accounts.size)
    assertEquals("sf_new", result.accounts[0].connectionId)
    assertEquals(300, result.accounts[0].balanceCents)
    assertTrue(result.addedAccounts.isEmpty())
  }

  @Test
  fun `hidden flag and legacy excluded ids survive an encrypted yaml roundtrip`() {
    val conn =
      LinkedConnection(
        id = "sf_a",
        provider = SyncProvider.SIMPLEFIN,
        institutionId = "custom",
        credential = "https://u:p@example.com/simplefin",
        excludedExternalAccountIds = listOf("9"),
      )
    val yaml =
      YamlCryptoEngine.encodeConfigYaml(
        listOf(sf("1").copy(isHidden = true), sf("2")),
        listOf(conn),
      )
    val decoded = YamlCryptoEngine.decodeConfigYaml(yaml)
    assertEquals(listOf(true, false), decoded.accounts.map { it.isHidden })
    assertEquals(listOf("9"), decoded.connections.single().excludedExternalAccountIds)
  }

  @Test
  fun `old yaml without isHidden loads as visible`() {
    val yaml = YamlCryptoEngine.encodeConfigYaml(listOf(sf("1")), emptyList()).replace(Regex("\\n\\s*isHidden: false"), "")
    assertEquals(false, YamlCryptoEngine.decodeConfigYaml(yaml).accounts.single().isHidden)
  }

  @Test
  fun `excluded account ids survive an encrypted yaml roundtrip`() {
    val conn =
      LinkedConnection(
        id = "sf_a",
        provider = SyncProvider.SIMPLEFIN,
        institutionId = "custom",
        credential = "https://u:p@example.com/simplefin",
        excludedExternalAccountIds = listOf("2", "3"),
      )
    val yaml = YamlCryptoEngine.encodeConfigYaml(listOf(sf("1")), listOf(conn))
    val decoded = YamlCryptoEngine.decodeConfigYaml(yaml)
    assertEquals(listOf("2", "3"), decoded.connections.single().excludedExternalAccountIds)
  }

  @Test
  fun `permanently removed external accounts are not re-added on sync`() {
    val existing = listOf(sf("1", balance = 100))
    val fetched = listOf(sf("1", balance = 150), sf("removed_org_acc", balance = 500))

    val result =
      mergeProviderAccounts(
        existingAccounts = existing,
        connectionId = "sf_a",
        fetchedAccounts = fetched,
        permanentlyRemovedExternalAccountIds = setOf("removed_org_acc"),
      )

    assertEquals(listOf("sf_1"), result.accounts.map { it.id })
    assertEquals(150, result.accounts.single().balanceCents)
    assertTrue(result.addedAccounts.isEmpty())
  }

  @Test
  fun `custom institution display name is preserved across live sync refreshes`() {
    val existing = listOf(sf("1", balance = 100))
    val fetched = listOf(sf("1", balance = 420))

    val result =
      mergeProviderAccounts(
        existing,
        "sf_a",
        fetched,
        existingInstitutions = listOf(InstitutionItem("custom", "My Custom Bank")),
      )

    assertEquals("My Custom Bank", result.institutions.single().name)
    assertEquals(420, result.accounts.single().balanceCents)
  }

  @Test
  fun `experian batch merge updates matching existing and legacy accounts while adding new ones`() {
    val legacyExperian =
      AccountItem(
        id = "legacy_exp_1",
        institutionId = customInstitutionId("Independent Bank"),
        accountLabel = "Personal Cashback",
        category = AccountCategory.CREDIT_CARDS,
        balanceCents = 50_00L,
        provider = SyncProvider.EXPERIAN,
        reminderAnchorDate = "2026-12-20",
        reminderFrequency = ReminderFrequency.MONTHLY,
        isHidden = true,
      )
    val unrelatedManual =
      AccountItem(
        id = "cash_manual",
        institutionId = "custom",
        category = AccountCategory.CHECKING,
        balanceCents = 250_00L,
        provider = SyncProvider.MANUAL,
      )

    val imported =
      listOf(
        AccountEditLogic.createExperianAccount(
          draft =
            ExperianAccountDraft(
              institutionName = "Independent Bank",
              category = AccountCategory.CREDIT_CARDS,
              balanceCents = 114_00L,
              sourceReportedAtEpochMs = 1_793_404_800_000L,
              accountLabel = "Credit Card",
              externalAccountId = "experian:cc:independentbank",
            ),
          id = "new_id_should_not_replace_legacy",
        ),
        AccountEditLogic.createExperianAccount(
          draft =
            ExperianAccountDraft(
              institutionName = "US BANK/ACG AAA",
              category = AccountCategory.CREDIT_CARDS,
              balanceCents = 506_000L,
              sourceReportedAtEpochMs = 1_795_046_400_000L,
              accountLabel = "Credit Card",
              externalAccountId = "experian:cc:aaausbank",
            ),
          id = "exp_aaa",
        ),
      )

    val firstMerge =
      mergeProviderRecords(
        existingAccounts = listOf(legacyExperian, unrelatedManual),
        existingInstitutions =
          listOf(
            InstitutionItem(customInstitutionId("Independent Bank"), "My Independent Card"),
            InstitutionItem("custom", "Cash Envelope"),
          ),
        connectionId = EXPERIAN_CONNECTION_ID,
        fetchedRecords = imported,
      )

    assertEquals(3, firstMerge.accounts.size)
    assertEquals(listOf("exp_aaa"), firstMerge.addedAccounts.map { it.id })

    val updatedLegacy = firstMerge.accounts.single { it.id == "legacy_exp_1" }
    assertEquals(114_00L, updatedLegacy.balanceCents)
    assertEquals(customInstitutionId("Independent Bank"), updatedLegacy.institutionId)
    assertEquals("Personal Cashback", updatedLegacy.accountLabel)
    assertTrue(updatedLegacy.isHidden)
    assertEquals("2026-12-20", updatedLegacy.reminderAnchorDate)
    assertEquals("experian:cc:independentbank", updatedLegacy.externalAccountId)

    val addedAaa = firstMerge.accounts.single { it.id == "exp_aaa" }
    assertEquals("AAA Daily Advantage (U.S. Bank)", firstMerge.institutions.first { it.id == addedAaa.institutionId }.name)
    assertEquals("Credit Card", addedAaa.accountLabel)
    assertEquals("2026-11-19", addedAaa.reminderAnchorDate)
    assertEquals(ReminderFrequency.MONTHLY, addedAaa.reminderFrequency)
    assertEquals(19, addedAaa.paymentDayOfMonth)

    val secondMerge =
      mergeProviderRecords(
        existingAccounts = firstMerge.accounts,
        existingInstitutions = firstMerge.institutions,
        connectionId = EXPERIAN_CONNECTION_ID,
        fetchedRecords = listOf(imported[1].copy(account = imported[1].account.copy(balanceCents = 420_000L))),
      )
    assertEquals(3, secondMerge.accounts.size)
    assertTrue(secondMerge.addedAccounts.isEmpty())
    assertEquals(420_000L, secondMerge.accounts.single { it.id == "exp_aaa" }.balanceCents)
    assertEquals(250_00L, secondMerge.accounts.single { it.id == "cash_manual" }.balanceCents)
  }
}
