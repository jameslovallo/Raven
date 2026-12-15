package com.example

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.example.core.OrganizationLogic
import com.example.data.model.AccountCategory
import com.example.data.model.AccountItem
import com.example.data.model.InstitutionDestination
import com.example.data.model.InstitutionItem
import com.example.data.model.LinkedConnection
import com.example.data.model.ReminderFrequency
import com.example.data.model.SyncMetadata
import com.example.data.model.SyncProvider
import com.example.ui.components.InstitutionAccountsCard
import com.example.ui.screens.EditAccountSheet
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.RavenTheme
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AccountCardInteractionTest {
  @get:Rule val composeTestRule = createComposeRule()

  @Test
  fun `institution destinations route logo taps and balance rows edit accounts`() {
    val customAccount =
      AccountItem(
        id = "manual_aid",
        institutionId = "aidvantage",
        accountLabel = "",
        category = AccountCategory.LOANS_MORTGAGE,
        balanceCents = 1234500L,
        provider = SyncProvider.MANUAL,
      )
    val syncedAccount =
      AccountItem(
        id = "plaid_chase",
        institutionId = "chase",
        accountLabel = "Total Checking",
        category = AccountCategory.CHECKING,
        balanceCents = 543210L,
        provider = SyncProvider.PLAID,
      )
    val aidvantage =
      InstitutionItem(
        id = "aidvantage",
        name = "Aidvantage",
        destination = InstitutionDestination.Website("https://myaccount.aidvantage.studentaid.gov/AccountSummary?LandingFrom=CALM"),
      )
    val chase = InstitutionItem(id = "chase", name = "Chase")

    val staleAccount =
      AccountItem(
        id = "stale_experian",
        institutionId = "chase",
        accountLabel = "Freedom",
        category = AccountCategory.CREDIT_CARDS,
        balanceCents = 987600L,
        updatedAtEpochMs = 1L,
        provider = SyncProvider.EXPERIAN,
        reminderAnchorDate = LocalDate.now().minusDays(2).toString(),
        reminderFrequency = ReminderFrequency.MONTHLY,
      )

    var editingInstitutionName: String? = null
    var editingAccount by mutableStateOf<AccountItem?>(null)
    var syncedProvider: SyncProvider? = null

    composeTestRule.setContent {
      RavenTheme {
        Column {
          InstitutionAccountsCard(
            accounts = listOf(customAccount),
            institution = aidvantage,
            onAccountClick = { editingAccount = it },
            onEditInstitution = { editingInstitutionName = it.name },
          )
          InstitutionAccountsCard(
            accounts = listOf(syncedAccount, staleAccount),
            institution = chase,
            onAccountClick = { editingAccount = it },
            onEditInstitution = { editingInstitutionName = it.name },
          )
        }

        editingAccount?.let { selected ->
          EditAccountSheet(
            account = selected,
            institution = if (selected.institutionId == "aidvantage") aidvantage else chase,
            onDismiss = { editingAccount = null },
            onUpdate = { _, _, _, _ -> editingAccount = null },
            onSync = { provider ->
              syncedProvider = provider
              editingAccount = null
            },
          )
        }
      }
    }

    composeTestRule.waitForIdle()

    // Both provider-backed and legacy account rows resolve display data through an institution.
    composeTestRule.onNodeWithText("Aidvantage").assertIsDisplayed()
    composeTestRule.onNodeWithText("Loans").assertIsDisplayed()
    composeTestRule.onNodeWithText("-$12,345.00").assertIsDisplayed()
    composeTestRule.onNodeWithText("Chase").assertIsDisplayed()
    composeTestRule.onNodeWithText("Total Checking").assertIsDisplayed()
    composeTestRule.onNodeWithText("$5,432.10").assertIsDisplayed()
    composeTestRule.onNodeWithText("-$9,876.00?").assertIsDisplayed()

    // Tapping anywhere in an institution's row (logo, title, or header) opens its modal view.
    composeTestRule
      .onNodeWithTag("institution_logo_button_${aidvantage.id}", useUnmergedTree = true)
      .performClick()
    composeTestRule.waitForIdle()
    assertEquals("Aidvantage", editingInstitutionName)

    editingInstitutionName = null
    composeTestRule
      .onNodeWithTag("institution_name_button_${chase.id}", useUnmergedTree = true)
      .performClick()
    composeTestRule.waitForIdle()
    assertEquals("Chase", editingInstitutionName)

    editingInstitutionName = null
    composeTestRule.onNodeWithTag("institution_header_${aidvantage.id}").performClick()
    composeTestRule.waitForIdle()
    assertEquals("Aidvantage", editingInstitutionName)
    assertNull(editingAccount)

    // Tapping account balance row opens EditAccountSheet (rename + recategorize) for custom account
    editingInstitutionName = null
    composeTestRule.onNodeWithTag("account_row_${customAccount.id}").performClick()
    composeTestRule.waitForIdle()
    assertNull(editingInstitutionName)
    assertEquals(customAccount.id, editingAccount?.id)
    composeTestRule.onNodeWithTag("readonly_account_balance").assertIsDisplayed()
    composeTestRule.onNodeWithTag("hide_account_button").assertDoesNotExist()
    composeTestRule.onNodeWithTag("edit_account_primary_title").assertIsDisplayed().performClick()
    composeTestRule.onNodeWithTag("edit_label_input").assertIsDisplayed()
    composeTestRule.onNodeWithTag("edit_category_selector").assertIsDisplayed()
    composeTestRule.onNodeWithTag("reminder_date_button").assertIsDisplayed()
    composeTestRule.onNodeWithText("Updates").assertIsDisplayed()
    composeTestRule.onNodeWithTag("reminder_frequency_selector").assertIsDisplayed()
    composeTestRule.onNodeWithTag("update_account_button").assertTextContains("Save")
    composeTestRule.onNodeWithTag("sync_account_button").assertDoesNotExist()

    // Dismiss sheet and verify synced account balance row also opens EditAccountSheet with Sync button
    editingAccount = null
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("account_row_${syncedAccount.id}").performClick()
    composeTestRule.waitForIdle()
    assertEquals(syncedAccount.id, editingAccount?.id)
    composeTestRule.onNodeWithTag("readonly_account_balance").assertIsDisplayed()
    composeTestRule.onNodeWithTag("edit_account_primary_title").assertIsDisplayed()
    composeTestRule.onNodeWithTag("edit_category_selector").assertIsDisplayed()
    composeTestRule.onNodeWithTag("reminder_date_button").assertIsDisplayed()
    composeTestRule.onNodeWithTag("reminder_frequency_selector").assertIsDisplayed()
    composeTestRule.onNodeWithTag("update_account_button").assertTextContains("Save")
    composeTestRule
      .onNodeWithTag("sync_account_button")
      .assertTextContains("Sync")
      .performClick()
    composeTestRule.waitForIdle()
    assertEquals(SyncProvider.PLAID, syncedProvider)
  }

  @Test
  fun `settings exposes institution editing and account visibility for every account`() {
    val customAccount =
      AccountItem(
        id = "manual_aid",
        institutionId = "aidvantage",
        category = AccountCategory.LOANS_MORTGAGE,
        balanceCents = 150000L,
        provider = SyncProvider.MANUAL,
        reminderAnchorDate = LocalDate.of(2026, 12, 10).toString(),
        reminderFrequency = ReminderFrequency.WEEKLY,
      )
    val syncedAccount =
      AccountItem(
        id = "plaid_chase",
        institutionId = "chase",
        accountLabel = "Checking",
        category = AccountCategory.CHECKING,
        balanceCents = 100000L,
        provider = SyncProvider.PLAID,
        connectionId = "conn_chase",
      )
    val hiddenAccount =
      customAccount.copy(
        id = "manual_hidden",
        accountLabel = "Hidden savings",
        isHidden = true,
      )
    val chaseConn =
      LinkedConnection(
        id = "conn_chase",
        provider = SyncProvider.PLAID,
        institutionId = "chase",
        credential = "tok",
      )

    val accounts = listOf(customAccount, hiddenAccount, syncedAccount)
    val connections = listOf(chaseConn)
    val institutions =
      listOf(
        InstitutionItem(id = "aidvantage", name = "Aidvantage"),
        InstitutionItem(id = "chase", name = "Chase"),
      )
    val orgs = OrganizationLogic.buildSettingsOrganizations(accounts, connections, institutions)
    val customOrg = orgs.first { it.provider == SyncProvider.MANUAL }
    val syncedOrg = orgs.first { it.provider == SyncProvider.PLAID }

    var editedOrganization: String? = null
    var editedAccount: String? = null
    var visibilityChanged: Pair<String, Boolean>? = null
    var openedProviderFlow: SyncProvider? = null

    composeTestRule.setContent {
      RavenTheme {
        SettingsScreen(
          accounts = accounts,
          connections = connections,
          institutions = institutions,
          syncMetadata = SyncMetadata(),
          savedPassphraseHint = "",
          isSyncing = false,
          onEditInstitution = { editedOrganization = it.institutionName },
          onEditAccount = { editedAccount = it.id },
          onSetAccountHidden = { id, hidden -> visibilityChanged = id to hidden },
          onRemoveOrganization = { _, _, _ -> },
          onDismiss = {},
          onSetupSync = {},
          onPickLocalFolder = {},
          onUnlinkLocalFolder = {},
          onConnectDrive = {},
          onDisconnectDrive = {},
          onOpenProviderFlow = { openedProviderFlow = it },
        )
      }
    }

    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithText("Accounts").assertIsDisplayed()
    composeTestRule.onNodeWithText("Institutions").assertDoesNotExist()
    composeTestRule.onNodeWithText("Not connected").assertDoesNotExist()
    composeTestRule.onNodeWithTag("connect_drive_button").assertDoesNotExist()
    composeTestRule.onNodeWithTag("settings_provider_heading_PLAID").assertIsDisplayed()
    composeTestRule.onNodeWithTag("settings_provider_heading_EXPERIAN").assertIsDisplayed()
    composeTestRule.onNodeWithTag("settings_provider_heading_SIMPLEFIN").assertIsDisplayed()
    composeTestRule.onNodeWithTag("settings_provider_heading_CUSTOM").assertIsDisplayed()
    composeTestRule.onNodeWithText("No accounts connected").assertDoesNotExist()
    composeTestRule.onNodeWithText("Loans · Hidden").assertDoesNotExist()
    val plaidHeadingBounds =
      composeTestRule.onNodeWithTag("settings_provider_heading_PLAID").getBoundsInRoot()
    val plaidSyncBounds =
      composeTestRule.onNodeWithTag("settings_provider_sync_PLAID").getBoundsInRoot()
    assertTrue(plaidHeadingBounds.right <= plaidSyncBounds.left)
    composeTestRule
      .onNodeWithTag("settings_provider_sync_PLAID")
      .assertTextContains("Sync")
      .performScrollTo()
      .performClick()
    assertEquals(SyncProvider.PLAID, openedProviderFlow)
    composeTestRule.onNodeWithTag("settings_provider_sync_EXPERIAN").assertDoesNotExist()
    composeTestRule.onNodeWithTag("settings_provider_sync_SIMPLEFIN").assertDoesNotExist()
    composeTestRule
      .onNodeWithTag("settings_provider_get_started_EXPERIAN")
      .assertTextContains("Get started")
      .performScrollTo()
      .performClick()
    assertEquals(SyncProvider.EXPERIAN, openedProviderFlow)
    composeTestRule
      .onNodeWithTag("settings_provider_get_started_SIMPLEFIN")
      .assertTextContains("Get started")
      .performScrollTo()
      .performClick()
    assertEquals(SyncProvider.SIMPLEFIN, openedProviderFlow)
    composeTestRule.onNodeWithTag("choose_folder_button").performScrollTo().assertIsDisplayed()

    // Either institution control opens the institution editor.
    composeTestRule.onNodeWithTag("org_logo_button_${syncedOrg.key}").performScrollTo().performClick()
    composeTestRule.onNodeWithTag("org_name_button_${customOrg.key}").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    assertEquals("Aidvantage", editedOrganization)

    composeTestRule.onNodeWithTag("settings_account_row_${customAccount.id}").performScrollTo().performClick()
    assertEquals(customAccount.id, editedAccount)
    composeTestRule
      .onNodeWithTag("settings_account_visibility_${hiddenAccount.id}")
      .performScrollTo()
      .performClick()
    assertEquals(hiddenAccount.id to false, visibilityChanged)
    composeTestRule.onNodeWithTag("settings_account_row_${hiddenAccount.id}").performScrollTo().assertIsDisplayed()
  }
}
