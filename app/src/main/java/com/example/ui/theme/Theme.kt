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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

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

  MaterialTheme(
    colorScheme = colorScheme,
    typography = RavenTypography,
    shapes = RavenShapes,
    content = content,
  )
}
