package com.example.ui.browser

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.browser.customtabs.CustomTabColorSchemeParams
import androidx.browser.customtabs.CustomTabsClient
import androidx.browser.customtabs.CustomTabsIntent
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import kotlin.math.roundToInt

private val CHROME_PACKAGES =
  listOf("com.android.chrome", "com.chrome.beta", "com.chrome.dev", "com.chrome.canary")

internal fun calculateBottomSheetHeightPx(
  windowHeightPx: Int,
  heightFraction: Float = 0.85f,
): Int {
  val safeHeight = windowHeightPx.coerceAtLeast(1)
  return (safeHeight * heightFraction).roundToInt().coerceAtLeast(1)
}

internal fun buildChromeBottomSheetIntent(
  context: Context,
  sheetHeightPx: Int,
  toolbarColorArgb: Int? = null,
  isDarkTheme: Boolean = false,
): CustomTabsIntent {
  val builder =
    CustomTabsIntent.Builder()
      .setInitialActivityHeightPx(
        sheetHeightPx.coerceAtLeast(1),
        CustomTabsIntent.ACTIVITY_HEIGHT_ADJUSTABLE,
      )
      .setToolbarCornerRadiusDp(16)
      .setShowTitle(true)
      .setUrlBarHidingEnabled(true)
      .setColorScheme(
        if (isDarkTheme) CustomTabsIntent.COLOR_SCHEME_DARK else CustomTabsIntent.COLOR_SCHEME_LIGHT
      )

  if (toolbarColorArgb != null) {
    builder.setDefaultColorSchemeParams(
      CustomTabColorSchemeParams.Builder().setToolbarColor(toolbarColorArgb).build()
    )
  }

  val customTabsIntent = builder.build()
  val preferredPackage =
    runCatching {
      CustomTabsClient.getPackageName(context, CHROME_PACKAGES, false)
        ?: CustomTabsClient.getPackageName(context, null)
    }.getOrNull()
  if (!preferredPackage.isNullOrBlank()) {
    customTabsIntent.intent.setPackage(preferredPackage)
  }
  return customTabsIntent
}

fun openUrlInChromeBottomSheet(
  context: Context,
  url: String,
  toolbarColorArgb: Int? = null,
  isDarkTheme: Boolean = false,
): Boolean {
  val validUrl = normalizeTypedUrl(url)?.takeIf { isAllowedWebUrl(it) } ?: return false
  val uri = Uri.parse(validUrl)
  val activity = context.findChromeLaunchActivity()
  val launchContext: Context = activity ?: context

  val sheetHeightPx =
    calculateBottomSheetHeightPx(resolveWindowHeightPx(launchContext, activity))
  val customTabsIntent =
    buildChromeBottomSheetIntent(
      context = launchContext,
      sheetHeightPx = sheetHeightPx,
      toolbarColorArgb = toolbarColorArgb,
      isDarkTheme = isDarkTheme,
    )
  if (activity == null) {
    customTabsIntent.intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
  }

  val launchedCustomTab =
    runCatching {
      customTabsIntent.launchUrl(launchContext, uri)
      true
    }.getOrDefault(false)
  if (launchedCustomTab) return true

  val fallbackIntent =
    Intent(Intent.ACTION_VIEW, uri).apply {
      if (activity == null) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
  return runCatching {
    launchContext.startActivity(fallbackIntent)
    true
  }.getOrDefault(false)
}

@Composable
fun rememberChromeBottomSheetOpener(): (String) -> Boolean {
  val context = LocalContext.current
  val surfaceColor = MaterialTheme.colorScheme.surfaceContainer
  val toolbarColorArgb = surfaceColor.toArgb()
  val isDarkTheme = surfaceColor.luminance() < 0.5f
  return remember(context, toolbarColorArgb, isDarkTheme) {
    { url: String ->
      openUrlInChromeBottomSheet(
        context = context,
        url = url,
        toolbarColorArgb = toolbarColorArgb,
        isDarkTheme = isDarkTheme,
      )
    }
  }
}

private fun resolveWindowHeightPx(context: Context, activity: Activity?): Int {
  if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && activity != null) {
    val metricsHeight =
      runCatching { activity.windowManager.currentWindowMetrics.bounds.height() }.getOrNull()
    if (metricsHeight != null && metricsHeight > 0) return metricsHeight
  }
  return context.resources.displayMetrics.heightPixels.coerceAtLeast(1)
}

private tailrec fun Context.findChromeLaunchActivity(): Activity? =
  when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findChromeLaunchActivity()
    else -> null
  }
