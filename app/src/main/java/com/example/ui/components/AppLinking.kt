package com.example.ui.components

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap

data class AppInfo(
  val packageName: String,
  val appName: String,
  val icon: Drawable,
)

fun drawableToImageBitmap(drawable: Drawable): ImageBitmap {
  if (drawable is BitmapDrawable && drawable.bitmap != null) {
    return drawable.bitmap.asImageBitmap()
  }
  val bitmap = Bitmap.createBitmap(
    drawable.intrinsicWidth.coerceAtLeast(1),
    drawable.intrinsicHeight.coerceAtLeast(1),
    Bitmap.Config.ARGB_8888,
  )
  val canvas = Canvas(bitmap)
  drawable.setBounds(0, 0, canvas.width, canvas.height)
  drawable.draw(canvas)
  return bitmap.asImageBitmap()
}

private fun ApplicationInfo.isUserInstalled(includeUpdatedSystemApps: Boolean): Boolean {
  val isSystem = (flags and ApplicationInfo.FLAG_SYSTEM) != 0
  val isUpdatedSystem = (flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0
  return !isSystem || (includeUpdatedSystemApps && isUpdatedSystem)
}

fun getInstalledLauncherApps(
  context: Context,
  userAppsOnly: Boolean = true,
  includeUpdatedSystemApps: Boolean = false,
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

      val appName = resolveInfo.loadLabel(pm).toString()
      val icon = runCatching { resolveInfo.loadIcon(pm) }.getOrNull() ?: return@mapNotNull null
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
    appClean.contains(cleanName) || cleanName.contains(appClean)
  }?.let { return it.packageName }

  // 2. Match on domain tokens in package name
  domainTokens.firstOrNull { token ->
    apps.firstOrNull { app -> app.packageName.lowercase().contains(token) } != null
  }?.let { token ->
    return apps.first { it.packageName.lowercase().contains(token) }.packageName
  }

  return null
}

fun launchApp(context: Context, packageName: String): Boolean {
  val intent = context.packageManager.getLaunchIntentForPackage(packageName) ?: return false
  return runCatching {
    context.startActivity(intent)
    true
  }.getOrDefault(false)
}
