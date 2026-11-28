package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.data.local.AccentSchemePref
import com.example.data.local.FontFamilyPref
import com.example.data.local.FontSizePref
import com.example.data.local.FontWeightPref
import com.example.data.local.ThemeModePref

@Immutable
data class KokpitSemanticColors(
  val isDark: Boolean,
  val normal: Color,
  val warning: Color,
  val danger: Color,
  val info: Color,
  val gaugeTrack: Color,
  val cardBorder: Color,
  val chartSeries: List<Color>,
)

val LocalKokpitColors =
  staticCompositionLocalOf {
    KokpitSemanticColors(
      isDark = true,
      normal = StatusNormal,
      warning = StatusWarning,
      danger = StatusDanger,
      info = StatusInfo,
      gaugeTrack = CockpitDarkSurfaceElevated,
      cardBorder = CockpitDarkBorder,
      chartSeries = listOf(StatusInfo, StatusWarning, StatusNormal),
    )
  }

private val KokpitShapes =
  Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
  )

@Composable
fun KokpitObdTheme(
  themeMode: ThemeModePref = ThemeModePref.DARK,
  accentScheme: AccentSchemePref = AccentSchemePref.CYAN,
  fontFamily: FontFamilyPref = FontFamilyPref.SPACE_GROTESK,
  fontWeight: FontWeightPref = FontWeightPref.MEDIUM,
  fontSize: FontSizePref = FontSizePref.STANDARD,
  content: @Composable () -> Unit,
) {
  val isDark =
    when (themeMode) {
      ThemeModePref.DARK -> true
      ThemeModePref.LIGHT -> false
      ThemeModePref.SYSTEM -> isSystemInDarkTheme()
    }
  val accent = accentColorsFor(accentScheme)

  val colorScheme =
    if (isDark) {
      darkColorScheme(
        primary = accent.primaryDark,
        onPrimary = CockpitDarkBg,
        primaryContainer = accent.primaryDark.copy(alpha = 0.16f),
        onPrimaryContainer = accent.primaryDark,
        secondary = accent.secondaryDark,
        onSecondary = CockpitDarkBg,
        secondaryContainer = accent.secondaryDark.copy(alpha = 0.16f),
        onSecondaryContainer = accent.secondaryDark,
        tertiary = accent.tertiaryDark,
        background = CockpitDarkBg,
        onBackground = CockpitDarkText,
        surface = CockpitDarkSurface,
        onSurface = CockpitDarkText,
        surfaceVariant = CockpitDarkSurfaceElevated,
        onSurfaceVariant = CockpitDarkMuted,
        outline = CockpitDarkBorder,
        error = StatusDanger,
        onError = Color.White,
      )
    } else {
      lightColorScheme(
        primary = accent.primaryLight,
        onPrimary = Color.White,
        primaryContainer = accent.primaryLight.copy(alpha = 0.14f),
        onPrimaryContainer = accent.primaryLight,
        secondary = accent.secondaryLight,
        onSecondary = Color.White,
        secondaryContainer = accent.secondaryLight.copy(alpha = 0.14f),
        onSecondaryContainer = accent.secondaryLight,
        tertiary = accent.tertiaryLight,
        background = CockpitLightBg,
        onBackground = CockpitLightText,
        surface = CockpitLightSurface,
        onSurface = CockpitLightText,
        surfaceVariant = CockpitLightSurfaceElevated,
        onSurfaceVariant = CockpitLightMuted,
        outline = CockpitLightBorder,
        error = StatusDanger,
        onError = Color.White,
      )
    }

  val semantic =
    KokpitSemanticColors(
      isDark = isDark,
      normal = StatusNormal,
      warning = StatusWarning,
      danger = StatusDanger,
      info = if (isDark) accent.primaryDark else accent.primaryLight,
      gaugeTrack = if (isDark) CockpitDarkSurfaceElevated else CockpitLightSurfaceElevated,
      cardBorder = if (isDark) CockpitDarkBorder else CockpitLightBorder,
      chartSeries =
        if (isDark) {
          listOf(accent.primaryDark, accent.secondaryDark, accent.tertiaryDark)
        } else {
          listOf(accent.primaryLight, accent.secondaryLight, accent.tertiaryLight)
        },
    )

  val typography = buildKokpitTypography(fontFamily, fontWeight, fontSize)

  CompositionLocalProvider(LocalKokpitColors provides semantic) {
    MaterialTheme(
      colorScheme = colorScheme,
      typography = typography,
      shapes = KokpitShapes,
      content = content,
    )
  }
}
