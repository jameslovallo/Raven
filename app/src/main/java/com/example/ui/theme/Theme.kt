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
    background = RavenBackgroundDark,
    onBackground = RavenOnBackgroundDark,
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
    background = RavenBackgroundLight,
    onBackground = RavenOnBackgroundLight,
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
 * Provides distinct M3 surface roles for the two-tier layout (Google Messages style) in both
 * light and dark dynamic themes so cards and sheets follow Material 3 tonal layering.
 */
object RavenTonalRoles {
  @Composable
  private fun isDark(): Boolean = LocalRavenDarkTheme.current ?: isSystemInDarkTheme()

  /** Base canvas behind the top header, top summary area, and Settings screen. */
  @Composable
  fun topBackdrop(): androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.surfaceContainer

  /** Elevated cards sitting directly on topBackdrop (summary grid cards and settings cards). */
  @Composable
  fun topBackdropCard(): androidx.compose.ui.graphics.Color =
    if (isDark()) MaterialTheme.colorScheme.surfaceContainerHighest
    else MaterialTheme.colorScheme.surfaceContainerLowest

  /** Rounded-top container holding the pager and bottom navigation below the summary grid. */
  @Composable
  fun lowerSheet(): androidx.compose.ui.graphics.Color =
    MaterialTheme.colorScheme.surfaceContainerLowest

  /** Cards sitting inside lowerSheet (institution cards and empty-state card). */
  @Composable
  fun lowerSheetCard(): androidx.compose.ui.graphics.Color =
    if (isDark()) MaterialTheme.colorScheme.surfaceContainerLow
    else MaterialTheme.colorScheme.surfaceContainer

  /** Elevated controls like the floating bottom capsule nav and top-bar tonal icon buttons. */
  @Composable
  fun elevatedControl(): androidx.compose.ui.graphics.Color =
    if (isDark()) MaterialTheme.colorScheme.surfaceContainerHighest
    else MaterialTheme.colorScheme.surfaceContainerHigh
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
