package com.example

import com.example.data.crypto.YamlCryptoEngine
import com.example.data.model.AccountCategory
import com.example.data.model.AccountItem
import com.example.data.model.LinkedConnection
import com.example.data.model.SyncProvider
import com.example.data.sync.mergeProviderAccounts
import org.junit.Assert.assertEquals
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
      institutionName = "Bank",
      accountLabel = label,
      category = category,
      balanceCents = balance,
      provider = SyncProvider.SIMPLEFIN,
      connectionId = connection,
      externalAccountId = ext,
    )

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
  fun `accounts the user removed are not resurrected`() {
    val existing = listOf(sf("1"))
    val fetched = listOf(sf("1"), sf("2"), sf("3"))

    val result = mergeProviderAccounts(existing, "sf_a", fetched, setOf("2"))

    assertEquals(listOf("sf_1", "sf_3"), result.accounts.map { it.id })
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
        institutionName = "Cash",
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
  fun `excluded account ids survive an encrypted yaml roundtrip`() {
    val conn =
      LinkedConnection(
        id = "sf_a",
        provider = SyncProvider.SIMPLEFIN,
        institutionId = "custom",
        institutionName = "Bank",
        credential = "https://u:p@example.com/simplefin",
        excludedExternalAccountIds = listOf("2", "3"),
      )
    val yaml = YamlCryptoEngine.encodeConfigYaml(listOf(sf("1")), listOf(conn))
    val decoded = YamlCryptoEngine.decodeConfigYaml(yaml)
    assertEquals(listOf("2", "3"), decoded.connections.single().excludedExternalAccountIds)
  }
}
