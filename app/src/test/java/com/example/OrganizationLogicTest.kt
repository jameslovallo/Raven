package com.example

import com.example.core.OrganizationLogic
import com.example.data.model.AccountCategory
import com.example.data.model.AccountItem
import com.example.data.model.InstitutionDestination
import com.example.data.model.InstitutionItem
import com.example.data.model.LinkedConnection
import com.example.data.model.SyncProvider
import org.junit.Assert.assertEquals
import org.junit.Test

class OrganizationLogicTest {

  @Test
  fun `renameOrganization changes the shared institution record`() {
    val conn =
      LinkedConnection(
        id = "plaid_1",
        provider = SyncProvider.PLAID,
        institutionId = "chase",
        credential = "token",
      )
    val accounts =
      listOf(
        AccountItem(
          id = "a1",
          institutionId = "chase",
          accountLabel = "Checking",
          category = AccountCategory.CHECKING,
          balanceCents = 1000L,
          provider = SyncProvider.PLAID,
          connectionId = "plaid_1",
        ),
        AccountItem(
          id = "a2",
          institutionId = "chase",
          accountLabel = "Sapphire",
          category = AccountCategory.CREDIT_CARDS,
          balanceCents = 2500L,
          provider = SyncProvider.PLAID,
          connectionId = "plaid_1",
        ),
        AccountItem(
          id = "m1",
          institutionId = "custom",
          category = AccountCategory.SAVINGS,
          balanceCents = 500L,
        ),
      )

    val renamed =
      OrganizationLogic.renameOrganization(
        accounts = accounts,
        connections = listOf(conn),
        institutions = listOf(InstitutionItem("chase", "Chase"), InstitutionItem("custom", "Other Bank")),
        connectionId = "plaid_1",
        institutionId = "chase",
        oldInstitutionName = "Chase",
        newInstitutionName = "JPMorgan Chase",
      )

    assertEquals(listOf("JPMorgan Chase", "Other Bank"), renamed.updatedInstitutions.map { it.name })
    assertEquals(accounts, renamed.updatedAccounts)
    assertEquals(listOf(conn), renamed.updatedConnections)
  }

  @Test
  fun `institution configuration updates shared institution metadata only`() {
    val connection =
      LinkedConnection(
        id = "plaid_1",
        provider = SyncProvider.PLAID,
        institutionId = "chase",
        credential = "token",
      )
    val accounts =
      listOf(
        AccountItem(
          id = "visible",
          institutionId = "chase",
          accountLabel = "Checking",
          category = AccountCategory.CHECKING,
          balanceCents = 100L,
          provider = SyncProvider.PLAID,
          connectionId = "plaid_1",
        ),
        AccountItem(
          id = "hidden",
          institutionId = "chase",
          accountLabel = "Savings",
          category = AccountCategory.SAVINGS,
          balanceCents = 200L,
          provider = SyncProvider.PLAID,
          connectionId = "plaid_1",
          isHidden = true,
        ),
      )
    val institutions = listOf(InstitutionItem("chase", "Chase"))
    val organization = OrganizationLogic.buildSettingsOrganizations(accounts, listOf(connection), institutions).single()

    val updated =
      OrganizationLogic.updateInstitutionConfiguration(
        accounts = accounts,
        connections = listOf(connection),
        institutions = institutions,
        organization = organization,
        newInstitutionName = "My Chase",
        newLogoAssetName = "custom.png",
        updateLogo = true,
        destination = InstitutionDestination.None,
      )

    assertEquals("My Chase", updated.updatedInstitutions.single().name)
    assertEquals("custom.png", updated.updatedInstitutions.single().logoAssetName)
    assertEquals(InstitutionDestination.None, updated.updatedInstitutions.single().destination)
    assertEquals(listOf(false, true), updated.updatedAccounts.map { it.isHidden })
    assertEquals(accounts.map { it.updatedAtEpochMs }, updated.updatedAccounts.map { it.updatedAtEpochMs })
  }

  @Test
  fun `institution settings update its image and website without changing accounts`() {
    val accounts =
      listOf(
        AccountItem(
          id = "custom_checking",
          institutionId = "custom",
          accountLabel = "Checking",
          category = AccountCategory.CHECKING,
          balanceCents = 100L,
        ),
        AccountItem(
          id = "custom_savings",
          institutionId = "custom",
          accountLabel = "Savings",
          category = AccountCategory.SAVINGS,
          balanceCents = 200L,
        ),
      )
    val institutions =
      listOf(
        InstitutionItem(
          "custom",
          "Old Credit Union",
          logoAssetName = "old.png",
          destination = InstitutionDestination.Website("https://old.example.com"),
        )
      )
    val organization = OrganizationLogic.buildSettingsOrganizations(accounts, emptyList(), institutions).single()

    val updated =
      OrganizationLogic.updateInstitutionConfiguration(
        accounts = accounts,
        connections = emptyList(),
        institutions = institutions,
        organization = organization,
        newInstitutionName = "New Credit Union",
        newLogoAssetName = "new.png",
        updateLogo = true,
        destination = InstitutionDestination.Website("https://new.example.com/login"),
      )

    assertEquals("New Credit Union", updated.updatedInstitutions.single().name)
    assertEquals("new.png", updated.updatedInstitutions.single().logoAssetName)
    assertEquals(
      InstitutionDestination.Website("https://new.example.com/login"),
      updated.updatedInstitutions.single().destination,
    )
    assertEquals(accounts, updated.updatedAccounts)
    assertEquals(accounts.map { it.updatedAtEpochMs }, updated.updatedAccounts.map { it.updatedAtEpochMs })
  }

  @Test
  fun `removing one institution preserves its shared SimpleFIN connection`() {
    val conn =
      LinkedConnection(
        id = "sf_1",
        provider = SyncProvider.SIMPLEFIN,
        institutionId = "custom",
        credential = "url",
      )
    val accounts =
      listOf(
        AccountItem(
          id = "a1",
          institutionId = "custom",
          category = AccountCategory.CHECKING,
          balanceCents = 100L,
          provider = SyncProvider.SIMPLEFIN,
          connectionId = "sf_1",
          externalAccountId = "ext_1",
        ),
        AccountItem(
          id = "a2",
          institutionId = "beta",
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
        institutions = listOf(InstitutionItem("custom", "Alpha CU"), InstitutionItem("beta", "Beta Bank")),
        connectionId = "sf_1",
        institutionId = "custom",
        institutionName = "Alpha CU",
      )

    assertEquals(listOf("a2"), removed.remainingAccounts.map { it.id })
    assertEquals(setOf("a1"), removed.removedAccountIds)
    assertEquals(listOf("sf_1"), removed.remainingConnections.map { it.id })
    assertEquals(listOf("ext_1"), removed.remainingConnections.single().permanentlyRemovedExternalAccountIds)
    assertEquals(listOf("beta"), removed.remainingInstitutions.map { it.id })
  }

  @Test
  fun `buildSettingsOrganizations tracks latest timestamp and formats M-d label`() {
    val conn =
      LinkedConnection(
        id = "plaid_1",
        provider = SyncProvider.PLAID,
        institutionId = "chase",
        credential = "tok",
        lastSyncedEpochMs = 1_765_300_000_000L,
      )
    val accounts =
      listOf(
        AccountItem(
          id = "a1",
          institutionId = "chase",
          category = AccountCategory.CHECKING,
          balanceCents = 100L,
          provider = SyncProvider.PLAID,
          connectionId = "plaid_1",
          updatedAtEpochMs = 1_765_200_000_000L,
        )
      )
    val org =
      OrganizationLogic.buildSettingsOrganizations(
        accounts = accounts,
        connections = listOf(conn),
        institutions = listOf(InstitutionItem("chase", "Chase")),
      ).single()

    assertEquals(1_765_300_000_000L, org.lastUpdatedEpochMs)
    val formatted = OrganizationLogic.formatOrganizationUpdatedDate(org.lastUpdatedEpochMs)
    assertEquals(true, formatted != null && formatted.contains("/"))
  }
}
