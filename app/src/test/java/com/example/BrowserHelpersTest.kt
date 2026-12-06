package com.example

import android.util.Base64
import com.example.ui.browser.extractSimpleFinSetupToken
import com.example.ui.browser.isAllowedWebUrl
import com.example.ui.browser.normalizeTypedUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BrowserHelpersTest {
  @Test
  fun `setup token is found in surrounding text and validated`() {
    val token =
      Base64.encodeToString("https://bridge.simplefin.org/simplefin/claim/ABC123".toByteArray(), Base64.NO_WRAP)
    assertEquals(token, extractSimpleFinSetupToken("Your setup token: $token (copy it)"))
    assertNull(extractSimpleFinSetupToken("no token here"))
    assertNull(extractSimpleFinSetupToken(null))
  }

  @Test
  fun `only web urls load and typed urls get https`() {
    assertTrue(isAllowedWebUrl("https://bank.com"))
    assertFalse(isAllowedWebUrl("intent://scan#Intent;end"))
    assertFalse(isAllowedWebUrl("file:///sdcard/x"))
    assertEquals("https://mybank.com", normalizeTypedUrl(" mybank.com "))
    assertEquals("http://x.org", normalizeTypedUrl("http://x.org"))
    assertNull(normalizeTypedUrl("my bank"))
  }
}
