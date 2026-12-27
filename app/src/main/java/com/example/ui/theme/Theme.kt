package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

@Immutable
data class PitchScoreColors(
    val isDark: Boolean,
    val background: Color,
    val surface: Color,
    val surfaceElevated: Color,
    val surfaceTonal: Color,
    val keyLipNeutral: Color,
    val divider: Color,
    val keyBorderSubtle: Color,

    val heroGradientStart: Color,
    val heroGradientMid: Color,
    val heroGradientEnd: Color,
    val heroAccent: Color,
    val heroInk: Color,
    val heroInkMuted: Color,
    val heroChipBg: Color,
    val heroWicketInk: Color,

    val inkPrimary: Color,
    val inkSecondary: Color,
    val inkMuted: Color,

    val fourStart: Color,
    val fourEnd: Color,
    val fourLip: Color,
    val fourSoft: Color,
    val fourInk: Color,

    val sixStart: Color,
    val sixEnd: Color,
    val sixLip: Color,
    val sixSoft: Color,

    val extraStart: Color,
    val extraEnd: Color,
    val extraLip: Color,
    val extraSoft: Color,
    val extraInk: Color,

    val wicketStart: Color,
    val wicketEnd: Color,
    val wicketLip: Color,
    val wicketSoft: Color,
    val wicketInk: Color,

    val undoBg: Color,
    val undoBorder: Color,
    val undoInk: Color
)

private val DaylightPalette = PitchScoreColors(
    isDark = false,
    background = LightBackground,
    surface = LightSurface,
    surfaceElevated = LightSurfaceElevated,
    surfaceTonal = LightSurfaceTonal,
    keyLipNeutral = LightSurfaceLip,
    divider = LightDivider,
    keyBorderSubtle = Color(0xFFDAD5CA),
    heroGradientStart = LightHeroStart,
    heroGradientMid = LightHeroMid,
    heroGradientEnd = LightHeroEnd,
    heroAccent = LightHeroAccent,
    heroInk = PureWhite,
    heroInkMuted = Color(0xFFB4C0B9),
    heroChipBg = Color(0x22FFFFFF),
    heroWicketInk = Color(0xFFF87171),
    inkPrimary = LightInkPrimary,
    inkSecondary = LightInkSecondary,
    inkMuted = LightInkMuted,
    fourStart = LightGreenStart,
    fourEnd = LightGreenEnd,
    fourLip = LightGreenLip,
    fourSoft = LightGreenSoft,
    fourInk = LightGreenInk,
    sixStart = LightSixStart,
    sixEnd = LightSixEnd,
    sixLip = LightSixLip,
    sixSoft = Color(0xFFE0ECFF),
    extraStart = LightAmberStart,
    extraEnd = LightAmberEnd,
    extraLip = LightAmberLip,
    extraSoft = LightAmberSoft,
    extraInk = LightAmberInk,
    wicketStart = LightCrimsonStart,
    wicketEnd = LightCrimsonEnd,
    wicketLip = LightCrimsonLip,
    wicketSoft = LightCrimsonSoft,
    wicketInk = LightCrimsonInk,
    undoBg = Color(0xFFE7E4DC),
    undoBorder = Color(0xFFB8B2A5),
    undoInk = LightInkPrimary
)

private val FloodlightDarkPalette = PitchScoreColors(
    isDark = true,
    background = DarkBackground,
    surface = DarkSurface,
    surfaceElevated = DarkSurfaceElevated,
    surfaceTonal = DarkSurfaceTonal,
    keyLipNeutral = DarkSurfaceLip,
    divider = DarkDivider,
    keyBorderSubtle = Color(0xFF2D333B),
    heroGradientStart = DarkHeroStart,
    heroGradientMid = DarkHeroMid,
    heroGradientEnd = DarkHeroEnd,
    heroAccent = DarkHeroAccent,
    heroInk = DarkInkPrimary,
    heroInkMuted = Color(0xFF9BA8A1),
    heroChipBg = Color(0x1FFFFFFF),
    heroWicketInk = Color(0xFFF87171),
    inkPrimary = DarkInkPrimary,
    inkSecondary = DarkInkSecondary,
    inkMuted = DarkInkMuted,
    fourStart = DarkGreenStart,
    fourEnd = DarkGreenEnd,
    fourLip = DarkGreenLip,
    fourSoft = DarkGreenSoft,
    fourInk = DarkGreenInk,
    sixStart = DarkSixStart,
    sixEnd = DarkSixEnd,
    sixLip = DarkSixLip,
    sixSoft = Color(0xFF15294A),
    extraStart = DarkAmberStart,
    extraEnd = DarkAmberEnd,
    extraLip = DarkAmberLip,
    extraSoft = DarkAmberSoft,
    extraInk = DarkAmberInk,
    wicketStart = DarkCrimsonStart,
    wicketEnd = DarkCrimsonEnd,
    wicketLip = DarkCrimsonLip,
    wicketSoft = DarkCrimsonSoft,
    wicketInk = DarkCrimsonInk,
    undoBg = Color(0xFF1F2328),
    undoBorder = Color(0xFF343A42),
    undoInk = DarkInkPrimary
)

val LocalPitchScoreColors = staticCompositionLocalOf { DaylightPalette }

private val DaylightColorScheme = lightColorScheme(
    primary = LightHeroStart,
    onPrimary = PureWhite,
    primaryContainer = LightSurfaceTonal,
    onPrimaryContainer = LightInkPrimary,
    secondary = LightGreenStart,
    onSecondary = PureWhite,
    secondaryContainer = LightGreenSoft,
    onSecondaryContainer = LightGreenInk,
    tertiary = LightAmberStart,
    onTertiary = PureWhite,
    tertiaryContainer = LightAmberSoft,
    onTertiaryContainer = LightAmberInk,
    error = LightCrimsonEnd,
    onError = PureWhite,
    errorContainer = LightCrimsonSoft,
    onErrorContainer = LightCrimsonInk,
    background = LightBackground,
    onBackground = LightInkPrimary,
    surface = LightSurface,
    onSurface = LightInkPrimary,
    surfaceVariant = LightSurfaceTonal,
    onSurfaceVariant = LightInkSecondary,
    outline = Color(0xFF94A3B8),
    outlineVariant = LightDivider
)

private val FloodlightColorScheme = darkColorScheme(
    primary = DarkHeroAccent,
    onPrimary = Color(0xFF042619),
    primaryContainer = DarkSurfaceTonal,
    onPrimaryContainer = DarkInkPrimary,
    secondary = DarkGreenStart,
    onSecondary = Color(0xFF032318),
    secondaryContainer = DarkGreenSoft,
    onSecondaryContainer = DarkGreenInk,
    tertiary = DarkAmberStart,
    onTertiary = Color(0xFF2B1700),
    tertiaryContainer = DarkAmberSoft,
    onTertiaryContainer = DarkAmberInk,
    error = DarkCrimsonStart,
    onError = PureWhite,
    errorContainer = DarkCrimsonSoft,
    onErrorContainer = DarkCrimsonInk,
    background = DarkBackground,
    onBackground = DarkInkPrimary,
    surface = DarkSurface,
    onSurface = DarkInkPrimary,
    surfaceVariant = DarkSurfaceElevated,
    onSurfaceVariant = DarkInkSecondary,
    outline = Color(0xFF3C5373),
    outlineVariant = DarkDivider
)

val PitchScoreShapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(22.dp)
)

object PitchTheme {
    val colors: PitchScoreColors
        @Composable
        @ReadOnlyComposable
        get() = LocalPitchScoreColors.current
}

@Composable
fun PitchScoreTheme(
    darkTheme: Boolean = false,
    content: @Composable () -> Unit
) {
    val palette = if (darkTheme) FloodlightDarkPalette else DaylightPalette
    val colorScheme = if (darkTheme) FloodlightColorScheme else DaylightColorScheme

    CompositionLocalProvider(LocalPitchScoreColors provides palette) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = PitchScoreTypography,
            shapes = PitchScoreShapes,
            content = content
        )
    }
}
