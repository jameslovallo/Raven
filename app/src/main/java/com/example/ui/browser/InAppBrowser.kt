package com.example.ui.browser

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebView
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner

@Stable
class InAppBrowserController {
  var webView: WebView? = null
    internal set
  var currentUrl: String by mutableStateOf("")
    internal set
  var canGoBack: Boolean by mutableStateOf(false)
    internal set
  var canGoForward: Boolean by mutableStateOf(false)
    internal set
  var isLoading: Boolean by mutableStateOf(true)
    internal set
  internal var generation: Int by mutableIntStateOf(0)

  fun goBack() {
    webView?.goBack()
  }

  fun goForward() {
    webView?.goForward()
  }

  fun reload() {
    webView?.reload()
  }

  fun loadUrl(url: String) {
    if (isAllowedWebUrl(url)) {
      webView?.loadUrl(url)
    }
  }

  fun evaluateJavascript(script: String, onResult: ((String?) -> Unit)? = null) {
    val activeView = webView ?: return
    runCatching {
      activeView.evaluateJavascript(script) { value ->
        if (webView === activeView) {
          onResult?.invoke(value)
        }
      }
    }
  }

  internal fun syncNavigationState(view: WebView?, url: String? = null) {
    canGoBack = view?.canGoBack() == true
    canGoForward = view?.canGoForward() == true
    val resolvedUrl = url?.takeIf { it.isNotBlank() } ?: view?.url.orEmpty()
    if (resolvedUrl.isNotBlank()) {
      currentUrl = resolvedUrl
    }
  }

  internal fun handleRenderProcessGone() {
    webView = null
    isLoading = false
    generation++
  }
}

@Composable
fun InAppBrowserView(
  initialUrl: String,
  controller: InAppBrowserController,
  onClose: () -> Unit,
  modifier: Modifier = Modifier,
  compactWebView: Boolean = false,
  webViewTag: String = "in_app_browser_webview",
  controlsTag: String = "in_app_browser_controls",
  backTag: String = "in_app_browser_back",
  forwardTag: String = "in_app_browser_forward",
  reloadTag: String = "in_app_browser_reload",
  closeTag: String = "in_app_browser_close",
  onConfigureWebView: (WebView) -> Unit = {},
  onPageStarted: (String) -> Unit = {},
  onPageFinished: (WebView, String) -> Unit = { _, _ -> },
  onPageError: (WebView) -> Unit = {},
  onUrlChanged: (WebView, String) -> Unit = { _, _ -> },
  onRenderProcessGone: () -> Unit = {},
  onLifecyclePause: (WebView) -> Unit = {},
  onLifecycleResume: (WebView) -> Unit = {},
  onDisposeBrowser: () -> Unit = {},
  topBanner: (@Composable ColumnScope.() -> Unit)? = null,
  bottomContent: @Composable ColumnScope.() -> Unit = {},
) {
  val lifecycleOwner = LocalLifecycleOwner.current

  DisposableEffect(lifecycleOwner) {
    val observer =
      LifecycleEventObserver { _, event ->
        val webView = controller.webView ?: return@LifecycleEventObserver
        when (event) {
          Lifecycle.Event.ON_PAUSE -> {
            onLifecyclePause(webView)
            runCatching { webView.onPause() }
          }
          Lifecycle.Event.ON_RESUME ->
            runCatching {
              webView.onResume()
              webView.invalidate()
              onLifecycleResume(webView)
            }
          else -> Unit
        }
      }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose {
      lifecycleOwner.lifecycle.removeObserver(observer)
      onDisposeBrowser()
    }
  }

  BackHandler {
    val webView = controller.webView
    if (webView?.canGoBack() == true) webView.goBack() else onClose()
  }

  Surface(
    modifier = modifier.fillMaxSize(),
    color = MaterialTheme.colorScheme.surface,
    contentColor = MaterialTheme.colorScheme.onSurface,
  ) {
    Column(
      modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing),
    ) {
      if (controller.isLoading) {
        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
      }

      if (topBanner != null) {
        topBanner()
      }

      key(controller.generation) {
        AndroidView(
          modifier =
            Modifier.fillMaxWidth()
              .weight(if (compactWebView) 0.55f else 1f)
              .testTag(webViewTag),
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
            onConfigureWebView(webView)
            webView.webChromeClient =
              createSecureWebChromeClient { progress ->
                if (progress >= 100) {
                  controller.isLoading = false
                  controller.syncNavigationState(controller.webView)
                }
              }
            webView.webViewClient =
              SecureWebViewClient(
                onPageStarted = { url ->
                  controller.currentUrl = url
                  controller.isLoading = true
                  onPageStarted(url)
                },
                onPageFinished = { view, url ->
                  controller.isLoading = false
                  controller.syncNavigationState(view, url)
                  onPageFinished(view, url)
                },
                onPageError = { view ->
                  controller.isLoading = false
                  controller.syncNavigationState(view)
                  onPageError(view)
                },
                onRenderProcessGone = {
                  onRenderProcessGone()
                  controller.handleRenderProcessGone()
                },
                onUrlChanged = { view, url ->
                  controller.syncNavigationState(view, url)
                  onUrlChanged(view, url)
                },
              )
            controller.webView = webView
            if (isAllowedWebUrl(initialUrl)) {
              webView.loadUrl(initialUrl)
            }
            container.addView(webView)
            container
          },
          onRelease = { container ->
            onDisposeBrowser()
            val webView = controller.webView ?: (container.getChildAt(0) as? WebView)
            controller.webView = null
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

      bottomContent()

      val browserControlColors =
        IconButtonDefaults.iconButtonColors(
          contentColor = MaterialTheme.colorScheme.onSurface,
          disabledContentColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f),
        )
      Row(
        modifier =
          Modifier.fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 2.dp)
            .testTag(controlsTag),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        IconButton(
          onClick = { controller.goBack() },
          enabled = controller.canGoBack,
          colors = browserControlColors,
          modifier = Modifier.testTag(backTag),
        ) {
          Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
        }
        IconButton(
          onClick = { controller.goForward() },
          enabled = controller.canGoForward,
          colors = browserControlColors,
          modifier = Modifier.testTag(forwardTag),
        ) {
          Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = "Forward")
        }
        IconButton(
          onClick = { controller.reload() },
          colors = browserControlColors,
          modifier = Modifier.testTag(reloadTag),
        ) {
          Icon(Icons.Rounded.Refresh, contentDescription = "Reload")
        }
        IconButton(
          onClick = onClose,
          colors = browserControlColors,
          modifier = Modifier.testTag(closeTag),
        ) {
          Icon(Icons.Rounded.Close, contentDescription = "Close browser")
        }
      }
    }
  }
}

internal tailrec fun Context.findActivity(): Activity? =
  when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
  }
