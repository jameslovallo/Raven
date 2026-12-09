package com.example.ui.browser

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.IntentFilter
import android.os.Handler
import android.os.Looper
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebView
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.core.os.BundleCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.data.manual.CurrencyParser
import com.example.data.manual.EXPERIAN_LOGIN_URL
import com.example.data.manual.EXPERIAN_REPORT_URL
import com.example.data.manual.ExperianAccountDraft
import com.example.data.manual.ExperianImportParser
import com.example.data.manual.ExperianScanResult
import com.google.android.gms.auth.api.identity.GetPhoneNumberHintIntentRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.auth.api.phone.SmsRetriever
import com.google.android.gms.common.api.CommonStatusCodes
import com.google.android.gms.common.api.Status
import com.example.data.model.AccountCategory
import com.example.data.model.AccountItem
import com.example.data.model.InstitutionItem
import com.example.data.model.canonicalInstitutionId
import com.example.data.model.formatCurrencyCents
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import org.json.JSONObject
import org.json.JSONTokener

private class ExperianWebViewRef {
  var instance: WebView? = null
  var sawAuthFlow: Boolean = false
  var sawAuthCompletion: Boolean = false
  var autoNavigatedToReport: Boolean = false
  var autoRedirectCount: Int = 0
  var phoneHintRequested: Boolean = false
  var smsConsentActive: Boolean = false
  var smsConsentDialogOpen: Boolean = false
  var smsConsentAttempts: Int = 0
  var lastSmsConsentAttemptMs: Long = 0L
  var pendingVerificationCode: String? = null
  var pendingVerificationAttempts: Int = 0
  var authPollRunnable: Runnable? = null
}

private data class ExperianAccountEditor(
  val institutionName: String,
  val accountLabel: String,
  val category: AccountCategory,
  val balanceInput: String,
  val sourceReportedAtEpochMs: Long?,
  val externalAccountId: String?,
  val rawInstitutionName: String,
  val selected: Boolean,
  val existingBalanceCents: Long?,
)

@Composable
fun ExperianImportScreen(
  existingAccounts: List<AccountItem>,
  institutions: List<InstitutionItem>,
  onClose: () -> Unit,
  onImport: (accounts: List<ExperianAccountDraft>) -> Unit,
) {
  val context = LocalContext.current
  val lifecycleOwner = LocalLifecycleOwner.current
  val webViewRef = remember { ExperianWebViewRef() }
  val mainHandler = remember { Handler(Looper.getMainLooper()) }
  var currentUrl by remember { mutableStateOf("") }
  var isAuthenticated by remember { mutableStateOf(false) }
  var canGoBack by remember { mutableStateOf(false) }
  var canGoForward by remember { mutableStateOf(false) }
  var isLoading by remember { mutableStateOf(true) }
  var isScanning by remember { mutableStateOf(false) }
  var webViewGeneration by remember { mutableIntStateOf(0) }
  var scanMessage by remember { mutableStateOf<String?>(null) }
  var scanError by remember { mutableStateOf(false) }
  var editors by remember { mutableStateOf<List<ExperianAccountEditor>>(emptyList()) }

  fun clearAuthPoll() {
    webViewRef.authPollRunnable?.let { mainHandler.removeCallbacks(it) }
    webViewRef.authPollRunnable = null
  }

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
          webViewRef.instance?.evaluateJavascript(
            ExperianImportScripts.fillLoginIdentifier(formatted),
            null,
          )
        }
      }
    }

  fun requestPhoneHintIfNeeded() {
    if (webViewRef.phoneHintRequested) return
    val activity = context.findActivity() ?: return
    webViewRef.phoneHintRequested = true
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

  fun startSmsUserConsentIfNeeded() {
    if (webViewRef.smsConsentActive || webViewRef.smsConsentDialogOpen || webViewRef.smsConsentAttempts >= 8) {
      return
    }
    val nowMs = System.currentTimeMillis()
    if (nowMs - webViewRef.lastSmsConsentAttemptMs < 2000L) return
    val host = context.findActivity() ?: context
    webViewRef.smsConsentActive = true
    webViewRef.smsConsentAttempts++
    webViewRef.lastSmsConsentAttemptMs = nowMs
    runCatching {
      SmsRetriever.getClient(host)
        .startSmsUserConsent(null)
        .addOnFailureListener { webViewRef.smsConsentActive = false }
    }.onFailure { webViewRef.smsConsentActive = false }
  }

  fun tryFillPendingVerificationCode(view: WebView, onAttemptComplete: (() -> Unit)? = null) {
    val code = webViewRef.pendingVerificationCode ?: return
    if (webViewRef.pendingVerificationAttempts >= 15) {
      webViewRef.pendingVerificationCode = null
      return
    }
    webViewRef.pendingVerificationAttempts++
    runCatching {
      view.evaluateJavascript(ExperianImportScripts.fillVerificationCode(code)) { encoded ->
        if (webViewRef.instance !== view) return@evaluateJavascript
        if (encoded?.trim().equals("true", ignoreCase = true)) {
          webViewRef.pendingVerificationCode = null
          webViewRef.pendingVerificationAttempts = 0
        }
        onAttemptComplete?.invoke()
      }
    }.onFailure {
      onAttemptComplete?.invoke()
    }
  }

  fun inspectAuthAndNavigate(view: WebView, attempt: Int = 0) {
    if (webViewRef.instance !== view) return
    val liveUrl = view.url.orEmpty()
    if (liveUrl.isNotBlank()) currentUrl = liveUrl
    if (ExperianImportParser.isExperianAuthUrl(liveUrl)) {
      webViewRef.sawAuthFlow = true
      webViewRef.sawAuthCompletion = false
      isAuthenticated = false
    }

    if (!ExperianImportParser.isExperianAppHost(liveUrl)) {
      clearAuthPoll()
      return
    }

    fun scheduleNextPoll(delayMs: Long) {
      clearAuthPoll()
      val runnable = Runnable { inspectAuthAndNavigate(view, attempt + 1) }
      webViewRef.authPollRunnable = runnable
      mainHandler.postDelayed(runnable, delayMs)
    }

    runCatching {
      view.evaluateJavascript(ExperianImportScripts.INSPECT_AUTH_STATE) { encoded ->
        if (webViewRef.instance !== view) return@evaluateJavascript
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
        if (inspectedUrl.isNotBlank()) currentUrl = inspectedUrl
        val ready = payload.optBoolean("ready", false)
        val isAuthUi = payload.optBoolean("isAuthUi", false)
        val hasAuthenticatedUi = payload.optBoolean("hasAuthenticatedUi", false)
        val needsPhoneField = payload.optBoolean("needsPhoneField", false)
        val needsOtp = payload.optBoolean("needsOtp", false)
        val hasSessionCookie = readExperianSessionId(inspectedUrl) != null
        val onAuthUrl = ExperianImportParser.isExperianAuthUrl(inspectedUrl)

        if (isAuthUi || (onAuthUrl && !hasAuthenticatedUi)) {
          webViewRef.sawAuthFlow = true
          webViewRef.sawAuthCompletion = false
          isAuthenticated = false
          if (isAuthUi && webViewRef.autoRedirectCount < 2) {
            webViewRef.autoNavigatedToReport = false
          }
        } else if (ready && !isAuthUi && (webViewRef.sawAuthFlow || hasAuthenticatedUi)) {
          webViewRef.sawAuthCompletion = true
        }

        val authenticated =
          ExperianImportParser.isExperianSessionAuthenticated(
            url = inspectedUrl,
            isAuthUi = isAuthUi,
            hasAuthenticatedUi = hasAuthenticatedUi,
            pageReady = ready,
            sawAuthCompletion = webViewRef.sawAuthCompletion,
          )
        isAuthenticated = authenticated

        if (authenticated) {
          webViewRef.pendingVerificationCode = null
          webViewRef.pendingVerificationAttempts = 0
        }

        if (needsPhoneField) {
          requestPhoneHintIfNeeded()
        }
        if (needsOtp || isAuthUi || onAuthUrl || needsPhoneField) {
          startSmsUserConsentIfNeeded()
        }
        if (!authenticated && webViewRef.pendingVerificationCode != null) {
          tryFillPendingVerificationCode(view)
        }

        if (
          webViewRef.autoRedirectCount < 2 &&
          ExperianImportParser.shouldNavigateToReportAfterAuth(
            url = inspectedUrl,
            sawAuthFlow = webViewRef.sawAuthFlow,
            isAuthUi = isAuthUi,
            hasAuthenticatedUi = hasAuthenticatedUi,
            pageReady = ready,
            alreadyNavigated = webViewRef.autoNavigatedToReport,
            hasSessionCookie = hasSessionCookie,
          )
        ) {
          clearAuthPoll()
          webViewRef.autoNavigatedToReport = true
          webViewRef.autoRedirectCount++
          view.loadUrl(EXPERIAN_REPORT_URL)
        } else if (ExperianImportParser.isExperianReportUrl(inspectedUrl) && authenticated) {
          clearAuthPoll()
        } else if (
          isAuthUi ||
            onAuthUrl ||
            needsOtp ||
            webViewRef.pendingVerificationCode != null ||
            attempt < 120
        ) {
          val delayMs =
            when {
              webViewRef.pendingVerificationCode != null -> 600L
              !ready && attempt < 4 -> 700L
              else -> 1400L
            }
          scheduleNextPoll(delayMs)
        }
      }
    }
  }

  val smsConsentLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
      webViewRef.smsConsentActive = false
      webViewRef.smsConsentDialogOpen = false
      val view = webViewRef.instance
      if (result.resultCode == Activity.RESULT_OK) {
        val message = result.data?.getStringExtra(SmsRetriever.EXTRA_SMS_MESSAGE)
        val code = ExperianImportParser.extractVerificationCode(message)
        if (!code.isNullOrBlank()) {
          webViewRef.pendingVerificationCode = code
          webViewRef.pendingVerificationAttempts = 0
          if (view != null) {
            runCatching { view.onResume() }
            tryFillPendingVerificationCode(view) {
              mainHandler.postDelayed({ inspectAuthAndNavigate(view) }, 350L)
            }
          }
        }
      } else if (view != null) {
        mainHandler.postDelayed({ inspectAuthAndNavigate(view) }, 350L)
      }
    }

  DisposableEffect(context) {
    val receiver =
      object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
          if (intent?.action != SmsRetriever.SMS_RETRIEVED_ACTION) return
          webViewRef.smsConsentActive = false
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
                webViewRef.smsConsentDialogOpen = true
                runCatching { smsConsentLauncher.launch(consentIntent) }
                  .onFailure { webViewRef.smsConsentDialogOpen = false }
              }
            }
            CommonStatusCodes.TIMEOUT -> {
              webViewRef.smsConsentActive = false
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
    }
  }

  DisposableEffect(lifecycleOwner) {
    val observer =
      LifecycleEventObserver { _, event ->
        val webView = webViewRef.instance ?: return@LifecycleEventObserver
        when (event) {
          Lifecycle.Event.ON_PAUSE -> {
            clearAuthPoll()
            runCatching { webView.onPause() }
          }
          Lifecycle.Event.ON_RESUME ->
            runCatching {
              webView.onResume()
              webView.invalidate()
              if (webViewRef.pendingVerificationCode != null) {
                tryFillPendingVerificationCode(webView)
              }
              inspectAuthAndNavigate(webView)
            }
          else -> Unit
        }
      }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose {
      clearAuthPoll()
      mainHandler.removeCallbacksAndMessages(null)
      lifecycleOwner.lifecycle.removeObserver(observer)
    }
  }

  fun scanReport() {
    val webView = webViewRef.instance
    val pageUrl = webView?.url
    if (webView == null || !isAuthenticated || !ExperianImportParser.isExperianReportUrl(pageUrl)) {
      scanMessage =
        if (!isAuthenticated) "Sign in to Experian before scanning your credit report."
        else "Open your Experian credit report before scanning."
      scanError = true
      return
    }
    isScanning = true
    scanError = false
    scanMessage = "Scanning the visible report on this device…"
    runCatching {
      webView.evaluateJavascript(ExperianImportScripts.SCAN_REPORT) { encodedResult ->
        isScanning = false
        val result: ExperianScanResult = ExperianImportParser.parseJavascriptResult(encodedResult)
        val found = result.accounts
        if (result.error != null) {
          scanMessage = result.error
          scanError = true
        } else {
          editors =
            found.map { draft ->
              val institutionId = canonicalInstitutionId(draft.institutionName)
              val matchedInstitution = institutions.firstOrNull { it.id == institutionId }
              val matchedExisting =
                existingAccounts.firstOrNull { account ->
                  draft.externalAccountId != null && account.externalAccountId == draft.externalAccountId
                }
                  ?: existingAccounts.firstOrNull { account ->
                    account.category == draft.category &&
                      (account.externalAccountId == null || account.externalAccountId == draft.externalAccountId) &&
                      account.institutionId == institutionId
                  }
              ExperianAccountEditor(
                institutionName = matchedInstitution?.name ?: draft.institutionName,
                accountLabel =
                  matchedExisting?.accountLabel?.ifBlank { draft.accountLabel }
                    ?: draft.accountLabel,
                category = matchedExisting?.category ?: draft.category,
                balanceInput = String.format(Locale.US, "%.2f", draft.balanceCents / 100.0),
                sourceReportedAtEpochMs = draft.sourceReportedAtEpochMs,
                externalAccountId = matchedExisting?.externalAccountId ?: draft.externalAccountId,
                rawInstitutionName = draft.rawInstitutionName,
                selected = true,
                existingBalanceCents = matchedExisting?.balanceCents,
              )
            }
          val updateCount = editors.count { it.existingBalanceCents != null }
          val newCount = editors.size - updateCount
          scanMessage =
            when {
              updateCount > 0 && newCount > 0 ->
                "Found ${found.size} accounts ($newCount new, $updateCount existing). Review before syncing."
              updateCount > 0 ->
                "Found ${found.size} existing account${if (found.size == 1) "" else "s"}. Review before syncing."
              else ->
                "Found ${found.size} account${if (found.size == 1) "" else "s"}. Review before syncing."
            }
          scanError = false
        }
      }
    }.onFailure {
      isScanning = false
      scanMessage = "Could not scan this page. Try again after the report finishes loading."
      scanError = true
    }
  }

  val isOnReportUrl = ExperianImportParser.isExperianReportUrl(currentUrl)
  val canShowScan = isAuthenticated && isOnReportUrl
  val canScan = canShowScan && !isLoading && !isScanning
  val validSelectedCount =
    editors.count { editor ->
      editor.selected &&
        editor.institutionName.isNotBlank() &&
        parseImportBalance(editor.balanceInput) != null
    }

  BackHandler {
    val webView = webViewRef.instance
    if (webView?.canGoBack() == true) webView.goBack() else onClose()
  }

  Surface(
    modifier = Modifier.fillMaxSize(),
    color = MaterialTheme.colorScheme.surface,
    contentColor = MaterialTheme.colorScheme.onSurface,
  ) {
    Column(
      modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing),
    ) {
      if (isLoading) {
        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
      }

    key(webViewGeneration) {
      AndroidView(
        modifier =
          Modifier.fillMaxWidth()
            .weight(if (editors.isEmpty()) 1f else 0.55f)
            .testTag("experian_import_webview"),
        factory = { ctx ->
          val container =
            FrameLayout(ctx).apply {
              layoutParams =
                ViewGroup.LayoutParams(
                  ViewGroup.LayoutParams.MATCH_PARENT,
                  ViewGroup.LayoutParams.MATCH_PARENT,
                )
              setBackgroundColor(android.graphics.Color.WHITE)
            }
          val webView = createSecureWebView(ctx)
          webView.webChromeClient =
            createSecureWebChromeClient { progress ->
              if (progress >= 100) {
                isLoading = false
                val activeView = webViewRef.instance
                canGoBack = activeView?.canGoBack() == true
                canGoForward = activeView?.canGoForward() == true
                activeView?.url?.let { currentUrl = it }
              }
            }
          webView.webViewClient =
            SecureWebViewClient(
              onPageStarted = { url ->
                currentUrl = url
                isLoading = true
                scanMessage = null
                if (ExperianImportParser.isExperianAuthUrl(url)) {
                  webViewRef.sawAuthFlow = true
                  webViewRef.sawAuthCompletion = false
                  isAuthenticated = false
                  startSmsUserConsentIfNeeded()
                }
              },
              onPageFinished = { view, url ->
                currentUrl = url
                isLoading = false
                canGoBack = view.canGoBack()
                canGoForward = view.canGoForward()
                inspectAuthAndNavigate(view)
              },
              onPageError = { view ->
                isLoading = false
                canGoBack = view.canGoBack()
                canGoForward = view.canGoForward()
                scanMessage = "The page could not finish loading. Check your connection and reload."
                scanError = true
              },
              onRenderProcessGone = {
                clearAuthPoll()
                mainHandler.removeCallbacksAndMessages(null)
                webViewRef.instance = null
                isLoading = false
                webViewGeneration++
              },
              onUrlChanged = { view, url ->
                currentUrl = url
                if (ExperianImportParser.isExperianReportUrl(url)) {
                  isLoading = false
                }
                canGoBack = view.canGoBack()
                canGoForward = view.canGoForward()
                inspectAuthAndNavigate(view)
              },
            )
          webViewRef.instance = webView
          webView.loadUrl(EXPERIAN_LOGIN_URL)
          container.addView(webView)
          container
        },
        onRelease = { container ->
          clearAuthPoll()
          mainHandler.removeCallbacksAndMessages(null)
          val webView = webViewRef.instance ?: (container.getChildAt(0) as? WebView)
          webViewRef.instance = null
          webView?.let { view ->
            runCatching {
              view.stopLoading()
              CookieManager.getInstance().flush()
            }
          }
          container.removeAllViews()
          webView?.let { view -> runCatching { view.destroy() } }
        },
      )
    }

    if (editors.isEmpty()) {
      scanMessage?.let { message ->
        Text(
          text = message,
          style = MaterialTheme.typography.bodySmall,
          color = if (scanError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
        )
      }
      if (canShowScan) {
        Button(
          onClick = ::scanReport,
          enabled = canScan,
          modifier =
            Modifier.fillMaxWidth()
              .padding(horizontal = 16.dp, vertical = 10.dp)
              .testTag("experian_scan"),
        ) {
          Text(if (isScanning) "Scanning…" else "Scan Experian report")
        }
      }
    } else {
      Column(modifier = Modifier.weight(1f).padding(horizontal = 16.dp)) {
        Column(
          modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          scanMessage?.let { message ->
            Text(
              text = message,
              style = MaterialTheme.typography.bodySmall,
              color = if (scanError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          editors.forEachIndexed { index, editor ->
            ExperianAccountEditorCard(
              editor = editor,
              index = index,
              onChange = { changed -> editors = editors.toMutableList().also { it[index] = changed } },
            )
          }
        }
        Row(
          modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Button(
            onClick = ::scanReport,
            enabled = canScan,
            modifier = Modifier.weight(1f).testTag("experian_scan_again"),
          ) {
            Text("Scan again")
          }
          Button(
            onClick = {
              val accepted =
                editors.mapNotNull { editor ->
                  if (!editor.selected || editor.institutionName.isBlank()) return@mapNotNull null
                  val cents = parseImportBalance(editor.balanceInput) ?: return@mapNotNull null
                  ExperianAccountDraft(
                    institutionName = editor.institutionName.trim(),
                    category = editor.category,
                    balanceCents = cents,
                    sourceReportedAtEpochMs = editor.sourceReportedAtEpochMs,
                    accountLabel = editor.accountLabel.trim(),
                    externalAccountId = editor.externalAccountId,
                    rawInstitutionName = editor.rawInstitutionName,
                  )
                }
              if (accepted.isNotEmpty()) onImport(accepted)
            },
            enabled = validSelectedCount > 0,
            modifier = Modifier.weight(1f).testTag("experian_import_button"),
          ) {
            Text("Sync $validSelectedCount")
          }
        }
      }
    }
    val browserControlColors =
      IconButtonDefaults.iconButtonColors(
        contentColor = MaterialTheme.colorScheme.onSurface,
        disabledContentColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f),
      )
    Row(
      modifier =
        Modifier.fillMaxWidth()
          .padding(horizontal = 16.dp, vertical = 2.dp)
          .testTag("experian_browser_controls"),
      horizontalArrangement = Arrangement.SpaceEvenly,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      IconButton(
        onClick = { webViewRef.instance?.goBack() },
        enabled = canGoBack,
        colors = browserControlColors,
        modifier = Modifier.testTag("experian_browser_back"),
      ) {
        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
      }
      IconButton(
        onClick = { webViewRef.instance?.goForward() },
        enabled = canGoForward,
        colors = browserControlColors,
        modifier = Modifier.testTag("experian_browser_forward"),
      ) {
        Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = "Forward")
      }
      IconButton(
        onClick = { webViewRef.instance?.reload() },
        colors = browserControlColors,
        modifier = Modifier.testTag("experian_browser_reload"),
      ) {
        Icon(Icons.Rounded.Refresh, contentDescription = "Reload")
      }
      IconButton(
        onClick = onClose,
        colors = browserControlColors,
        modifier = Modifier.testTag("experian_import_close"),
      ) {
        Icon(Icons.Rounded.Close, contentDescription = "Close import")
      }
    }
    }
  }
}

@Composable
private fun ExperianAccountEditorCard(
  editor: ExperianAccountEditor,
  index: Int,
  onChange: (ExperianAccountEditor) -> Unit,
) {
  Card(modifier = Modifier.fillMaxWidth().testTag("experian_account_$index")) {
    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Checkbox(
          checked = editor.selected,
          onCheckedChange = { onChange(editor.copy(selected = it)) },
          modifier = Modifier.testTag("experian_account_selected_$index"),
        )
        Text(
          text = if (editor.existingBalanceCents != null) "Update existing account" else "Add new account",
          style = MaterialTheme.typography.titleSmall,
          modifier = Modifier.weight(1f),
        )
      }
      OutlinedTextField(
        value = editor.institutionName,
        onValueChange = { onChange(editor.copy(institutionName = it)) },
        label = { Text("Institution") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth().testTag("experian_institution_$index"),
      )
      OutlinedTextField(
        value = editor.accountLabel,
        onValueChange = { onChange(editor.copy(accountLabel = it)) },
        label = { Text("Account label") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth().testTag("experian_label_$index"),
      )
      OutlinedTextField(
        value = editor.balanceInput,
        onValueChange = { onChange(editor.copy(balanceInput = it)) },
        label = { Text("Balance") },
        prefix = { Text("$") },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        modifier = Modifier.fillMaxWidth().testTag("experian_balance_$index"),
      )
      Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        AccountCategory.entries.forEach { category ->
          FilterChip(
            selected = editor.category == category,
            onClick = { onChange(editor.copy(category = category)) },
            label = { Text(category.displayName) },
          )
        }
      }
      Text(
        text =
          editor.sourceReportedAtEpochMs?.let { "Experian last reported ${formatReportedDate(it)}" }
            ?: "Experian reported date not detected",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      editor.existingBalanceCents?.let { existingCents ->
        Text(
          text = "Synced account (current ${formatCurrencyCents(existingCents)})",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.primary,
        )
      }
    }
  }
}

private fun parseImportBalance(input: String): Long? {
  val parsed = CurrencyParser.parse(input) ?: return null
  return if (parsed.cents == Long.MIN_VALUE) null else abs(parsed.cents)
}

private fun normalizeInstitution(name: String): String =
  name.lowercase(Locale.ROOT).filter { it.isLetterOrDigit() }

private fun formatReportedDate(epochMs: Long): String =
  Instant.ofEpochMilli(epochMs)
    .atZone(ZoneOffset.UTC)
    .toLocalDate()
    .format(DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.US))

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

private tailrec fun Context.findActivity(): Activity? =
  when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
  }