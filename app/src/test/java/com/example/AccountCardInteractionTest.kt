package com.example

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import com.example.core.OrganizationLogic
import com.example.data.model.AccountCategory
import com.example.data.model.AccountItem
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
  fun `custom and synced account cards route header tap to primary action and balance row tap to edit sheet`() {
    val customAccount =
      AccountItem(
        id = "manual_aid",
        institutionId = "aidvantage",
        institutionName = "Aidvantage",
        accountLabel = "",
        category = AccountCategory.LOANS_MORTGAGE,
        balanceCents = 1234500L,
        provider = SyncProvider.MANUAL,
        manualSourceUrl = "https://myaccount.aidvantage.studentaid.gov/AccountSummary?LandingFrom=CALM",
      )
    val syncedAccount =
      AccountItem(
        id = "plaid_chase",
        institutionId = "chase",
        institutionName = "Chase",
        accountLabel = "Total Checking",
        category = AccountCategory.CHECKING,
        balanceCents = 543210L,
        provider = SyncProvider.PLAID,
      )

    var openedManualBrowserId: String? = null
    var openedAppInstitution: String? = null
    var editingAccount by mutableStateOf<AccountItem?>(null)

    composeTestRule.setContent {
      RavenTheme {
        Column {
          InstitutionAccountsCard(
            accounts = listOf(customAccount),
            linkedApps = emptyMap(),
            onAccountClick = { editingAccount = it },
            onHandleInstitutionClick = { _, name, _, _ -> openedAppInstitution = name },
            onOpenManualBrowser = { openedManualBrowserId = it },
            onOpenAppPicker = { _, _, _ -> },
          )
          InstitutionAccountsCard(
            accounts = listOf(syncedAccount),
            linkedApps = emptyMap(),
            onAccountClick = { editingAccount = it },
            onHandleInstitutionClick = { _, name, _, _ -> openedAppInstitution = name },
            onOpenManualBrowser = { openedManualBrowserId = it },
            onOpenAppPicker = { _, _, _ -> },
          )
        }

        editingAccount?.let { selected ->
          EditAccountSheet(
            account = selected,
            onDismiss = { editingAccount = null },
            onUpdate = { _, _, _, _, _ -> editingAccount = null },
            onHide = { editingAccount = null },
          )
        }
      }
    }

    composeTestRule.waitForIdle()

    // Same visual elements for both custom and synced accounts
    composeTestRule.onNodeWithText("Aidvantage").assertIsDisplayed()
    composeTestRule.onNodeWithText("Loans").assertIsDisplayed()
    composeTestRule.onNodeWithText("-$12,345.00").assertIsDisplayed()
    composeTestRule.onNodeWithText("Chase").assertIsDisplayed()
    composeTestRule.onNodeWithText("Total Checking").assertIsDisplayed()
    composeTestRule.onNodeWithText("$5,432.10").assertIsDisplayed()

    // Tapping institution header opens primary action (webview for custom, assigned app for synced)
    composeTestRule.onNodeWithTag("institution_header_${customAccount.id}").performClick()
    composeTestRule.waitForIdle()
    assertEquals(customAccount.id, openedManualBrowserId)
    assertNull(editingAccount)

    composeTestRule.onNodeWithTag("institution_header_${syncedAccount.id}").performClick()
    composeTestRule.waitForIdle()
    assertEquals("Chase", openedAppInstitution)
    assertNull(editingAccount)

    // Tapping account balance row opens EditAccountSheet (rename + recategorize) for custom account
    openedManualBrowserId = null
    composeTestRule.onNodeWithTag("account_row_${customAccount.id}").performClick()
    composeTestRule.waitForIdle()
    assertNull(openedManualBrowserId)
    assertEquals(customAccount.id, editingAccount?.id)
    composeTestRule.onNodeWithTag("edit_label_input").assertIsDisplayed()
    composeTestRule.onNodeWithTag("edit_category_selector").assertIsDisplayed()

    // Dismiss sheet and verify synced account balance row also opens EditAccountSheet
    editingAccount = null
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("account_row_${syncedAccount.id}").performClick()
    composeTestRule.waitForIdle()
    assertEquals(syncedAccount.id, editingAccount?.id)
    composeTestRule.onNodeWithTag("edit_label_input").assertIsDisplayed()
    composeTestRule.onNodeWithTag("edit_category_selector").assertIsDisplayed()
  }

  @Test
  fun `tapping custom account in settings opens initial setup modal with customizable options`() {
    val customAccount =
      AccountItem(
        id = "manual_aid",
        institutionId = "aidvantage",
        institutionName = "Aidvantage",
        category = AccountCategory.LOANS_MORTGAGE,
        balanceCents = 150000L,
        provider = SyncProvider.MANUAL,
        manualSourceUrl = "https://myaccount.aidvantage.studentaid.gov/AccountSummary?LandingFrom=CALM",
        reminderAnchorDate = LocalDate.of(2026, 12, 10).toString(),
        reminderFrequency = ReminderFrequency.WEEKLY,
      )
    val syncedAccount =
      AccountItem(
        id = "plaid_chase",
        institutionId = "chase",
        institutionName = "Chase",
        accountLabel = "Checking",
        category = AccountCategory.CHECKING,
        balanceCents = 100000L,
        provider = SyncProvider.PLAID,
        connectionId = "conn_chase",
      )
    val chaseConn =
      LinkedConnection(
        id = "conn_chase",
        provider = SyncProvider.PLAID,
        institutionId = "chase",
        institutionName = "Chase",
        credential = "tok",
      )

    val accounts = listOf(customAccount, syncedAccount)
    val connections = listOf(chaseConn)
    val orgs = OrganizationLogic.buildSettingsOrganizations(accounts, connections)
    val customOrg = orgs.first { it.provider == SyncProvider.MANUAL }
    val syncedOrg = orgs.first { it.provider == SyncProvider.PLAID }

    var savedTitle: String? = null
    var savedWebsite: String? = null
    var pickedAppInstitution: String? = null

    composeTestRule.setContent {
      RavenTheme {
        SettingsScreen(
          accounts = accounts,
          connections = connections,
          syncMetadata = SyncMetadata(),
          savedPassphraseHint = "",
          isSyncing = false,
          linkedApps = emptyMap(),
          onChooseLinkedApp = { _, title -> pickedAppInstitution = title },
          onRenameOrganization = { _, _, _, _ -> },
          onRemoveOrganization = { _, _, _ -> },
          onDismiss = {},
          onSetupSync = {},
          onPickLocalFolder = {},
          onUnlinkLocalFolder = {},
          onConnectDrive = {},
          onDisconnectDrive = {},
          onCustomizeManualAccount = { _, _, title, _, _, _, url, _, _, _ ->
            savedTitle = title
            savedWebsite = url
          },
        )
      }
    }

    composeTestRule.waitForIdle()

    // Synced org keeps logo -> app picker & text -> rename dialog
    composeTestRule.onNodeWithTag("org_logo_button_${syncedOrg.key}").performClick()
    composeTestRule.waitForIdle()
    assertEquals("Chase", pickedAppInstitution)

    // Custom org opens initial setup modal with all pre-filled fields
    composeTestRule.onNodeWithTag("org_name_button_${customOrg.key}").performClick()
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("manual_title_input").performScrollTo().assertTextContains("Aidvantage")
    composeTestRule.onNodeWithTag("manual_website_input").performScrollTo().assertTextContains("aidvantage", substring = true)
    composeTestRule.onNodeWithTag("manual_category_selector").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("reminder_date_button").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("reminder_frequency_selector").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("upload_image_button").performScrollTo().assertIsDisplayed()

    composeTestRule.onNodeWithTag("manual_title_input").performScrollTo().performTextReplacement("Aidvantage Loan")
    composeTestRule.onNodeWithTag("manual_save_button").performScrollTo().performClick()
    composeTestRule.waitForIdle()

    assertEquals("Aidvantage Loan", savedTitle)
    assertEquals(customAccount.manualSourceUrl, savedWebsite)
  }
}
