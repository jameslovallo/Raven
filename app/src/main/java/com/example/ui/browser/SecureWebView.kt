package com.example.ui.browser

import android.annotation.SuppressLint
import android.content.Context
import android.net.Uri
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient

/**
 * A WebView configured for logging in to bank websites: JavaScript and DOM storage on (sites need
 * them), file/content access off, no mixed content, cookies persisted so sessions survive restarts.
 */
@SuppressLint("SetJavaScriptEnabled")
fun createSecureWebView(context: Context): WebView =
  WebView(context).apply {
    settings.javaScriptEnabled = true
    settings.domStorageEnabled = true
    settings.allowFileAccess = false
    settings.allowContentAccess = false
    settings.setGeolocationEnabled(false)
    settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
    settings.setSupportMultipleWindows(false)
    settings.javaScriptCanOpenWindowsAutomatically = false
    settings.builtInZoomControls = true
    settings.displayZoomControls = false
    val cookies = CookieManager.getInstance()
    cookies.setAcceptCookie(true)
    cookies.setAcceptThirdPartyCookies(this, true)
  }

/** Only http(s) pages may load inside the browser; other schemes (intent:, file:, ...) are blocked. */
fun isAllowedWebUrl(url: String?): Boolean {
  val scheme = url?.let { runCatching { Uri.parse(it).scheme }.getOrNull() }?.lowercase()
  return scheme == "https" || scheme == "http"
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
  private val onPageStarted: (String) -> Unit = {},
  private val onPageFinished: (WebView, String) -> Unit,
) : WebViewClient() {
  override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean =
    !isAllowedWebUrl(request.url.toString())

  override fun onPageStarted(view: WebView, url: String, favicon: android.graphics.Bitmap?) {
    onPageStarted(url)
  }

  override fun onPageFinished(view: WebView, url: String) {
    CookieManager.getInstance().flush()
    onPageFinished(view, url)
  }
}
