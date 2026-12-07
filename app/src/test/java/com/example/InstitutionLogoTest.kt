package com.example

import android.app.Application
import android.graphics.Bitmap
import android.util.Base64
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.example.ui.components.InstitutionLogo
import com.example.ui.theme.RavenTheme
import java.io.ByteArrayOutputStream
import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class InstitutionLogoTest {
  @get:Rule val composeTestRule = createComposeRule()

  private val app = ApplicationProvider.getApplicationContext<Application>()

  @Test
  fun `custom stored image takes precedence over institution image`() {
    val assetName = "custom-logo.png"
    val assetFile = File(File(app.filesDir, "institution_assets"), assetName)
    assetFile.parentFile?.mkdirs()
    assetFile.writeBytes(solidPng(android.graphics.Color.BLUE))
    val institutionImage =
      Base64.encodeToString(solidPng(android.graphics.Color.RED), Base64.DEFAULT)

    composeTestRule.setContent {
      RavenTheme {
        InstitutionLogo(
          institutionId = "custom",
          institutionName = "Test institution",
          size = 56.dp,
          accessibilityLabel = "Test institution logo",
          logoBase64 = institutionImage,
          logoAssetName = assetName,
        )
      }
    }

    composeTestRule.waitUntil(5_000) {
      val image =
        composeTestRule
          .onNodeWithContentDescription("Test institution logo")
          .captureToImage()
          .toPixelMap()
      val center = image[image.width / 2, image.height / 2]
      center.blue > center.red
    }
    val image =
      composeTestRule
        .onNodeWithContentDescription("Test institution logo")
        .captureToImage()
        .toPixelMap()
    val center = image[image.width / 2, image.height / 2]

    assertTrue("Expected the blue custom image, got $center", center.blue > center.red)
  }

  private fun solidPng(color: Int): ByteArray {
    val bitmap = Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888)
    bitmap.eraseColor(color)
    return ByteArrayOutputStream().use { output ->
      bitmap.compress(Bitmap.CompressFormat.PNG, 100, output)
      bitmap.recycle()
      output.toByteArray()
    }
  }
}