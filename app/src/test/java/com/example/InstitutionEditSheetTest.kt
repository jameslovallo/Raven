package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextReplacement
import com.example.core.SettingsOrganization
import com.example.data.model.InstitutionDestination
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
  fun `linked institution supports in-place rename, website editing, and unlink`() {
    val organization =
      SettingsOrganization(
        key = "institution:custom-credit-union",
        connectionId = null,
        institutionId = "custom-credit-union",
        institutionName = "Old Credit Union",
        provider = SyncProvider.MANUAL,
        logoBase64 = null,
        logoUrl = null,
        destination = InstitutionDestination.Website("https://old.example.com"),
        accountIds = listOf("acct_1"),
      )
    var savedName: String? = null
    var savedDestination: InstitutionDestination? = null

    composeTestRule.setContent {
      RavenTheme {
        EditInstitutionSheet(
          organization = organization,
          linkedAppName = null,
          onDismiss = {},
          onRenameInstitution = { _, name -> savedName = name },
          onSaveDestination = { _, destination -> savedDestination = destination },
          onLinkApp = {},
        )
      }
    }

    composeTestRule.onNodeWithTag("edit_institution_provider").assertIsDisplayed()
    composeTestRule.onNodeWithTag("edit_institution_linked_status").assertIsDisplayed()
    composeTestRule.onNodeWithText("Linked to old.example.com").assertIsDisplayed()
    composeTestRule.onNodeWithText("Open Website").assertIsDisplayed()
    composeTestRule.onNodeWithText("Unlink").assertIsDisplayed()

    composeTestRule.onNodeWithTag("edit_institution_title").performClick()
    composeTestRule.onNodeWithTag("edit_institution_name_input").performTextReplacement("New Credit Union")
    composeTestRule.onNodeWithTag("edit_institution_name_input").performImeAction()
    composeTestRule.waitForIdle()
    assertEquals("New Credit Union", savedName)

    composeTestRule.onNodeWithTag("edit_institution_linked_status").performClick()
    composeTestRule.waitForIdle()
    composeTestRule
      .onNodeWithTag("edit_institution_website_input")
      .performTextReplacement("new.example.com/login")
    composeTestRule
      .onNodeWithTag("save_institution_website_button")
      .assertIsEnabled()
      .performClick()
    composeTestRule.waitForIdle()
    assertEquals(InstitutionDestination.Website("https://new.example.com/login"), savedDestination)

    composeTestRule.onNodeWithTag("edit_institution_unlink").performClick()
    composeTestRule.waitForIdle()
    assertEquals(InstitutionDestination.None, savedDestination)
  }

  @Test
  fun `unlinked institution offers Link to App and Link to Website`() {
    val organization =
      SettingsOrganization(
        key = "institution:chase",
        connectionId = "plaid_chase",
        institutionId = "chase",
        institutionName = "Chase",
        provider = SyncProvider.PLAID,
        logoBase64 = null,
        logoUrl = null,
        accountIds = listOf("plaid_checking"),
      )
    var linkTapped = false

    composeTestRule.setContent {
      RavenTheme {
        EditInstitutionSheet(
          organization = organization,
          linkedAppName = null,
          onDismiss = {},
          onLinkApp = { linkTapped = true },
        )
      }
    }

    composeTestRule.onNodeWithText("Plaid").assertIsDisplayed()
    composeTestRule.onNodeWithText("Link to App").assertIsDisplayed()
    composeTestRule.onNodeWithText("Link to Website").assertIsDisplayed()
    composeTestRule.onNodeWithTag("edit_institution_link_app").performClick()
    assertEquals(true, linkTapped)
  }
}