package com.example

import android.app.Activity
import android.app.Application
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat

private const val PLAID_LINK_ACTIVITY = "com.plaid.internal.link.LinkActivity"

/**
 * Plaid Link is full-screen and edge-to-edge, and its activity does not inset its own content, so
 * on Android 15+ the Link toolbar draws under the status bar. Keep its status bar transparent and
 * add the system-bar inset to Link's decor view without touching any other activity.
 */
class RavenApplication : Application() {
  override fun onCreate() {
    super.onCreate()
    registerActivityLifecycleCallbacks(
      object : ActivityLifecycleCallbacks {
        override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {
          if (activity.javaClass.name != PLAID_LINK_ACTIVITY) return
          val window = activity.window
          window.statusBarColor = Color.TRANSPARENT
          WindowCompat.getInsetsController(window, window.decorView).isAppearanceLightStatusBars =
            false

          if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) return
          val decor = window.decorView
          decor.setOnApplyWindowInsetsListener { view, insets ->
            val bars =
              insets.getInsets(
                WindowInsetsCompat.Type.statusBars() or WindowInsetsCompat.Type.displayCutout()
              )
            view.setPadding(bars.left, bars.top, bars.right, 0)
            insets
          }
          ViewCompat.requestApplyInsets(decor)
        }

        override fun onActivityStarted(activity: Activity) = Unit

        override fun onActivityResumed(activity: Activity) = Unit

        override fun onActivityPaused(activity: Activity) = Unit

        override fun onActivityStopped(activity: Activity) = Unit

        override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit

        override fun onActivityDestroyed(activity: Activity) = Unit
      }
    )
  }
}
