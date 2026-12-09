package com.example.ui.browser

import android.content.ClipboardManager
import android.content.Context
import android.util.Base64
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import java.nio.charset.StandardCharsets

const val SIMPLEFIN_CREATE_URL = "https://bridge.simplefin.org/simplefin/create"

private val SETUP_TOKEN = Regex("aHR0cHM6Ly[A-Za-z0-9+/=]{16,}")

private fun readClipboardText(context: Context): String? {
  val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return null
  return clipboard.primaryClip
    ?.takeIf { it.itemCount > 0 }
    ?.getItemAt(0)
    ?.coerceToText(context)
    ?.toString()
}

/** Returns [text]'s SimpleFIN setup token if it contains one (base64 of an https claim URL). */
fun extractSimpleFinSetupToken(text: String?): String? {
  val candidate = text?.let { SETUP_TOKEN.find(it)?.value } ?: return null
  val decoded =
    runCatching { String(Base64.decode(candidate, Base64.DEFAULT), StandardCharsets.UTF_8) }.getOrNull()
  return candidate.takeIf { decoded?.startsWith("https://") == true }
}

/**
 * SimpleFIN setup. The setup page opens in the user's default browser; when they copy the setup
 * token, Raven picks it up on returning to the app. The field also accepts a pasted token directly.
 */
@Composable
fun SimpleFinWebContent(
  isSyncing: Boolean,
  onToken: (String) -> Unit,
) {
  val context = LocalContext.current
  val uriHandler = LocalUriHandler.current
  val lifecycleOwner = LocalLifecycleOwner.current
  val currentOnToken by rememberUpdatedState(onToken)
  var tokenField by rememberSaveable { mutableStateOf("") }
  var deliveredToken by remember { mutableStateOf<String?>(null) }
  var openedBrowser by rememberSaveable { mutableStateOf(false) }

  fun deliver(raw: String?) {
    val token = extractSimpleFinSetupToken(raw) ?: return
    if (token == deliveredToken) return
    deliveredToken = token
    currentOnToken(token)
  }

  DisposableEffect(lifecycleOwner) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    val listener =
      ClipboardManager.OnPrimaryClipChangedListener {
        if (openedBrowser) deliver(readClipboardText(context))
      }
    val observer =
      LifecycleEventObserver { _, event ->
        if (event == Lifecycle.Event.ON_RESUME && openedBrowser) {
          deliver(readClipboardText(context))
        }
      }
    clipboard.addPrimaryClipChangedListener(listener)
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose {
      clipboard.removePrimaryClipChangedListener(listener)
      lifecycleOwner.lifecycle.removeObserver(observer)
    }
  }

  Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
    OutlinedTextField(
      value = tokenField,
      onValueChange = { value ->
        tokenField = value
        deliver(value)
      },
      label = { Text("SimpleFIN Setup Token") },
      singleLine = true,
      shape = RoundedCornerShape(16.dp),
      keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
      keyboardActions = KeyboardActions(onDone = { deliver(tokenField) }),
      modifier = Modifier.fillMaxWidth().testTag("simplefin_token_input"),
    )
    Button(
      onClick = {
        openedBrowser = true
        uriHandler.openUri(SIMPLEFIN_CREATE_URL)
      },
      enabled = !isSyncing,
      shape = RoundedCornerShape(18.dp),
      modifier = Modifier.fillMaxWidth().height(52.dp).testTag("simplefin_open_button"),
    ) {
      Icon(Icons.Rounded.Language, contentDescription = null, modifier = Modifier.size(18.dp))
      Spacer(modifier = Modifier.width(8.dp))
      Text("Open SimpleFIN")
    }
  }
}
