package com.example.ui.browser

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import android.net.http.SslError
import android.os.Build
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.RenderProcessGoneDetail
import android.webkit.SslErrorHandler
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient

internal fun isEmulatorEnvironment(): Boolean =
  Build.FINGERPRINT.startsWith("generic") ||
    Build.FINGERPRINT.startsWith("unknown") ||
    Build.MODEL.contains("google_sdk") ||
    Build.MODEL.contains("Emulator") ||
    Build.MODEL.contains("Android SDK built for") ||
    Build.HARDWARE.contains("goldfish") ||
    Build.HARDWARE.contains("ranchu")

/**
 * A WebView configured for logging in to bank websites: JavaScript and DOM storage on (sites need
 * them), file/content access off, no mixed content, cookies persisted so sessions survive restarts.
 */
@SuppressLint("SetJavaScriptEnabled")
fun createSecureWebView(
  context: Context,
  forceSoftwareLayer: Boolean = false,
): WebView =
  WebView(context).apply {
    layoutParams =
      ViewGroup.LayoutParams(
        ViewGroup.LayoutParams.MATCH_PARENT,
        ViewGroup.LayoutParams.MATCH_PARENT,
      )
    setBackgroundColor(Color.WHITE)
    isFocusable = true
    isFocusableInTouchMode = true
    if (forceSoftwareLayer || isEmulatorEnvironment()) {
      setLayerType(View.LAYER_TYPE_SOFTWARE, null)
    }
    settings.javaScriptEnabled = true
    settings.domStorageEnabled = true
    settings.allowFileAccess = false
    settings.allowContentAccess = false
    settings.setGeolocationEnabled(false)
    settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
    settings.setSupportMultipleWindows(false)
    settings.javaScriptCanOpenWindowsAutomatically = true
    settings.useWideViewPort = true
    settings.loadWithOverviewMode = true
    settings.builtInZoomControls = true
    settings.displayZoomControls = false
    runCatching {
      val cookies = CookieManager.getInstance()
      cookies.setAcceptCookie(true)
      cookies.setAcceptThirdPartyCookies(this, true)
    }
  }

/** Only http(s) pages may load as entry URLs inside the browser. */
fun isAllowedWebUrl(url: String?): Boolean {
  val scheme = url?.let { runCatching { Uri.parse(it).scheme }.getOrNull() }?.lowercase()
  return scheme == "https" || scheme == "http"
}

/** Permitted navigations inside an already-open WebView (includes `about:blank` for SSO frames). */
fun isAllowedNavigationUrl(url: String?): Boolean {
  if (url.isNullOrBlank()) return false
  if (url.equals("about:blank", ignoreCase = true)) return true
  return isAllowedWebUrl(url)
}

/** Turns what the user typed in the URL bar into a loadable https URL. */
fun normalizeTypedUrl(input: String): String? {
  val text = input.trim()
  if (text.isEmpty()) return null
  if (text.startsWith("https://", ignoreCase = true) || text.startsWith("http://", ignoreCase = true)) {
    return text
  }
  if (text.contains(' ') || !text.contains('.')) return null
  return "https://$text"
}

open class SecureWebViewClient(
  onPageStarted: (String) -> Unit = {},
  onPageFinished: (WebView, String) -> Unit,
  onPageError: (WebView) -> Unit = {},
  onRenderProcessGone: (didCrash: Boolean) -> Unit = {},
  onUrlChanged: (WebView, String) -> Unit = { _, _ -> },
) : WebViewClient() {
  private val onPageStartedCallback = onPageStarted
  private val onPageFinishedCallback = onPageFinished
  private val onPageErrorCallback = onPageError
  private val onRenderProcessGoneCallback = onRenderProcessGone
  private val onUrlChangedCallback = onUrlChanged

  override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
    val target = request?.url?.toString()
    return !isAllowedNavigationUrl(target)
  }

  override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
    if (!url.isNullOrBlank() && isAllowedWebUrl(url)) {
      onPageStartedCallback(url)
    }
  }

  override fun onPageCommitVisible(view: WebView?, url: String?) {
    if (view != null && !url.isNullOrBlank()) {
      onPageFinishedCallback(view, url)
    }
  }

  override fun onPageFinished(view: WebView?, url: String?) {
    runCatching { CookieManager.getInstance().flush() }
    if (view != null && !url.isNullOrBlank()) {
      onPageFinishedCallback(view, url)
    }
  }

  override fun doUpdateVisitedHistory(view: WebView?, url: String?, isReload: Boolean) {
    super.doUpdateVisitedHistory(view, url, isReload)
    if (view != null && !url.isNullOrBlank() && isAllowedWebUrl(url)) {
      onUrlChangedCallback(view, url)
    }
  }

  override fun onReceivedError(
    view: WebView?,
    request: WebResourceRequest?,
    error: WebResourceError?,
  ) {
    if (view != null && request?.isForMainFrame == true) {
      onPageErrorCallback(view)
    }
  }

  override fun onReceivedSslError(
    view: WebView?,
    handler: SslErrorHandler?,
    error: SslError?,
  ) {
    handler?.cancel()
    if (view != null) {
      onPageErrorCallback(view)
    }
  }

  override fun onRenderProcessGone(
    view: WebView?,
    detail: RenderProcessGoneDetail?,
  ): Boolean {
    view?.let { deadView ->
      (deadView.parent as? ViewGroup)?.removeView(deadView)
      runCatching { deadView.destroy() }
    }
    val crashed =
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) detail?.didCrash() == true else true
    onRenderProcessGoneCallback(crashed)
    return true
  }
}

fun createSecureWebChromeClient(
  onProgressChanged: (Int) -> Unit,
): WebChromeClient =
  object : WebChromeClient() {
    override fun onProgressChanged(view: WebView?, newProgress: Int) {
      onProgressChanged(newProgress)
    }
  }
