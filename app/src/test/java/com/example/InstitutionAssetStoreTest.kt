package com.example

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.example.data.sync.InstitutionAssetStore
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class InstitutionAssetStoreTest {
  private val context = ApplicationProvider.getApplicationContext<Context>()
  private val store = InstitutionAssetStore(context)

  @After
  fun tearDown() {
    File(context.filesDir, InstitutionAssetStore.ASSETS_DIR_NAME).deleteRecursively()
  }

  @Test
  fun `savePickedImage stores a scaled png for a picked image uri`() {
    runBlocking {
      val source = writePng(width = 600, height = 400)

      val result = store.savePickedImage(Uri.fromFile(source))

      val assetName =
        result.getOrElse { error("Expected image to be saved but failed with: ${it.message}") }
      val savedFile = File(File(context.filesDir, InstitutionAssetStore.ASSETS_DIR_NAME), assetName)
      assertTrue("Saved asset should exist", savedFile.isFile)
      assertTrue("Saved asset should not be empty", savedFile.length() > 0L)

      val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
      BitmapFactory.decodeFile(savedFile.absolutePath, bounds)
      assertEquals(256, maxOf(bounds.outWidth, bounds.outHeight))
      assertEquals(600f / 400f, bounds.outWidth.toFloat() / bounds.outHeight.toFloat(), 0.01f)
      source.delete()
    }
  }

  @Test
  fun `savePickedImage fails clearly when the uri cannot be read`() {
    runBlocking {
      val missing = File(context.cacheDir, "missing-image.png")

      val result = store.savePickedImage(Uri.fromFile(missing))

      assertTrue("Expected a failed result", result.isFailure)
    }
  }

  private fun writePng(width: Int, height: Int): File {
    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val file = File(context.cacheDir, "picked-image-${System.nanoTime()}.png")
    file.outputStream().use { out -> bitmap.compress(Bitmap.CompressFormat.PNG, 100, out) }
    bitmap.recycle()
    return file
  }
}
