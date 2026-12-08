package com.example.ui.browser

import android.content.ClipboardManager
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebView
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.data.manual.BalanceLocator
import com.example.data.manual.BalanceLocatorBuilder
import com.example.data.manual.CapturedElement
import com.example.data.manual.CurrencyParser
import com.example.data.model.AccountItem
import com.example.data.model.formatCurrencyCents
import org.json.JSONObject

private class WebViewRef {
  var instance: WebView? = null
}

/**
 * Full-screen in-app browser for manual accounts. With [account] set it opens that account's saved
 * website and, when a balance location is saved, scrapes and updates the balance automatically
 * whenever the element containing the balance appears on the page.
 */
@Composable
fun ManualBrowserScreen(
  account: AccountItem?,
  manualAccounts: List<AccountItem>,
  onClose: () -> Unit,
  onCaptured: (ManualCapture) -> Unit,
  onBalanceDetected: (accountId: String, cents: Long) -> Unit,
) {
  val context = LocalContext.current
  val focusManager = LocalFocusManager.current
  val lifecycleOwner = LocalLifecycleOwner.current
  val mainHandler = remember { Handler(Looper.getMainLooper()) }
  val startUrl = account?.manualSourceUrl
  val locator = remember(account?.balanceLocator) { BalanceLocator.fromJson(account?.balanceLocator) }
  val surfaceColorArgb = MaterialTheme.colorScheme.surface.toArgb()

  var urlField by remember(account?.id) { mutableStateOf(startUrl.orEmpty()) }
  var canGoBack by remember { mutableStateOf(false) }
  var canGoForward by remember { mutableStateOf(false) }
  var isLoading by remember { mutableStateOf(false) }
  var loadProgress by remember { mutableIntStateOf(0) }
  var wandArmed by remember { mutableStateOf(false) }
  var pending by remember { mutableStateOf<PendingCapture?>(null) }
  var detectedCents by remember(account?.id) { mutableStateOf<Long?>(null) }
  var webViewGeneration by remember(account?.id) { mutableIntStateOf(0) }
  var forceSoftwareLayer by remember(account?.id) { mutableStateOf(false) }
  var rendererCrashCount by remember(account?.id) { mutableIntStateOf(0) }
  var loadError by remember(account?.id) { mutableStateOf(false) }
  val webViewRef = remember { WebViewRef() }

  val currentAccount by rememberUpdatedState(account)
  val currentWandArmed by rememberUpdatedState(wandArmed)
  val currentPending by rememberUpdatedState(pending)
  val currentLocator by rememberUpdatedState(locator)
  val currentUrlField by rememberUpdatedState(urlField)

  fun handleCapturedJson(json: String) {
    if (currentPending != null) return
    val obj = runCatching { JSONObject(json) }.getOrNull() ?: return
    val copied = obj.optString("copiedText").trim()
    val view = webViewRef.instance ?: return
    if (copied.isEmpty()) {
      mainHandler.postDelayed({
        if (currentWandArmed && currentPending == null) {
          val clip = readClipboardText(context)
          if (!clip.isNullOrBlank()) {
            runCatching { view.evaluateJavascript(ManualBrowserScripts.findByText(clip), null) }
          }
        }
      }, 250)
      return
    }
    val element =
      if (obj.optBoolean("notFound")) {
        null
      } else {
        val attrs = obj.optJSONObject("attributes")
        CapturedElement(
          tag = obj.optString("tag"),
          id = obj.optString("id").takeIf { it.isNotBlank() && it != "null" },
          attributes = attrs?.keys()?.asSequence()?.associateWith { attrs.optString(it) }.orEmpty(),
          cssPath = obj.optString("cssPath").takeIf { it.isNotBlank() },
          labelText = obj.optString("labelText").takeIf { it.isNotBlank() && it != "null" },
          copiedText = copied,
          pageUrl = obj.optString("pageUrl"),
        )
      }
    wandArmed = false
    pending =
      PendingCapture(
        pageUrl = obj.optString("pageUrl").ifBlank { view.url.orEmpty() },
        pageTitle = view.title.orEmpty(),
        locator = element?.let { BalanceLocatorBuilder.build(it) },
        copiedText = copied,
      )
  }

  val bridge = remember {
    object {
      @JavascriptInterface
      fun onCopied(json: String) {
        mainHandler.post {
          if (currentWandArmed && currentPending == null) {
            handleCapturedJson(json)
          }
        }
      }

      @JavascriptInterface
      fun onBalanceText(text: String) {
        mainHandler.post {
          val target = currentAccount ?: return@post
          val cents = CurrencyParser.parseCents(text) ?: return@post
          detectedCents = cents
          onBalanceDetected(target.id, cents)
        }
      }

      @JavascriptInterface fun onBalanceNotFound() = Unit

      @JavascriptInterface fun onSetupToken(token: String) = Unit
    }
  }

  DisposableEffect(lifecycleOwner) {
    val observer =
      LifecycleEventObserver { _, event ->
        val view = webViewRef.instance ?: return@LifecycleEventObserver
        when (event) {
          Lifecycle.Event.ON_PAUSE -> runCatching { view.onPause() }
          Lifecycle.Event.ON_RESUME ->
            runCatching {
              view.onResume()
              view.invalidate()
            }
          else -> Unit
        }
      }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
  }

  DisposableEffect(wandArmed) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    val listener =
      ClipboardManager.OnPrimaryClipChangedListener {
        if (!currentWandArmed || currentPending != null) return@OnPrimaryClipChangedListener
        mainHandler.postDelayed({
          if (currentWandArmed && currentPending == null) {
            val clip = readClipboardText(context)
            if (!clip.isNullOrBlank()) {
              runCatching {
                webViewRef.instance?.evaluateJavascript(ManualBrowserScripts.findByText(clip), null)
              }
            }
          }
        }, 400)
      }
    if (wandArmed) clipboard.addPrimaryClipChangedListener(listener)
    onDispose { clipboard.removePrimaryClipChangedListener(listener) }
  }

  LaunchedEffect(locator, webViewGeneration) {
    val saved = locator ?: return@LaunchedEffect
    val view = webViewRef.instance ?: return@LaunchedEffect
    if (!view.url.isNullOrBlank() && (saved.selectors.isNotEmpty() || saved.labelText != null)) {
      runCatching { view.evaluateJavascript(ManualBrowserScripts.locate(saved.toJson()), null) }
    }
  }

  BackHandler {
    val view = webViewRef.instance
    if (view != null && view.canGoBack()) {
      view.goBack()
    } else {
      onClose()
    }
  }

  Surface(
    modifier = Modifier.fillMaxSize(),
    color = MaterialTheme.colorScheme.surface,
    contentColor = MaterialTheme.colorScheme.onSurface,
  ) {
    Box(modifier = Modifier.fillMaxSize()) {
      Box(
        modifier =
          Modifier.fillMaxSize()
            .clickable(
              interactionSource = remember { MutableInteractionSource() },
              indication = null,
              onClick = {},
            )
      )
      Column(modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
      BrowserToolbar(
        account = account,
      )

      OutlinedTextField(
        value = urlField,
        onValueChange = { urlField = it },
        placeholder = { Text("Enter website, e.g. mybank.com") },
        singleLine = true,
        shape = RoundedCornerShape(16.dp),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go),
        keyboardActions =
          KeyboardActions(
            onGo = {
              focusManager.clearFocus()
              normalizeTypedUrl(urlField)?.let { target ->
                loadError = false
                if (rendererCrashCount >= 2) {
                  rendererCrashCount = 0
                  webViewGeneration++
                } else {
                  webViewRef.instance?.loadUrl(target)
                }
              }
            }
          ),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp).testTag("browser_url_bar"),
      )

      if (isLoading) {
        LinearProgressIndicator(
          progress = { (loadProgress / 100f).coerceIn(0.05f, 1f) },
          modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
        )
      }

      val detected = detectedCents
      BrowserHint(
        text =
          when {
            loadError -> "Could not finish loading page. Tap Reload to try again."
            wandArmed -> "Tap a balance on the page, or select and copy it."
            detected != null -> "Balance updated: ${formatCurrencyCents(detected)}"
            account != null && startUrl.isNullOrBlank() ->
              "Enter the website, sign in, then tap the wand to select your balance."
            account != null && locator == null ->
              "Sign in, tap the wand, then tap your balance."
            account != null -> "Sign in if needed; your balance updates automatically."
            else -> "Sign in, tap the wand, then tap your balance."
          },
        success = detected != null && !wandArmed && !loadError,
      )

      if (rendererCrashCount >= 2) {
        Column(
          modifier = Modifier.fillMaxWidth().weight(1f).padding(24.dp),
          verticalArrangement = Arrangement.Center,
          horizontalAlignment = Alignment.CenterHorizontally,
        ) {
          Text(
            text = "Web page renderer stopped responding.",
            style = MaterialTheme.typography.titleMedium,
          )
          Spacer(modifier = Modifier.height(12.dp))
          Button(
            onClick = {
              rendererCrashCount = 0
              forceSoftwareLayer = true
              webViewGeneration++
            }
          ) {
            Text("Reload page")
          }
        }
      } else {
        key(account?.id, webViewGeneration) {
          val initialLoadUrl =
            remember(account?.id, webViewGeneration) {
              (normalizeTypedUrl(currentUrlField) ?: startUrl)?.takeIf { isAllowedWebUrl(it) }
            }
          AndroidView(
            modifier = Modifier.fillMaxWidth().weight(1f).testTag("manual_browser_webview"),
            factory = { ctx ->
              val container =
                FrameLayout(ctx).apply {
                  layoutParams =
                    ViewGroup.LayoutParams(
                      ViewGroup.LayoutParams.MATCH_PARENT,
                      ViewGroup.LayoutParams.MATCH_PARENT,
                    )
                  setBackgroundColor(surfaceColorArgb)
                }
              val webView =
                createSecureWebView(ctx, forceSoftwareLayer = forceSoftwareLayer).apply {
                  addJavascriptInterface(bridge, ManualBrowserScripts.BRIDGE_NAME)
                  webChromeClient =
                    createSecureWebChromeClient(
                      onProgressChanged = { progress ->
                        loadProgress = progress
                        if (progress >= 100) {
                          isLoading = false
                          if (webViewRef.instance === this) {
                            canGoBack = canGoBack()
                            canGoForward = canGoForward()
                          }
                        }
                      }
                    )
                  webViewClient =
                    SecureWebViewClient(
                      onPageStarted = { url ->
                        isLoading = true
                        loadError = false
                        loadProgress = 10
                        urlField = url
                      },
                      onPageFinished = { view, url ->
                        isLoading = false
                        loadProgress = 100
                        urlField = url
                        canGoBack = view.canGoBack()
                        canGoForward = view.canGoForward()
                        if (currentWandArmed) {
                          runCatching { view.evaluateJavascript(ManualBrowserScripts.CAPTURE, null) }
                        }
                        currentLocator?.let { saved ->
                          if (saved.selectors.isNotEmpty() || saved.labelText != null) {
                            runCatching {
                              view.evaluateJavascript(ManualBrowserScripts.locate(saved.toJson()), null)
                            }
                          }
                        }
                      },
                      onPageError = { view ->
                        isLoading = false
                        loadError = true
                        canGoBack = view.canGoBack()
                        canGoForward = view.canGoForward()
                      },
                      onRenderProcessGone = {
                        webViewRef.instance = null
                        isLoading = false
                        rendererCrashCount += 1
                        if (rendererCrashCount < 2) {
                          forceSoftwareLayer = true
                          webViewGeneration += 1
                        }
                      },
                    )
                  webViewRef.instance = this
                  initialLoadUrl?.let { loadUrl(it) }
                }
              container.addView(webView)
              container
            },
            onRelease = { container ->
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
      }

      BrowserControls(
        canGoBack = canGoBack,
        canGoForward = canGoForward,
        wandArmed = wandArmed,
        onClose = onClose,
        onBack = { webViewRef.instance?.goBack() },
        onForward = { webViewRef.instance?.goForward() },
        onReload = {
          if (rendererCrashCount >= 2) {
            rendererCrashCount = 0
            webViewGeneration++
          } else {
            webViewRef.instance?.reload()
          }
        },
        onToggleWand = {
          val nextArmed = !wandArmed
          wandArmed = nextArmed
          val script =
            if (nextArmed) ManualBrowserScripts.CAPTURE else ManualBrowserScripts.DISARM_CAPTURE
          runCatching { webViewRef.instance?.evaluateJavascript(script, null) }
        },
      )
      }
    }
  }

  pending?.let { capture ->
    CaptureDialog(
      capture = capture,
      account = account,
      manualAccounts = manualAccounts,
      onDismiss = { pending = null },
      onConfirm = { cents, target ->
        onCaptured(
          ManualCapture(
            pageUrl = capture.pageUrl,
            locator = capture.locator,
            balanceCents = cents,
            target = target,
          )
        )
        pending = null
        detectedCents = cents
      },
    )
  }
}
