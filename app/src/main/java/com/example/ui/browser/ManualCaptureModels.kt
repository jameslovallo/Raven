package com.example.ui.browser

import android.content.ClipboardManager
import android.content.Context
import com.example.data.manual.BalanceLocator
import com.example.data.model.AccountCategory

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

internal data class PendingCapture(
  val pageUrl: String,
  val pageTitle: String,
  val locator: BalanceLocator?,
  val copiedText: String,
)

internal fun readClipboardText(context: Context): String? {
  val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
  val clip = clipboard.primaryClip ?: return null
  if (clip.itemCount == 0) return null
  return clip.getItemAt(0).coerceToText(context)?.toString()?.trim()
}
