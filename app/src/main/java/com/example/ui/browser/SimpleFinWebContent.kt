package com.example.ui.browser

import android.content.ClipboardManager
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Base64
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebView
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import java.nio.charset.StandardCharsets

const val SIMPLEFIN_CREATE_URL = "https://bridge.simplefin.org/simplefin/create"

private val SETUP_TOKEN = Regex("aHR0cHM6Ly[A-Za-z0-9+/=]{16,}")

/** Returns [text]'s SimpleFIN setup token if it contains one (base64 of an https claim URL). */
fun extractSimpleFinSetupToken(text: String?): String? {
  val candidate = text?.let { SETUP_TOKEN.find(it)?.value } ?: return null
  val decoded =
    runCatching { String(Base64.decode(candidate, Base64.DEFAULT), StandardCharsets.UTF_8) }.getOrNull()
  return candidate.takeIf { decoded?.startsWith("https://") == true }
}

/**
 * The SimpleFIN Bridge site inside the connect sheet. When a setup token appears on the page or is
 * copied, it is passed to [onToken] automatically; a paste field is kept as a fallback.
 */
@Composable
fun SimpleFinWebContent(
  webViewHolder: (WebView?) -> Unit,
  isSyncing: Boolean,
  onToken: (String) -> Unit,
) {
  val context = LocalContext.current
  val mainHandler = remember { Handler(Looper.getMainLooper()) }
  var tokenField by remember { mutableStateOf("") }
  var loading by remember { mutableStateOf(true) }
  var delivered by remember { mutableStateOf(false) }
  val currentOnToken by rememberUpdatedState(onToken)

  fun deliver(raw: String?) {
    val token = extractSimpleFinSetupToken(raw) ?: return
    if (delivered) return
    delivered = true
    currentOnToken(token)
  }

  val bridge = remember {
    object {
      @JavascriptInterface
      fun onSetupToken(token: String) {
        mainHandler.post { deliver(token) }
      }

      @JavascriptInterface fun onCopied(json: String) = Unit

      @JavascriptInterface fun onBalanceText(text: String) = Unit

      @JavascriptInterface fun onBalanceNotFound() = Unit
    }
  }

  DisposableEffect(Unit) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    val listener =
      ClipboardManager.OnPrimaryClipChangedListener {
        mainHandler.post { deliver(readClipboardText(context)) }
      }
    clipboard.addPrimaryClipChangedListener(listener)
    onDispose {
      clipboard.removePrimaryClipChangedListener(listener)
      CookieManager.getInstance().flush()
      webViewHolder(null)
    }
  }

  Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
    if (loading || isSyncing) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
    AndroidView(
      modifier = Modifier.fillMaxWidth().height(460.dp).testTag("simplefin_webview"),
      factory = { ctx ->
        createSecureWebView(ctx).apply {
          addJavascriptInterface(bridge, ManualBrowserScripts.BRIDGE_NAME)
          webViewClient =
            SecureWebViewClient(
              onPageStarted = { loading = true },
              onPageFinished = { view, _ ->
                loading = false
                view.evaluateJavascript(ManualBrowserScripts.SIMPLEFIN_TOKEN_WATCH, null)
              },
            )
          loadUrl(SIMPLEFIN_CREATE_URL)
          webViewHolder(this)
        }
      },
      onRelease = { it.destroy() },
    )
    Text(
      text = "Create a setup token above and Raven will pick it up automatically, or paste it here.",
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    OutlinedTextField(
      value = tokenField,
      onValueChange = { tokenField = it },
      label = { Text("SimpleFIN Setup Token") },
      singleLine = true,
      shape = RoundedCornerShape(16.dp),
      modifier = Modifier.fillMaxWidth().testTag("simplefin_token_input"),
    )
    Button(
      onClick = { onToken(tokenField.trim()) },
      enabled = tokenField.isNotBlank() && !isSyncing,
      shape = RoundedCornerShape(18.dp),
      modifier = Modifier.fillMaxWidth().height(52.dp).testTag("simplefin_connect_button"),
    ) {
      Text("Connect")
    }
  }
}
