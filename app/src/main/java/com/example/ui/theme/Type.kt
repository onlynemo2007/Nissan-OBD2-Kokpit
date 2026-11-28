package com.example.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.local.FontFamilyPref
import com.example.data.local.FontSizePref
import com.example.data.local.FontWeightPref

val SpaceGroteskFontFamily = FontFamily(Font(R.font.space_grotesk, FontWeight.Normal))
val PlusJakartaFontFamily = FontFamily(Font(R.font.plus_jakarta_sans, FontWeight.Normal))
val JetBrainsMonoFontFamily = FontFamily(Font(R.font.jetbrains_mono, FontWeight.Normal))
val RobotoMonoFontFamily = FontFamily(Font(R.font.roboto_mono, FontWeight.Normal))

fun buildKokpitTypography(
  fontPref: FontFamilyPref = FontFamilyPref.SPACE_GROTESK,
  weightPref: FontWeightPref = FontWeightPref.MEDIUM,
  sizePref: FontSizePref = FontSizePref.STANDARD,
): Typography {
  val bodyFamily =
    when (fontPref) {
      FontFamilyPref.SPACE_GROTESK -> SpaceGroteskFontFamily
      FontFamilyPref.PLUS_JAKARTA -> PlusJakartaFontFamily
      FontFamilyPref.JETBRAINS_MONO -> JetBrainsMonoFontFamily
    }
  val displayFamily =
    if (fontPref == FontFamilyPref.JETBRAINS_MONO) JetBrainsMonoFontFamily else SpaceGroteskFontFamily

  val baseWeight =
    when (weightPref) {
      FontWeightPref.NORMAL -> FontWeight.Normal
      FontWeightPref.MEDIUM -> FontWeight.Medium
      FontWeightPref.BOLD -> FontWeight.SemiBold
    }
  val strongWeight =
    when (weightPref) {
      FontWeightPref.NORMAL -> FontWeight.Medium
      FontWeightPref.MEDIUM -> FontWeight.SemiBold
      FontWeightPref.BOLD -> FontWeight.Bold
    }
  val scale = sizePref.multiplier

  return Typography(
    displayLarge =
      TextStyle(
        fontFamily = JetBrainsMonoFontFamily,
        fontWeight = strongWeight,
        fontSize = (46f * scale).sp,
        lineHeight = (52f * scale).sp,
        letterSpacing = (-1.0).sp,
        fontFeatureSettings = "tnum",
      ),
    displayMedium =
      TextStyle(
        fontFamily = JetBrainsMonoFontFamily,
        fontWeight = strongWeight,
        fontSize = (34f * scale).sp,
        lineHeight = (40f * scale).sp,
        letterSpacing = (-0.5).sp,
        fontFeatureSettings = "tnum",
      ),
    headlineMedium =
      TextStyle(
        fontFamily = displayFamily,
        fontWeight = strongWeight,
        fontSize = (22f * scale).sp,
        lineHeight = (28f * scale).sp,
      ),
    titleLarge =
      TextStyle(
        fontFamily = displayFamily,
        fontWeight = strongWeight,
        fontSize = (18f * scale).sp,
        lineHeight = (24f * scale).sp,
      ),
    titleMedium =
      TextStyle(
        fontFamily = bodyFamily,
        fontWeight = strongWeight,
        fontSize = (15f * scale).sp,
        lineHeight = (21f * scale).sp,
      ),
    bodyLarge =
      TextStyle(
        fontFamily = bodyFamily,
        fontWeight = baseWeight,
        fontSize = (15f * scale).sp,
        lineHeight = (21f * scale).sp,
      ),
    bodyMedium =
      TextStyle(
        fontFamily = bodyFamily,
        fontWeight = baseWeight,
        fontSize = (13f * scale).sp,
        lineHeight = (19f * scale).sp,
      ),
    labelLarge =
      TextStyle(
        fontFamily = bodyFamily,
        fontWeight = strongWeight,
        fontSize = (13f * scale).sp,
        lineHeight = (18f * scale).sp,
      ),
    labelMedium =
      TextStyle(
        fontFamily = RobotoMonoFontFamily,
        fontWeight = baseWeight,
        fontSize = (11f * scale).sp,
        lineHeight = (15f * scale).sp,
        fontFeatureSettings = "tnum",
      ),
    labelSmall =
      TextStyle(
        fontFamily = RobotoMonoFontFamily,
        fontWeight = baseWeight,
        fontSize = (10f * scale).sp,
        lineHeight = (14f * scale).sp,
        fontFeatureSettings = "tnum",
      ),
  )
}
