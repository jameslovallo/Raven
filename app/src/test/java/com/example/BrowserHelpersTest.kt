package com.example

import android.content.Context
import android.util.Base64
import android.webkit.WebView
import android.widget.FrameLayout
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.example.data.model.AccountCategory
import com.example.data.model.AccountItem
import com.example.data.model.ReminderFrequency
import com.example.data.model.SyncProvider
import com.example.data.model.institutionIconUrl
import com.example.ui.browser.ExperianImportScreen
import com.example.ui.browser.ManualBrowserScreen
import com.example.ui.browser.SecureWebViewClient
import com.example.ui.browser.createSecureWebView
import com.example.ui.browser.extractSimpleFinSetupToken
import com.example.ui.browser.isAllowedNavigationUrl
import com.example.ui.browser.isAllowedWebUrl
import com.example.ui.browser.normalizeTypedUrl
import com.example.ui.components.ReminderScheduleRow
import com.example.ui.screens.AddAccountSheet
import com.example.ui.theme.RavenTheme
import java.time.LocalDate
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BrowserHelpersTest {
  @get:Rule val composeTestRule = createComposeRule()

  private val aidvantageUrl =
    "https://myaccount.aidvantage.studentaid.gov/AccountSummary?LandingFrom=CALM"

  @Test
  fun `setup token is found in surrounding text and validated`() {
    val token =
      Base64.encodeToString("https://bridge.simplefin.org/simplefin/claim/ABC123".toByteArray(), Base64.NO_WRAP)
    assertEquals(token, extractSimpleFinSetupToken("Your setup token: $token (copy it)"))
    assertNull(extractSimpleFinSetupToken("no token here"))
    assertNull(extractSimpleFinSetupToken(null))
  }

  @Test
  fun `only web urls load and Aidvantage url validates cleanly`() {
    assertTrue(isAllowedWebUrl("https://bank.com"))
    assertTrue(isAllowedWebUrl(aidvantageUrl))
    assertTrue(isAllowedNavigationUrl(aidvantageUrl))
    assertTrue(isAllowedNavigationUrl("https://login.experian.com/oauth/authorize"))
    assertTrue(isAllowedNavigationUrl("https://usa.experian.com/mfe/credit/report/experian/now"))
    assertTrue(isAllowedNavigationUrl("about:blank"))
    assertFalse(isAllowedWebUrl("about:blank"))
    assertFalse(isAllowedWebUrl("intent://scan#Intent;end"))
    assertFalse(isAllowedWebUrl("file:///sdcard/x"))
    assertEquals(aidvantageUrl, normalizeTypedUrl(aidvantageUrl))
    assertEquals(
      "https://t2.gstatic.com/faviconV2?client=SOCIAL&type=FAVICON&fallback_opts=TYPE,SIZE,URL&url=https://myaccount.aidvantage.studentaid.gov&size=256",
      institutionIconUrl(aidvantageUrl),
    )
    assertEquals("https://mybank.com", normalizeTypedUrl(" mybank.com "))
    assertEquals("http://x.org", normalizeTypedUrl("http://x.org"))
    assertNull(normalizeTypedUrl("my bank"))
  }

  @Test
  fun `secure WebView supports authenticated redirects and same-view target blank links`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val webView = createSecureWebView(context)

    assertTrue(webView.settings.javaScriptEnabled)
    assertTrue(webView.settings.domStorageEnabled)
    assertFalse(webView.settings.supportMultipleWindows())

    webView.destroy()
  }

  @Test
  fun `SecureWebViewClient ignores null webview callbacks and recovers from render process gone`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val webView = WebView(context)
    var startedCount = 0
    var finishedCount = 0
    var renderCrashCount = 0

    val client =
      SecureWebViewClient(
        onPageStarted = { startedCount++ },
        onPageFinished = { _, _ -> finishedCount++ },
        onRenderProcessGone = { renderCrashCount++ },
      )

    assertTrue(client.shouldOverrideUrlLoading(webView, null as android.webkit.WebResourceRequest?))
    client.onPageStarted(webView, null, null)
    client.onPageCommitVisible(webView, null)
    client.onPageFinished(webView, null)
    assertEquals(0, startedCount)
    assertEquals(0, finishedCount)

    client.onPageStarted(webView, aidvantageUrl, null)
    client.onPageFinished(webView, aidvantageUrl)
    assertEquals(1, startedCount)
    assertEquals(1, finishedCount)

    val container = FrameLayout(context).apply { addView(webView) }
    val handled = client.onRenderProcessGone(webView, null)
    assertTrue(handled)
    assertEquals(1, renderCrashCount)
    assertEquals(0, container.childCount)
  }

  @Test
  fun `reminder date and frequency selectors share the exact same height`() {
    composeTestRule.setContent {
      RavenTheme {
        ReminderScheduleRow(
          selectedDate = LocalDate.of(2026, 12, 7),
          selectedFrequency = ReminderFrequency.MONTHLY,
          onDateChange = {},
          onFrequencyChange = {},
        )
      }
    }
    composeTestRule.waitForIdle()

    val dateBounds = composeTestRule.onNodeWithTag("reminder_date_button").getBoundsInRoot()
    val freqBounds = composeTestRule.onNodeWithTag("reminder_frequency_selector").getBoundsInRoot()
    val dateHeight = dateBounds.bottom - dateBounds.top
    val freqHeight = freqBounds.bottom - freqBounds.top
    assertTrue(
      "Expected uniform heights, got date=$dateHeight freq=$freqHeight",
      abs((dateHeight - freqHeight).value) <= 1f,
    )
    assertTrue(abs((dateBounds.top - freqBounds.top).value) <= 1f)
  }

  @Test
  fun `Experian connect option starts import and dismisses account chooser`() {
    var startedImport = false
    var dismissed = false
    composeTestRule.setContent {
      RavenTheme {
        AddAccountSheet(
          isSyncing = false,
          onDismiss = { dismissed = true },
          onLaunchPlaidLink = {},
          onConnectSimpleFin = {},
          onCreateManualAccount = { _, _, _, _, _, _, _ -> },
          onStartExperianImport = { startedImport = true },
        )
      }
    }

    composeTestRule.onNodeWithTag("connect_choice_experian").performClick()
    composeTestRule.waitForIdle()

    assertTrue(startedImport)
    assertTrue(dismissed)
  }

  @Test
  fun `custom manual setup completes institution and account steps before opening browser`() {
    var createdUrl: String? = null
    var createdLabel: String? = null
    var createdAccount by mutableStateOf<AccountItem?>(null)
    var closed = false

    composeTestRule.setContent {
      RavenTheme {
        if (createdAccount == null) {
          AddAccountSheet(
            isSyncing = false,
            onDismiss = {},
            onLaunchPlaidLink = {},
            onConnectSimpleFin = {},
            onCreateManualAccount = { title, accountLabel, category, _, url, date, freq ->
              createdUrl = url
              createdLabel = accountLabel
              createdAccount =
                AccountItem(
                  id = "aidvantage_1",
                  institutionId = "aidvantage",
                  institutionName = title,
                  accountLabel = accountLabel,
                  category = category,
                  balanceCents = 0L,
                  provider = SyncProvider.MANUAL,
                  manualSourceUrl = url,
                  reminderAnchorDate = date?.toString(),
                  reminderFrequency = freq,
                )
            },
          )
        } else if (!closed) {
          ManualBrowserScreen(
            account = createdAccount,
            manualAccounts = listOf(createdAccount!!),
            onClose = { closed = true },
            onCaptured = {},
            onBalanceDetected = { _, _ -> },
          )
        }
      }
    }

    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("connect_choice_manual").performClick()
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("manual_institution_name").performScrollTo().performTextInput("Aidvantage")
    composeTestRule.onNodeWithTag("manual_institution_website").performScrollTo().performTextInput(aidvantageUrl)
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("manual_institution_continue").performScrollTo().performClick()
    composeTestRule.onNodeWithTag("manual_account_label").performScrollTo().performTextInput("Loan")
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("manual_account_continue").performScrollTo().performClick()
    composeTestRule.waitForIdle()

    assertEquals(aidvantageUrl, createdUrl)
    assertEquals("Loan", createdLabel)
    composeTestRule.onNodeWithTag("browser_url_bar").assertIsDisplayed()
    composeTestRule.onNodeWithTag("manual_browser_webview").assertIsDisplayed()
    composeTestRule.onNodeWithTag("browser_navigation_controls").assertIsDisplayed()
    composeTestRule.onNodeWithTag("browser_close").assertIsDisplayed()
    composeTestRule.onNodeWithTag("browser_magic_wand").assertIsDisplayed()

    composeTestRule.onNodeWithTag("browser_close").performClick()
    composeTestRule.waitForIdle()
    assertTrue(closed)
  }

  @Test
  fun `experian import screen displays themed browser controls in dark mode and closes cleanly`() {
    var closed = false

    composeTestRule.setContent {
      RavenTheme(darkTheme = true, dynamicColor = false) {
        ExperianImportScreen(
          existingAccounts = emptyList(),
          onClose = { closed = true },
          onImport = { _, _, _ -> },
        )
      }
    }


    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("Import from Experian").assertDoesNotExist()
    composeTestRule
      .onNodeWithText("Sign in to Experian and open your credit report.", substring = true)
      .assertDoesNotExist()
    composeTestRule.onNodeWithTag("experian_scan").assertIsNotEnabled()
    val webViewBounds = composeTestRule.onNodeWithTag("experian_import_webview").getBoundsInRoot()
    val controlsBounds = composeTestRule.onNodeWithTag("experian_browser_controls").getBoundsInRoot()
    assertTrue(webViewBounds.left.value == 0f)
    assertTrue(webViewBounds.right.value > controlsBounds.right.value)
    composeTestRule.onNodeWithTag("experian_browser_controls").assertIsDisplayed()
    composeTestRule.onNodeWithTag("experian_browser_back").assertIsDisplayed()
    composeTestRule.onNodeWithTag("experian_browser_forward").assertIsDisplayed()
    composeTestRule.onNodeWithTag("experian_browser_reload").assertIsDisplayed()
    composeTestRule.onNodeWithTag("experian_import_close").assertIsDisplayed().performClick()
    composeTestRule.waitForIdle()
    assertTrue(closed)
  }
}
