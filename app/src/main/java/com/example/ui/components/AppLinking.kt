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
