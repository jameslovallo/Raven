package com.example

import com.example.core.AccountEditLogic
import com.example.core.OrganizationLogic
import com.example.data.model.AccountCategory
import com.example.data.model.AccountItem
import com.example.data.model.LinkedConnection
import com.example.data.model.SyncProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class OrganizationLogicTest {

  @Test
  fun `renameOrganization updates all matching sub-accounts and connection`() {
    val conn =
      LinkedConnection(
        id = "plaid_1",
        provider = SyncProvider.PLAID,
        institutionId = "chase",
        institutionName = "Chase",
        credential = "token",
      )
    val accounts =
      listOf(
        AccountItem(
          id = "a1",
          institutionId = "chase",
          institutionName = "Chase",
          accountLabel = "Checking",
          category = AccountCategory.CHECKING,
          balanceCents = 1000L,
          provider = SyncProvider.PLAID,
          connectionId = "plaid_1",
        ),
        AccountItem(
          id = "a2",
          institutionId = "chase",
          institutionName = "Chase",
          accountLabel = "Sapphire",
          category = AccountCategory.CREDIT_CARDS,
          balanceCents = 2500L,
          provider = SyncProvider.PLAID,
          connectionId = "plaid_1",
        ),
        AccountItem(
          id = "m1",
          institutionId = "custom",
          institutionName = "Other Bank",
          category = AccountCategory.SAVINGS,
          balanceCents = 500L,
        ),
      )

    val renamed =
      OrganizationLogic.renameOrganization(
        accounts = accounts,
        connections = listOf(conn),
        connectionId = "plaid_1",
        institutionId = "chase",
        oldInstitutionName = "Chase",
        newInstitutionName = "JPMorgan Chase",
      )

    assertEquals("JPMorgan Chase", renamed.updatedAccounts[0].institutionName)
    assertEquals("JPMorgan Chase", renamed.updatedAccounts[1].institutionName)
    assertEquals("Other Bank", renamed.updatedAccounts[2].institutionName)
    assertEquals("JPMorgan Chase", renamed.updatedConnections.single().institutionName)
  }

  @Test
  fun `removeOrganization removes matching accounts and connection`() {
    val conn =
      LinkedConnection(
        id = "sf_1",
        provider = SyncProvider.SIMPLEFIN,
        institutionId = "custom",
        institutionName = "Alpha CU",
        credential = "url",
      )
    val accounts =
      listOf(
        AccountItem(
          id = "a1",
          institutionId = "custom",
          institutionName = "Alpha CU",
          category = AccountCategory.CHECKING,
          balanceCents = 100L,
          provider = SyncProvider.SIMPLEFIN,
          connectionId = "sf_1",
          externalAccountId = "ext_1",
        ),
        AccountItem(
          id = "a2",
          institutionId = "custom",
          institutionName = "Beta Bank",
          category = AccountCategory.SAVINGS,
          balanceCents = 200L,
          provider = SyncProvider.SIMPLEFIN,
          connectionId = "sf_1",
          externalAccountId = "ext_2",
        ),
      )

    val removed =
      OrganizationLogic.removeOrganization(
        accounts = accounts,
        connections = listOf(conn),
        connectionId = "sf_1",
        institutionId = "custom",
        institutionName = "Alpha CU",
      )

    assertEquals(listOf("a2"), removed.remainingAccounts.map { it.id })
    assertEquals(setOf("a1"), removed.removedAccountIds)
    assertEquals(listOf("ext_1"), removed.remainingConnections.single().permanentlyRemovedExternalAccountIds)
  }

  @Test
  fun `parseDollarsToCents validates non-negative amounts`() {
    assertEquals(12345L, AccountEditLogic.parseDollarsToCents("123.45"))
    assertEquals(0L, AccountEditLogic.parseDollarsToCents("0"))
    assertNull(AccountEditLogic.parseDollarsToCents("-5.00"))
    assertNull(AccountEditLogic.parseDollarsToCents(""))
  }
}
