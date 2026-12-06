package com.example

import android.app.Application
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.ResolveInfo
import androidx.test.core.app.ApplicationProvider
import com.example.ui.components.getInstalledLauncherApps
import com.example.ui.components.isAppLaunchable
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AppLinkingTest {

  private val app = ApplicationProvider.getApplicationContext<Application>()

  private fun install(pkg: String, label: String, flags: Int = 0) {
    val resolve =
      ResolveInfo().apply {
        activityInfo =
          android.content.pm.ActivityInfo().apply {
            packageName = pkg
            name = "$pkg.Main"
            applicationInfo = ApplicationInfo().apply {
              packageName = pkg
              this.flags = flags
            }
          }
        nonLocalizedLabel = label
      }
    val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    shadowOf(app.packageManager).addResolveInfoForIntent(intent, resolve)
  }

  @Test
  fun `lists user apps sorted by label and skips pure system apps and Raven itself`() {
    install("com.bank.zeta", "Zeta Bank")
    install("com.bank.alpha", "alpha Credit Union")
    install("com.android.settings", "Settings", ApplicationInfo.FLAG_SYSTEM)
    install(
      "com.google.android.gm",
      "Gmail",
      ApplicationInfo.FLAG_SYSTEM or ApplicationInfo.FLAG_UPDATED_SYSTEM_APP,
    )
    install(app.packageName, "Raven")

    val apps = getInstalledLauncherApps(app)

    assertEquals(
      listOf("alpha Credit Union", "Gmail", "Zeta Bank"),
      apps.map { it.appName },
    )
  }

  @Test
  fun `blank or unknown packages are not launchable`() {
    assertFalse(isAppLaunchable(app, ""))
    assertFalse(isAppLaunchable(app, "com.not.installed"))
  }
}
