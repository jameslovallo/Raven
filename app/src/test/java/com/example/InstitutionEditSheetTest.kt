package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import com.example.core.SettingsOrganization
import com.example.data.model.AccountCategory
import com.example.data.model.AccountItem
import com.example.data.model.SyncProvider
import com.example.ui.screens.EditInstitutionSheet
import com.example.ui.theme.RavenTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class InstitutionEditSheetTest {
  @get:Rule val composeTestRule = createComposeRule()

  @Test
  fun `custom institution edits name and website from its institution sheet`() {
    val account =
      AccountItem(
        id = "custom_checking",
        institutionId = "custom-credit-union",
        institutionName = "Old Credit Union",
        accountLabel = "Checking",
        category = AccountCategory.CHECKING,
        balanceCents = 100L,
        manualSourceUrl = "https://old.example.com",
      )
    val organization =
      SettingsOrganization(
        key = "manual:custom-credit-union:old-credit-union",
        connectionId = null,
        institutionId = account.institutionId,
        institutionName = account.institutionName,
        provider = SyncProvider.MANUAL,
        logoBase64 = null,
        logoUrl = null,
        accountIds = listOf(account.id),
      )
    var savedName: String? = null
    var savedWebsite: String? = null
    var updateWebsite = false

    composeTestRule.setContent {
      RavenTheme {
        EditInstitutionSheet(
          organization = organization,
          accounts = listOf(account),
          linkedAppName = null,
          onDismiss = {},
          onUpdate = { _, name, _, _, website, update ->
            savedName = name
            savedWebsite = website
            updateWebsite = update
          },
          onLinkApp = {},
        )
      }
    }

    composeTestRule.onNodeWithTag("edit_institution_provider").assertIsDisplayed()
    composeTestRule.onNodeWithTag("edit_institution_website_input").assertIsDisplayed()
    composeTestRule.onNodeWithTag("edit_institution_name_input").performTextReplacement("New Credit Union")
    composeTestRule
      .onNodeWithTag("edit_institution_website_input")
      .performTextReplacement("new.example.com/login")
    composeTestRule.onNodeWithTag("edit_institution_update").performClick()

    assertEquals("New Credit Union", savedName)
    assertEquals("https://new.example.com/login", savedWebsite)
    assertEquals(true, updateWebsite)
  }

  @Test
  fun `synced institution offers app linking and identifies its provider`() {
    val account =
      AccountItem(
        id = "plaid_checking",
        institutionId = "chase",
        institutionName = "Chase",
        accountLabel = "Checking",
        category = AccountCategory.CHECKING,
        balanceCents = 100L,
        provider = SyncProvider.PLAID,
        connectionId = "plaid_chase",
      )
    val organization =
      SettingsOrganization(
        key = "conn:plaid_chase",
        connectionId = "plaid_chase",
        institutionId = "chase",
        institutionName = "Chase",
        provider = SyncProvider.PLAID,
        logoBase64 = null,
        logoUrl = null,
        accountIds = listOf(account.id),
      )
    var linkTapped = false

    composeTestRule.setContent {
      RavenTheme {
        EditInstitutionSheet(
          organization = organization,
          accounts = listOf(account),
          linkedAppName = null,
          onDismiss = {},
          onUpdate = { _, _, _, _, _, _ -> },
          onLinkApp = { linkTapped = true },
        )
      }
    }

    composeTestRule.onNodeWithText("Plaid").assertIsDisplayed()
    composeTestRule.onNodeWithTag("edit_institution_link_app").performClick()
    assertEquals(true, linkTapped)
    composeTestRule.onNodeWithText("Link to an app").assertIsDisplayed()
  }
}