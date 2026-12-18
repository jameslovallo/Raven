package com.example

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createComposeRule
import com.example.ui.theme.RavenSurfaceContainerDark
import com.example.ui.theme.RavenSurfaceContainerHighDark
import com.example.ui.theme.RavenSurfaceContainerHighLight
import com.example.ui.theme.RavenSurfaceContainerHighestDark
import com.example.ui.theme.RavenSurfaceContainerLight
import com.example.ui.theme.RavenSurfaceContainerLowLight
import com.example.ui.theme.RavenSurfaceContainerLowDark
import com.example.ui.theme.RavenSurfaceContainerLowestDark
import com.example.ui.theme.RavenSurfaceContainerLowestLight
import com.example.ui.theme.RavenTheme
import com.example.ui.theme.RavenTonalRoles
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ThemeTonalRolesTest {
  @get:Rule val composeTestRule = createComposeRule()

  @Test
  fun `dark theme tonal roles follow M3 surface and container color guidelines`() {
    var topBackdrop = Color.Unspecified
    var topAppBar = Color.Unspecified
    var topBackdropCard = Color.Unspecified
    var lowerSheet = Color.Unspecified
    var lowerSheetCard = Color.Unspecified
    var elevatedControl = Color.Unspecified
    var sheet = Color.Unspecified

    composeTestRule.setContent {
      RavenTheme(darkTheme = true, dynamicColor = false) {
        topBackdrop = RavenTonalRoles.topBackdrop()
        topAppBar = RavenTonalRoles.topAppBar()
        topBackdropCard = RavenTonalRoles.topBackdropCard()
        lowerSheet = RavenTonalRoles.lowerSheet()
        lowerSheetCard = RavenTonalRoles.lowerSheetCard()
        elevatedControl = RavenTonalRoles.elevatedControl()
        sheet = RavenTonalRoles.sheet()
      }
    }

    composeTestRule.waitForIdle()
    assertEquals(RavenSurfaceContainerDark, topBackdrop)
    assertEquals(RavenSurfaceContainerDark, topAppBar)
    assertEquals(RavenSurfaceContainerHighestDark, topBackdropCard)
    assertEquals(RavenSurfaceContainerLowestDark, lowerSheet)
    assertEquals(RavenSurfaceContainerLowDark, lowerSheetCard)
    assertEquals(RavenSurfaceContainerHighestDark, elevatedControl)
    assertEquals(RavenSurfaceContainerHighDark, sheet)
  }

  @Test
  fun `light theme tonal roles follow M3 surface and container color guidelines`() {
    var topBackdrop = Color.Unspecified
    var topAppBar = Color.Unspecified
    var topBackdropCard = Color.Unspecified
    var lowerSheet = Color.Unspecified
    var lowerSheetCard = Color.Unspecified
    var elevatedControl = Color.Unspecified
    var sheet = Color.Unspecified

    composeTestRule.setContent {
      RavenTheme(darkTheme = false, dynamicColor = false) {
        topBackdrop = RavenTonalRoles.topBackdrop()
        topAppBar = RavenTonalRoles.topAppBar()
        topBackdropCard = RavenTonalRoles.topBackdropCard()
        lowerSheet = RavenTonalRoles.lowerSheet()
        lowerSheetCard = RavenTonalRoles.lowerSheetCard()
        elevatedControl = RavenTonalRoles.elevatedControl()
        sheet = RavenTonalRoles.sheet()
      }
    }

    composeTestRule.waitForIdle()
    assertEquals(RavenSurfaceContainerLight, topBackdrop)
    assertEquals(RavenSurfaceContainerLight, topAppBar)
    assertEquals(RavenSurfaceContainerLowestLight, topBackdropCard)
    assertEquals(RavenSurfaceContainerLowestLight, lowerSheet)
    assertEquals(RavenSurfaceContainerLight, lowerSheetCard)
    assertEquals(RavenSurfaceContainerHighLight, elevatedControl)
    assertEquals(RavenSurfaceContainerHighLight, sheet)
  }
}
