package com.example.ui.components

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PaintFlagsDrawFilter
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import com.example.data.model.AccountItem
import kotlin.math.roundToInt

data class AppInfo(
  val packageName: String,
  val appName: String,
  val icon: Drawable,
)

/**
 * Renders [drawable] at [sizePx] x [sizePx] device pixels with anti-aliasing and bitmap filtering.
 * For [AdaptiveIconDrawable], background and foreground are drawn full-bleed over the safe zone
 * so clipping to a circle leaves zero OEM mask corners or transparent borders.
 */
fun drawableToCrispImageBitmap(drawable: Drawable, sizePx: Int): ImageBitmap {
  val size = sizePx.coerceAtLeast(1)
  val target = drawable.constantState?.newDrawable()?.mutate() ?: drawable
  val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
  val canvas = Canvas(bitmap)
  canvas.drawFilter =
    PaintFlagsDrawFilter(0, Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

  if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && target is AdaptiveIconDrawable) {
    val bg = target.background
    val fg = target.foreground
    if (bg != null) {
      val pad = (size * 0.25f).roundToInt()
      bg.setBounds(-pad, -pad, size + pad, size + pad)
      bg.draw(canvas)
      if (fg != null) {
        fg.setBounds(-pad, -pad, size + pad, size + pad)
        fg.draw(canvas)
      }
      return bitmap.asImageBitmap()
    }
  }

  target.setBounds(0, 0, size, size)
  target.draw(canvas)
  return bitmap.asImageBitmap()
}

/** The launcher icon of [packageName] rendered crisply at high resolution, or null if unavailable. */
@Composable
fun rememberAppIconBitmap(packageName: String?, size: Dp): ImageBitmap? {
  val context = LocalContext.current
  val sizePx = with(LocalDensity.current) { (size.roundToPx() * 2).coerceAtLeast(192) }
  return remember(packageName, sizePx) {
    packageName?.takeIf { it.isNotBlank() }?.let { pkg ->
      runCatching {
        drawableToCrispImageBitmap(context.packageManager.getApplicationIcon(pkg), sizePx)
      }.getOrNull()
    }
  }
}

/** Renders an already-loaded app icon crisply at high resolution. */
@Composable
fun rememberDrawableBitmap(drawable: Drawable, size: Dp): ImageBitmap {
  val sizePx = with(LocalDensity.current) { (size.roundToPx() * 2).coerceAtLeast(192) }
  return remember(drawable, sizePx) { drawableToCrispImageBitmap(drawable, sizePx) }
}

/**
 * Converts the old per-institution app links (keyed by institution id) into per-account links.
 * Every account whose institution had a link (or an explicit "no app" choice) inherits it.
 */
fun migrateInstitutionLinksToAccounts(
  institutionLinks: Map<String, String>,
  accounts: List<AccountItem>,
): Map<String, String> =
  accounts
    .mapNotNull { account -> institutionLinks[account.institutionId]?.let { account.id to it } }
    .toMap()

private fun ApplicationInfo.isUserInstalled(includeUpdatedSystemApps: Boolean): Boolean {
  val isSystem = (flags and ApplicationInfo.FLAG_SYSTEM) != 0
  val isUpdatedSystem = (flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0
  return !isSystem || (includeUpdatedSystemApps && isUpdatedSystem)
}

/**
 * Lists launchable apps, sorted by label. By default this returns every app the user installed,
 * plus preinstalled apps the user has updated from the store (Chrome, Gmail, ...). Pure
 * preinstalled system apps are hidden. Requires the launcher `<queries>` entry in the manifest on
 * Android 11+.
 */
fun getInstalledLauncherApps(
  context: Context,
  userAppsOnly: Boolean = true,
  includeUpdatedSystemApps: Boolean = true,
): List<AppInfo> {
  val pm = context.packageManager
  val mainIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)

  val resolvedActivities = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
    pm.queryIntentActivities(mainIntent, PackageManager.ResolveInfoFlags.of(0))
  } else {
    @Suppress("DEPRECATION")
    pm.queryIntentActivities(mainIntent, 0)
  }

  return resolvedActivities
    .mapNotNull { resolveInfo ->
      val appInfo = resolveInfo.activityInfo?.applicationInfo ?: return@mapNotNull null
      val pkg = appInfo.packageName

      if (pkg == context.packageName) return@mapNotNull null
      if (userAppsOnly && !appInfo.isUserInstalled(includeUpdatedSystemApps)) {
        return@mapNotNull null
      }

      val appName = runCatching { resolveInfo.loadLabel(pm).toString() }.getOrNull()
        ?.takeIf { it.isNotBlank() } ?: pkg
      val icon = runCatching { resolveInfo.loadIcon(pm) }.getOrNull() ?: pm.defaultActivityIcon
      AppInfo(packageName = pkg, appName = appName, icon = icon)
    }
    .distinctBy { it.packageName }
    .sortedBy { it.appName.lowercase() }
}

fun inferAppForInstitution(context: Context, institutionName: String, domain: String?): String? {
  val apps = getInstalledLauncherApps(context)
  val cleanName = institutionName.lowercase().replace(Regex("[^a-z0-9]"), "")
  val domainTokens = domain?.lowercase()?.split(".")?.filter { it.length > 2 } ?: emptyList()

  // 1. Exact or partial match on app name
  apps.firstOrNull { app ->
    val appClean = app.appName.lowercase().replace(Regex("[^a-z0-9]"), "")
    appClean.isNotEmpty() && cleanName.isNotEmpty() &&
      (appClean.contains(cleanName) || cleanName.contains(appClean))
  }?.let { return it.packageName }

  // 2. Match on domain tokens in package name
  domainTokens.firstOrNull { token ->
    apps.firstOrNull { app -> app.packageName.lowercase().contains(token) } != null
  }?.let { token ->
    return apps.first { it.packageName.lowercase().contains(token) }.packageName
  }

  return null
}

/** Value stored in the linked-apps map when the user explicitly cleared the link. */
const val NO_LINKED_APP = ""

/** The user-visible label of [packageName], or null if it is not installed. */
fun appLabelFor(context: Context, packageName: String): String? =
  runCatching {
    val pm = context.packageManager
    pm.getApplicationLabel(pm.getApplicationInfo(packageName, 0)).toString()
  }.getOrNull()

/** True if [packageName] still has a launchable activity on this device. */
fun isAppLaunchable(context: Context, packageName: String): Boolean =
  packageName.isNotBlank() && context.packageManager.getLaunchIntentForPackage(packageName) != null

fun launchApp(context: Context, packageName: String): Boolean {
  if (packageName.isBlank()) return false
  val intent = context.packageManager.getLaunchIntentForPackage(packageName) ?: return false
  return runCatching {
    context.startActivity(intent)
    true
  }.getOrDefault(false)
}
