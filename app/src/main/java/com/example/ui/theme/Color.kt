package com.example.ui.theme

import androidx.compose.ui.graphics.Color
import com.example.data.local.AccentSchemePref

// Automotive Cockpit Dark Palette
val CockpitDarkBg = Color(0xFF0B0F14)
val CockpitDarkSurface = Color(0xFF131A22)
val CockpitDarkSurfaceElevated = Color(0xFF1B2430)
val CockpitDarkBorder = Color(0xFF283546)
val CockpitDarkText = Color(0xFFF1F5F9)
val CockpitDarkMuted = Color(0xFF94A3B8)

// Crisp Light Mode Palette
val CockpitLightBg = Color(0xFFF1F5F9)
val CockpitLightSurface = Color(0xFFFFFFFF)
val CockpitLightSurfaceElevated = Color(0xFFE2E8F0)
val CockpitLightBorder = Color(0xFFCBD5E1)
val CockpitLightText = Color(0xFF0F172A)
val CockpitLightMuted = Color(0xFF475569)

// Semantic Cockpit Status Colors
val StatusNormal = Color(0xFF10B981)
val StatusWarning = Color(0xFFF59E0B)
val StatusDanger = Color(0xFFEF4444)
val StatusInfo = Color(0xFF38BDF8)

data class AccentColors(
  val primaryDark: Color,
  val secondaryDark: Color,
  val tertiaryDark: Color,
  val primaryLight: Color,
  val secondaryLight: Color,
  val tertiaryLight: Color,
)

fun accentColorsFor(scheme: AccentSchemePref): AccentColors =
  when (scheme) {
    AccentSchemePref.CYAN ->
      AccentColors(
        primaryDark = Color(0xFF22D3EE),
        secondaryDark = Color(0xFFF59E0B),
        tertiaryDark = Color(0xFF34D399),
        primaryLight = Color(0xFF0891B2),
        secondaryLight = Color(0xFFD97706),
        tertiaryLight = Color(0xFF059669),
      )
    AccentSchemePref.AMBER ->
      AccentColors(
        primaryDark = Color(0xFFFBBF24),
        secondaryDark = Color(0xFF38BDF8),
        tertiaryDark = Color(0xFFFB7185),
        primaryLight = Color(0xFFD97706),
        secondaryLight = Color(0xFF0284C7),
        tertiaryLight = Color(0xFFE11D48),
      )
    AccentSchemePref.EMERALD ->
      AccentColors(
        primaryDark = Color(0xFF34D399),
        secondaryDark = Color(0xFF22D3EE),
        tertiaryDark = Color(0xFFFBBF24),
        primaryLight = Color(0xFF059669),
        secondaryLight = Color(0xFF0891B2),
        tertiaryLight = Color(0xFFD97706),
      )
    AccentSchemePref.CRIMSON ->
      AccentColors(
        primaryDark = Color(0xFFFB7185),
        secondaryDark = Color(0xFFFBBF24),
        tertiaryDark = Color(0xFF38BDF8),
        primaryLight = Color(0xFFE11D48),
        secondaryLight = Color(0xFFD97706),
        tertiaryLight = Color(0xFF0284C7),
      )
    AccentSchemePref.COBALT ->
      AccentColors(
        primaryDark = Color(0xFF60A5FA),
        secondaryDark = Color(0xFF2DD4BF),
        tertiaryDark = Color(0xFFFBBF24),
        primaryLight = Color(0xFF2563EB),
        secondaryLight = Color(0xFF0D9488),
        tertiaryLight = Color(0xFFD97706),
      )
    AccentSchemePref.TITANIUM ->
      AccentColors(
        primaryDark = Color(0xFFE2E8F0),
        secondaryDark = Color(0xFF38BDF8),
        tertiaryDark = Color(0xFFF59E0B),
        primaryLight = Color(0xFF334155),
        secondaryLight = Color(0xFF0284C7),
        tertiaryLight = Color(0xFFD97706),
      )
  }
