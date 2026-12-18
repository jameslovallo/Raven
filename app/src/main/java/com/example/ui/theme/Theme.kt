package com.example.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

private val LocalRavenDarkTheme = staticCompositionLocalOf<Boolean?> { null }

private val DarkColorScheme =
  darkColorScheme(
    primary = RavenPrimaryDark,
    onPrimary = RavenOnPrimaryDark,
    primaryContainer = RavenPrimaryContainerDark,
    onPrimaryContainer = RavenOnPrimaryContainerDark,
    secondary = RavenSecondaryDark,
    onSecondary = RavenOnSecondaryDark,
    secondaryContainer = RavenSecondaryContainerDark,
    onSecondaryContainer = RavenOnSecondaryContainerDark,
    tertiary = RavenTertiaryDark,
    onTertiary = RavenOnTertiaryDark,
    tertiaryContainer = RavenTertiaryContainerDark,
    onTertiaryContainer = RavenOnTertiaryContainerDark,
    // M3 replaces the deprecated background role with surface.
    background = RavenSurfaceDark,
    onBackground = RavenOnSurfaceDark,
    surface = RavenSurfaceDark,
    onSurface = RavenOnSurfaceDark,
    surfaceVariant = RavenSurfaceVariantDark,
    onSurfaceVariant = RavenOnSurfaceVariantDark,
    outline = RavenOutlineDark,
    outlineVariant = RavenOutlineVariantDark,
    surfaceContainerLowest = RavenSurfaceContainerLowestDark,
    surfaceContainerLow = RavenSurfaceContainerLowDark,
    surfaceContainer = RavenSurfaceContainerDark,
    surfaceContainerHigh = RavenSurfaceContainerHighDark,
    surfaceContainerHighest = RavenSurfaceContainerHighestDark,
  )

private val LightColorScheme =
  lightColorScheme(
    primary = RavenPrimaryLight,
    onPrimary = RavenOnPrimaryLight,
    primaryContainer = RavenPrimaryContainerLight,
    onPrimaryContainer = RavenOnPrimaryContainerLight,
    secondary = RavenSecondaryLight,
    onSecondary = RavenOnSecondaryLight,
    secondaryContainer = RavenSecondaryContainerLight,
    onSecondaryContainer = RavenOnSecondaryContainerLight,
    tertiary = RavenTertiaryLight,
    onTertiary = RavenOnTertiaryLight,
    tertiaryContainer = RavenTertiaryContainerLight,
    onTertiaryContainer = RavenOnTertiaryContainerLight,
    // M3 replaces the deprecated background role with surface.
    background = RavenSurfaceLight,
    onBackground = RavenOnSurfaceLight,
    surface = RavenSurfaceLight,
    onSurface = RavenOnSurfaceLight,
    surfaceVariant = RavenSurfaceVariantLight,
    onSurfaceVariant = RavenOnSurfaceVariantLight,
    outline = RavenOutlineLight,
    outlineVariant = RavenOutlineVariantLight,
    surfaceContainerLowest = RavenSurfaceContainerLowestLight,
    surfaceContainerLow = RavenSurfaceContainerLowLight,
    surfaceContainer = RavenSurfaceContainerLight,
    surfaceContainerHigh = RavenSurfaceContainerHighLight,
    surfaceContainerHighest = RavenSurfaceContainerHighestLight,
  )

val RavenShapes =
  Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(22.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(32.dp),
  )

/**
 * M3 color role mapping for the app. App canvas uses surface, chrome (top app bar, bottom nav)
 * uses surfaceContainer, cards use surfaceContainerLow, and sheets use surfaceContainerHigh.
 */
object RavenTonalRoles {
  @Composable
  private fun isDark(): Boolean = LocalRavenDarkTheme.current ?: isSystemInDarkTheme()

  /** Base app canvas behind headers, summary area, and Settings. M3 uses surface, not background. */
  @Composable
  fun topBackdrop(): androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.surface

  /** Top app bar chrome, separated from the scrolling body. */
  @Composable
  fun topAppBar(): androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.surfaceContainer

  /** Standard cards sitting directly on the app canvas (summary grid and settings cards). */
  @Composable
  fun topBackdropCard(): androidx.compose.ui.graphics.Color =
    if (isDark()) MaterialTheme.colorScheme.surfaceContainerHigh
    else MaterialTheme.colorScheme.surfaceContainerLowest

  /** Shaped category container below the summary grid. Matches the header surface color. */
  @Composable
  fun lowerSheet(): androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.surfaceContainer

  /** Standard cards sitting inside lowerSheet (institution cards and empty-state card). */
  @Composable
  fun lowerSheetCard(): androidx.compose.ui.graphics.Color =
    if (isDark()) MaterialTheme.colorScheme.surfaceContainerHigh
    else MaterialTheme.colorScheme.surfaceContainerLowest

  /** Navigation bar chrome such as the floating capsule bottom nav. */
  @Composable
  fun elevatedControl(): androidx.compose.ui.graphics.Color =
    if (isDark()) MaterialTheme.colorScheme.surfaceContainerHighest
    else MaterialTheme.colorScheme.surfaceContainerHigh

  /** Modal bottom sheets use the high surface container tone. */
  @Composable
  fun sheet(): androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.surfaceContainerHigh
}

@Composable
fun RavenTheme(
  darkTheme: Boolean = isSystemInDarkTheme(),
  dynamicColor: Boolean = true,
  content: @Composable () -> Unit,
) {
  val colorScheme =
    when {
      dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
        val context = LocalContext.current
        if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
      }
      darkTheme -> DarkColorScheme
      else -> LightColorScheme
    }

  CompositionLocalProvider(LocalRavenDarkTheme provides darkTheme) {
    MaterialTheme(
      colorScheme = colorScheme,
      typography = RavenTypography,
      shapes = RavenShapes,
      content = content,
    )
  }
}
