package com.example.ui.browser

import android.view.ViewGroup
import android.webkit.CookieManager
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
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.data.model.AccountItem
import com.example.data.model.InstitutionDestination
import com.example.data.model.InstitutionItem

private class WebViewRef {
  var instance: WebView? = null
}

/**
 * Full-screen in-app browser for an institution's website.
 */
@Composable
fun ManualBrowserScreen(
  account: AccountItem?,
  institution: InstitutionItem?,
  onClose: () -> Unit,
) {
  val focusManager = LocalFocusManager.current
  val lifecycleOwner = LocalLifecycleOwner.current
  val startUrl = (institution?.destination as? InstitutionDestination.Website)?.url
  val surfaceColorArgb = MaterialTheme.colorScheme.surface.toArgb()

  var urlField by remember(account?.id) { mutableStateOf(startUrl.orEmpty()) }
  var canGoBack by remember { mutableStateOf(false) }
  var canGoForward by remember { mutableStateOf(false) }
  var isLoading by remember { mutableStateOf(false) }
  var loadProgress by remember { mutableIntStateOf(0) }
  var webViewGeneration by remember(account?.id) { mutableIntStateOf(0) }
  var forceSoftwareLayer by remember(account?.id) { mutableStateOf(false) }
  var rendererCrashCount by remember(account?.id) { mutableIntStateOf(0) }
  var loadError by remember(account?.id) { mutableStateOf(false) }
  val webViewRef = remember { WebViewRef() }

  val currentUrlField by rememberUpdatedState(urlField)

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
        institution = institution,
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

      BrowserHint(
        text =
          when {
            loadError -> "Could not finish loading page. Tap Reload to try again."
            startUrl.isNullOrBlank() -> "Enter the institution website to continue."
            else -> "Sign in to your institution to view account details."
          },
        success = false,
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
      )
      }
    }
  }

}
