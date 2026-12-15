package com.example.ui.browser

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Handler
import android.os.Looper
import android.webkit.CookieManager
import android.webkit.WebView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.core.os.BundleCompat
import com.example.data.manual.EXPERIAN_LOGIN_URL
import com.example.data.manual.EXPERIAN_REPORT_URL
import com.example.data.manual.ExperianImportParser
import com.google.android.gms.auth.api.identity.GetPhoneNumberHintIntentRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.auth.api.phone.SmsRetriever
import com.google.android.gms.common.api.CommonStatusCodes
import com.google.android.gms.common.api.Status
import org.json.JSONObject
import org.json.JSONTokener

@Stable
internal class ExperianAuthController(
  private val browserController: InAppBrowserController,
  private val mainHandler: Handler,
  private val requestPhoneHint: () -> Unit,
  private val startSmsConsent: () -> Unit,
) {
  var isAuthenticated: Boolean by mutableStateOf(false)
    private set

  internal var sawAuthFlow: Boolean = false
  internal var sawAuthCompletion: Boolean = false
  internal var autoNavigatedToReport: Boolean = false
  internal var autoRedirectCount: Int = 0
  internal var phoneHintRequested: Boolean = false
  internal var smsConsentActive: Boolean = false
  internal var smsConsentDialogOpen: Boolean = false
  internal var smsConsentAttempts: Int = 0
  internal var lastSmsConsentAttemptMs: Long = 0L
  internal var pendingVerificationCode: String? = null
  internal var pendingVerificationAttempts: Int = 0
  private var authPollRunnable: Runnable? = null

  fun clearAuthPoll() {
    authPollRunnable?.let { mainHandler.removeCallbacks(it) }
    authPollRunnable = null
  }

  fun dispose() {
    clearAuthPoll()
    mainHandler.removeCallbacksAndMessages(null)
  }

  fun handlePageStarted(url: String) {
    if (ExperianImportParser.isExperianAuthUrl(url)) {
      sawAuthFlow = true
      sawAuthCompletion = false
      isAuthenticated = false
      startSmsConsent()
    }
  }

  fun handleUrlChanged(view: WebView, url: String) {
    if (ExperianImportParser.isExperianReportUrl(url)) {
      browserController.isLoading = false
    }
    inspectAuthAndNavigate(view)
  }

  fun handleLifecycleResume(view: WebView) {
    if (pendingVerificationCode != null) {
      tryFillPendingVerificationCode(view)
    }
    inspectAuthAndNavigate(view)
  }

  fun tryFillPendingVerificationCode(view: WebView, onAttemptComplete: (() -> Unit)? = null) {
    val code = pendingVerificationCode ?: return
    if (pendingVerificationAttempts >= 15) {
      pendingVerificationCode = null
      return
    }
    pendingVerificationAttempts++
    runCatching {
      view.evaluateJavascript(ExperianImportScripts.fillVerificationCode(code)) { encoded ->
        if (browserController.webView !== view) return@evaluateJavascript
        if (encoded?.trim().equals("true", ignoreCase = true)) {
          pendingVerificationCode = null
          pendingVerificationAttempts = 0
        }
        onAttemptComplete?.invoke()
      }
    }.onFailure {
      onAttemptComplete?.invoke()
    }
  }

  fun inspectAuthAndNavigate(view: WebView, attempt: Int = 0) {
    if (browserController.webView !== view) return
    val liveUrl = view.url.orEmpty()
    if (liveUrl.isNotBlank()) browserController.currentUrl = liveUrl
    if (ExperianImportParser.isExperianAuthUrl(liveUrl)) {
      sawAuthFlow = true
      sawAuthCompletion = false
      isAuthenticated = false
    }

    if (!ExperianImportParser.isExperianAppHost(liveUrl)) {
      clearAuthPoll()
      return
    }

    fun scheduleNextPoll(delayMs: Long) {
      clearAuthPoll()
      val runnable = Runnable { inspectAuthAndNavigate(view, attempt + 1) }
      authPollRunnable = runnable
      mainHandler.postDelayed(runnable, delayMs)
    }

    runCatching {
      view.evaluateJavascript(ExperianImportScripts.INSPECT_AUTH_STATE) { encoded ->
        if (browserController.webView !== view) return@evaluateJavascript
        val decoded = runCatching { JSONTokener(encoded).nextValue() }.getOrNull()
        val payload =
          when (decoded) {
            is String -> runCatching { JSONObject(decoded) }.getOrNull()
            is JSONObject -> decoded
            else -> null
          }
        if (payload == null) {
          if (attempt < 15) scheduleNextPoll(900L)
          return@evaluateJavascript
        }
        val inspectedUrl = payload.optString("url").ifBlank { view.url.orEmpty() }
        if (inspectedUrl.isNotBlank()) browserController.currentUrl = inspectedUrl
        val ready = payload.optBoolean("ready", false)
        val isAuthUi = payload.optBoolean("isAuthUi", false)
        val hasAuthenticatedUi = payload.optBoolean("hasAuthenticatedUi", false)
        val needsPhoneField = payload.optBoolean("needsPhoneField", false)
        val needsOtp = payload.optBoolean("needsOtp", false)
        val hasSessionCookie = readExperianSessionId(inspectedUrl) != null
        val onAuthUrl = ExperianImportParser.isExperianAuthUrl(inspectedUrl)

        if (isAuthUi || (onAuthUrl && !hasAuthenticatedUi)) {
          sawAuthFlow = true
          sawAuthCompletion = false
          isAuthenticated = false
          if (isAuthUi && autoRedirectCount < 2) {
            autoNavigatedToReport = false
          }
        } else if (ready && !isAuthUi && (sawAuthFlow || hasAuthenticatedUi)) {
          sawAuthCompletion = true
        }

        val authenticated =
          ExperianImportParser.isExperianSessionAuthenticated(
            url = inspectedUrl,
            isAuthUi = isAuthUi,
            hasAuthenticatedUi = hasAuthenticatedUi,
            pageReady = ready,
            sawAuthCompletion = sawAuthCompletion,
          )
        isAuthenticated = authenticated

        if (authenticated) {
          pendingVerificationCode = null
          pendingVerificationAttempts = 0
        }

        if (needsPhoneField) {
          requestPhoneHint()
        }
        if (needsOtp || isAuthUi || onAuthUrl || needsPhoneField) {
          startSmsConsent()
        }
        if (!authenticated && pendingVerificationCode != null) {
          tryFillPendingVerificationCode(view)
        }

        if (
          autoRedirectCount < 2 &&
          ExperianImportParser.shouldNavigateToReportAfterAuth(
            url = inspectedUrl,
            sawAuthFlow = sawAuthFlow,
            isAuthUi = isAuthUi,
            hasAuthenticatedUi = hasAuthenticatedUi,
            pageReady = ready,
            alreadyNavigated = autoNavigatedToReport,
            hasSessionCookie = hasSessionCookie,
          )
        ) {
          clearAuthPoll()
          autoNavigatedToReport = true
          autoRedirectCount++
          view.loadUrl(EXPERIAN_REPORT_URL)
        } else if (ExperianImportParser.isExperianReportUrl(inspectedUrl) && authenticated) {
          clearAuthPoll()
        } else if (
          isAuthUi ||
            onAuthUrl ||
            needsOtp ||
            pendingVerificationCode != null ||
            attempt < 120
        ) {
          val delayMs =
            when {
              pendingVerificationCode != null -> 600L
              !ready && attempt < 4 -> 700L
              else -> 1400L
            }
          scheduleNextPoll(delayMs)
        }
      }
    }
  }
}

@Composable
internal fun rememberExperianAuthController(
  browserController: InAppBrowserController,
): ExperianAuthController {
  val context = LocalContext.current
  val mainHandler = remember { Handler(Looper.getMainLooper()) }
  lateinit var authController: ExperianAuthController

  val phoneHintLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
      if (result.resultCode == Activity.RESULT_OK && result.data != null) {
        val activity = context.findActivity() ?: return@rememberLauncherForActivityResult
        val rawPhone =
          runCatching {
            Identity.getSignInClient(activity).getPhoneNumberFromIntent(result.data)
          }.getOrNull()
        val formatted = ExperianImportParser.normalizePhoneHintForLogin(rawPhone)
        if (formatted.isNotBlank()) {
          browserController.evaluateJavascript(ExperianImportScripts.fillLoginIdentifier(formatted))
        }
      }
    }

  authController =
    remember(browserController, context) {
      ExperianAuthController(
        browserController = browserController,
        mainHandler = mainHandler,
        requestPhoneHint = {
          if (!authController.phoneHintRequested) {
            val activity = context.findActivity()
            if (activity != null) {
              authController.phoneHintRequested = true
              runCatching {
                val request = GetPhoneNumberHintIntentRequest.builder().build()
                Identity.getSignInClient(activity)
                  .getPhoneNumberHintIntent(request)
                  .addOnSuccessListener { pendingIntent ->
                    runCatching {
                      phoneHintLauncher.launch(
                        IntentSenderRequest.Builder(pendingIntent.intentSender).build()
                      )
                    }
                  }
              }
            }
          }
        },
        startSmsConsent = {
          val nowMs = System.currentTimeMillis()
          if (
            !authController.smsConsentActive &&
              !authController.smsConsentDialogOpen &&
              authController.smsConsentAttempts < 8 &&
              nowMs - authController.lastSmsConsentAttemptMs >= 2000L
          ) {
            val host = context.findActivity() ?: context
            authController.smsConsentActive = true
            authController.smsConsentAttempts++
            authController.lastSmsConsentAttemptMs = nowMs
            runCatching {
              SmsRetriever.getClient(host)
                .startSmsUserConsent(null)
                .addOnFailureListener { authController.smsConsentActive = false }
            }.onFailure { authController.smsConsentActive = false }
          }
        },
      )
    }

  val smsConsentLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
      authController.smsConsentActive = false
      authController.smsConsentDialogOpen = false
      val view = browserController.webView
      if (result.resultCode == Activity.RESULT_OK) {
        val message = result.data?.getStringExtra(SmsRetriever.EXTRA_SMS_MESSAGE)
        val code = ExperianImportParser.extractVerificationCode(message)
        if (!code.isNullOrBlank()) {
          authController.pendingVerificationCode = code
          authController.pendingVerificationAttempts = 0
          if (view != null) {
            runCatching { view.onResume() }
            authController.tryFillPendingVerificationCode(view) {
              mainHandler.postDelayed({ authController.inspectAuthAndNavigate(view) }, 350L)
            }
          }
        }
      } else if (view != null) {
        mainHandler.postDelayed({ authController.inspectAuthAndNavigate(view) }, 350L)
      }
    }

  DisposableEffect(context, authController) {
    val receiver =
      object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
          if (intent?.action != SmsRetriever.SMS_RETRIEVED_ACTION) return
          authController.smsConsentActive = false
          val extras = intent.extras ?: return
          val status =
            BundleCompat.getParcelable(extras, SmsRetriever.EXTRA_STATUS, Status::class.java)
              ?: return
          when (status.statusCode) {
            CommonStatusCodes.SUCCESS -> {
              val consentIntent =
                BundleCompat.getParcelable(
                  extras,
                  SmsRetriever.EXTRA_CONSENT_INTENT,
                  Intent::class.java,
                )
              if (consentIntent != null) {
                authController.smsConsentDialogOpen = true
                runCatching { smsConsentLauncher.launch(consentIntent) }
                  .onFailure { authController.smsConsentDialogOpen = false }
              }
            }
            CommonStatusCodes.TIMEOUT -> {
              authController.smsConsentActive = false
            }
          }
        }
      }
    val filter = IntentFilter(SmsRetriever.SMS_RETRIEVED_ACTION)
    val registered =
      runCatching {
        ContextCompat.registerReceiver(
          context,
          receiver,
          filter,
          SmsRetriever.SEND_PERMISSION,
          null,
          ContextCompat.RECEIVER_EXPORTED,
        )
        true
      }.getOrDefault(false)
    onDispose {
      if (registered) {
        runCatching { context.unregisterReceiver(receiver) }
      }
      authController.dispose()
    }
  }

  return authController
}

private fun readExperianSessionId(currentPageUrl: String?): String? =
  runCatching {
    val manager = CookieManager.getInstance()
    val urls =
      listOfNotNull(
          currentPageUrl?.takeIf { it.isNotBlank() },
          EXPERIAN_LOGIN_URL,
          "https://usa.experian.com",
          "https://www.experian.com",
          "https://experian.com",
        )
        .distinct()
    urls.firstNotNullOfOrNull { targetUrl ->
      ExperianImportParser.extractCookieValue(manager.getCookie(targetUrl), "session_id")
    }
  }.getOrNull()
