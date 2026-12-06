package com.example.ui.components

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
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
  val canvas = android.graphics.Canvas(bitmap)
  drawable.setBounds(0, 0, canvas.width, canvas.height)
  drawable.draw(canvas)
  return bitmap.asImageBitmap()
}

fun getInstalledLauncherApps(context: Context): List<AppInfo> {
  val pm = context.packageManager
  val packages = pm.getInstalledPackages(0)
  return packages
    .mapNotNull { pkgInfo ->
      val pkg = pkgInfo.packageName
      val launchIntent = pm.getLaunchIntentForPackage(pkg) ?: return@mapNotNull null
      val appInfo = pkgInfo.applicationInfo ?: return@mapNotNull null
      val appName = pm.getApplicationLabel(appInfo).toString()
      val icon = runCatching { pm.getApplicationIcon(pkg) }.getOrNull() ?: return@mapNotNull null
      AppInfo(packageName = pkg, appName = appName, icon = icon)
    }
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
    apps.first { it.packageName.lowercase().contains(token) }.packageName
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
