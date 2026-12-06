package com.example.ui.browser

import android.content.ClipboardManager
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebView
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledIconToggleButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.data.manual.BalanceLocator
import com.example.data.manual.BalanceLocatorBuilder
import com.example.data.manual.CapturedElement
import com.example.data.manual.CurrencyParser
import com.example.data.model.AccountCategory
import com.example.data.model.AccountItem
import com.example.data.model.formatCurrencyCents
import org.json.JSONObject

/** What the user chose to do with a balance captured with the magic wand. */
sealed interface ManualCaptureTarget {
  data class NewAccount(
    val institutionName: String,
    val accountLabel: String,
    val category: AccountCategory,
  ) : ManualCaptureTarget

  data class Existing(val accountId: String) : ManualCaptureTarget
}

data class ManualCapture(
  val pageUrl: String,
  /** Null when the copied text could not be located in the page (no automatic updates). */
  val locator: BalanceLocator?,
  val balanceCents: Long,
  val target: ManualCaptureTarget,
)

private data class PendingCapture(
  val pageUrl: String,
  val pageTitle: String,
  val locator: BalanceLocator?,
  val copiedText: String,
)

/**
 * Full-screen in-app browser for manual accounts. With [account] set it opens that account's saved
 * website and, when a balance location is saved, reads and updates the balance after every page load.
 * The magic wand captures a new balance location from the next text the user copies.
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
  val mainHandler = remember { Handler(Looper.getMainLooper()) }
  val startUrl = account?.manualSourceUrl
  val locator = remember(account?.balanceLocator) { BalanceLocator.fromJson(account?.balanceLocator) }

  var urlField by remember { mutableStateOf(startUrl.orEmpty()) }
  var canGoBack by remember { mutableStateOf(false) }
  var canGoForward by remember { mutableStateOf(false) }
  var isLoading by remember { mutableStateOf(false) }
  var wandArmed by remember { mutableStateOf(false) }
  var pending by remember { mutableStateOf<PendingCapture?>(null) }
  var detectedCents by remember { mutableStateOf<Long?>(null) }
  var webView by remember { mutableStateOf<WebView?>(null) }
  var awaitingCopy by remember { mutableStateOf(false) }

  val currentAccount by rememberUpdatedState(account)
  val currentWandArmed by rememberUpdatedState(wandArmed)

  fun handleCapturedJson(json: String) {
    val obj = runCatching { JSONObject(json) }.getOrNull() ?: return
    val copied = obj.optString("copiedText").trim()
    val view = webView ?: return
    if (copied.isEmpty()) {
      // Copy buttons often use the clipboard API without a selection; read the clipboard instead.
      mainHandler.postDelayed({
        val clip = readClipboardText(context)
        if (!clip.isNullOrBlank()) view.evaluateJavascript(ManualBrowserScripts.findByText(clip), null)
      }, 250)
      return
    }
    awaitingCopy = false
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
        mainHandler.post { if (currentWandArmed) handleCapturedJson(json) }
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

  // Fallback for copies that don't fire a DOM copy event (e.g. long-press menu in some sites).
  DisposableEffect(wandArmed) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    val listener =
      ClipboardManager.OnPrimaryClipChangedListener {
        if (!wandArmed || pending != null) return@OnPrimaryClipChangedListener
        mainHandler.postDelayed({
          if (wandArmed && pending == null) {
            val clip = readClipboardText(context)
            if (!clip.isNullOrBlank()) webView?.evaluateJavascript(ManualBrowserScripts.findByText(clip), null)
          }
        }, 400)
      }
    if (wandArmed) clipboard.addPrimaryClipChangedListener(listener)
    onDispose { clipboard.removePrimaryClipChangedListener(listener) }
  }

  DisposableEffect(Unit) {
    onDispose {
      CookieManager.getInstance().flush()
      webView?.destroy()
    }
  }

  // Drawn in the activity window (not a Dialog) so the edge-to-edge window insets are reported
  // correctly: the top bar sits below the status bar, the page ends above the navigation bar, and the
  // IME is accounted for. System bar icon colours follow the app theme, same as the dashboard.
  BackHandler {
    val view = webView
    if (view != null && view.canGoBack()) view.goBack() else onClose()
  }
  Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
    Column(modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
      Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        IconButton(onClick = onClose, modifier = Modifier.testTag("browser_close")) {
          Icon(Icons.Rounded.Close, contentDescription = "Close")
        }
        IconButton(onClick = { webView?.goBack() }, enabled = canGoBack) {
          Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
        }
        IconButton(onClick = { webView?.goForward() }, enabled = canGoForward) {
          Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = "Forward")
        }
        IconButton(onClick = { webView?.reload() }) {
          Icon(Icons.Rounded.Refresh, contentDescription = "Reload")
        }
        Spacer(modifier = Modifier.weight(1f))
        FilledIconToggleButton(
          checked = wandArmed,
          onCheckedChange = { armed ->
            wandArmed = armed
            awaitingCopy = armed
            if (armed) webView?.evaluateJavascript(ManualBrowserScripts.CAPTURE, null)
          },
          modifier = Modifier.testTag("browser_magic_wand"),
        ) {
          Icon(Icons.Rounded.AutoFixHigh, contentDescription = "Capture balance")
        }
      }
      OutlinedTextField(
        value = urlField,
        onValueChange = { urlField = it },
        placeholder = { Text("Enter website, e.g. mybank.com") },
        singleLine = true,
        shape = RoundedCornerShape(16.dp),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go),
        keyboardActions =
          KeyboardActions(onGo = { normalizeTypedUrl(urlField)?.let { webView?.loadUrl(it) } }),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp).testTag("browser_url_bar"),
      )
      if (isLoading) {
        LinearProgressIndicator(modifier = Modifier.fillMaxWidth().padding(top = 6.dp))
      }
      BrowserHint(
        text =
          when {
            wandArmed -> "Select your balance on the page and copy it."
            detectedCents != null ->
              "Balance updated: ${formatCurrencyCents(detectedCents!!)}"
            account != null && startUrl.isNullOrBlank() ->
              "Enter the website for ${account.accountLabel.ifBlank { account.institutionName }}, log in, then tap the wand and copy your balance."
            account != null && locator == null ->
              "Log in, then tap the wand and copy your balance so Raven can read it next time."
            account != null -> "Log in if needed. Raven will read your balance automatically."
            else -> "Go to your account's website and log in, then tap the wand and copy your balance."
          },
        success = detectedCents != null && !wandArmed,
      )
      AndroidView(
        modifier = Modifier.fillMaxWidth().weight(1f),
        factory = { ctx ->
          createSecureWebView(ctx).apply {
            addJavascriptInterface(bridge, ManualBrowserScripts.BRIDGE_NAME)
            webViewClient =
              SecureWebViewClient(
                onPageStarted = { url ->
                  isLoading = true
                  urlField = url
                },
                onPageFinished = { view, url ->
                  isLoading = false
                  urlField = url
                  canGoBack = view.canGoBack()
                  canGoForward = view.canGoForward()
                  if (currentWandArmed) view.evaluateJavascript(ManualBrowserScripts.CAPTURE, null)
                  if (locator != null && (locator.selectors.isNotEmpty() || locator.labelText != null)) {
                    view.evaluateJavascript(ManualBrowserScripts.locate(locator.toJson()), null)
                  }
                },
              )
            startUrl?.takeIf { isAllowedWebUrl(it) }?.let { loadUrl(it) }
            webView = this
          }
        },
      )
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

@Composable
private fun BrowserHint(text: String, success: Boolean) {
  Surface(
    color =
      if (success) MaterialTheme.colorScheme.primaryContainer
      else MaterialTheme.colorScheme.surfaceContainerHigh,
    shape = RoundedCornerShape(12.dp),
    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
  ) {
    Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
      if (success) {
        Icon(
          Icons.Rounded.CheckCircle,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.primary,
          modifier = Modifier.size(18.dp),
        )
        Spacer(modifier = Modifier.width(8.dp))
      }
      Text(text = text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.testTag("browser_hint"))
    }
  }
}

@Composable
private fun CaptureDialog(
  capture: PendingCapture,
  account: AccountItem?,
  manualAccounts: List<AccountItem>,
  onDismiss: () -> Unit,
  onConfirm: (cents: Long, target: ManualCaptureTarget) -> Unit,
) {
  val parsed = remember(capture.copiedText) { CurrencyParser.parse(capture.copiedText) }
  var amountInput by remember {
    mutableStateOf(parsed?.let { String.format(java.util.Locale.US, "%.2f", it.cents / 100.0) }.orEmpty())
  }
  var attachToId by remember { mutableStateOf(account?.id) }
  val host = remember(capture.pageUrl) { runCatching { java.net.URI(capture.pageUrl).host }.getOrNull().orEmpty().removePrefix("www.") }
  var institutionName by remember { mutableStateOf(capture.pageTitle.take(40).ifBlank { host }) }
  var accountLabel by remember { mutableStateOf("") }
  var category by remember { mutableStateOf(AccountCategory.CHECKING) }
  val cents = amountInput.trim().toDoubleOrNull()?.let { kotlin.math.round(kotlin.math.abs(it) * 100).toLong() }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Use this as the balance?") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.imePadding()) {
        OutlinedTextField(
          value = amountInput,
          onValueChange = { amountInput = it },
          label = { Text("Balance") },
          prefix = { Text("$") },
          singleLine = true,
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
          modifier = Modifier.fillMaxWidth().testTag("capture_amount"),
        )
        if (capture.locator == null) {
          Text(
            "Raven couldn't find this text on the page, so it can't update it automatically.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
          )
        }
        LazyColumn(modifier = Modifier.heightIn(max = 160.dp)) {
          item(key = "new") {
            ChoiceRow(label = "New account", selected = attachToId == null) { attachToId = null }
          }
          items(manualAccounts, key = { it.id }) { item ->
            ChoiceRow(
              label = "Update ${item.accountLabel.ifBlank { item.institutionName }}",
              selected = attachToId == item.id,
            ) { attachToId = item.id }
          }
        }
        if (attachToId == null) {
          OutlinedTextField(
            value = institutionName,
            onValueChange = { institutionName = it },
            label = { Text("Institution") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
          )
          OutlinedTextField(
            value = accountLabel,
            onValueChange = { accountLabel = it },
            label = { Text("Account name (optional)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
          )
          Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            AccountCategory.entries.forEach { cat ->
              FilterChip(selected = category == cat, onClick = { category = cat }, label = { Text(cat.displayName) })
            }
          }
        }
      }
    },
    confirmButton = {
      TextButton(
        enabled = cents != null && (attachToId != null || institutionName.isNotBlank()),
        onClick = {
          val target =
            attachToId?.let { ManualCaptureTarget.Existing(it) }
              ?: ManualCaptureTarget.NewAccount(institutionName.trim(), accountLabel.trim(), category)
          onConfirm(cents ?: return@TextButton, target)
        },
        modifier = Modifier.testTag("capture_save"),
      ) {
        Text("Save")
      }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
  )
}

@Composable
private fun ChoiceRow(label: String, selected: Boolean, onClick: () -> Unit) {
  Row(
    modifier = Modifier.fillMaxWidth().selectable(selected = selected, onClick = onClick).padding(vertical = 2.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    RadioButton(selected = selected, onClick = onClick)
    Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis)
  }
}

internal fun readClipboardText(context: Context): String? {
  val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
  val clip = clipboard.primaryClip ?: return null
  if (clip.itemCount == 0) return null
  return clip.getItemAt(0).coerceToText(context)?.toString()?.trim()
}
