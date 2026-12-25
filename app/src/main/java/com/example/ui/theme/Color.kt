package com.example.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

// Brand Accent (Ice Blue & Pearl Ceramic)
val AccentTeal = Color(0xFF006EE6)
val AccentBlue = Color(0xFF1D6FD8)
val AccentTealBright = Color(0xFF38BDF8)

// Semantic & Chart Palette (Nordic Sage, Glacier Blue & Coral)
val ProductiveGreen = Color(0xFF2A9D8F)
val ProductiveGreenBgLight = Color(0x162A9D8F)
val ProductiveGreenBgDark = Color(0x284FD1C5)

val NeutralSlate = Color(0xFF7C96B6)
val NeutralSlateBgLight = Color(0x187C96B6)
val NeutralSlateBgDark = Color(0x268AA7CC)

val WastedRed = Color(0xFFE06D6A)
val WastedRedBgLight = Color(0x18E06D6A)
val WastedRedBgDark = Color(0x2AF28482)

val WarningAmber = Color(0xFFD4943A)
val WarningAmberBgLight = Color(0x1AD4943A)
val WarningAmberBgDark = Color(0x2AF3BA63)

val HarshOrange = Color(0xFFDE7D5B)
val HarshOrangeBgLight = Color(0x1ADE7D5B)
val HarshOrangeBgDark = Color(0x2AF39A7D)

// Capsule 5-state colors
val CapsuleBlue = Color(0xFF1D6FD8)
val CapsuleGreen = Color(0xFF2A9D8F)
val CapsuleYellow = Color(0xFFD4943A)
val CapsuleOrange = Color(0xFFDE7D5B)
val CapsuleRed = Color(0xFFE06D6A)

// Light Theme Surfaces (Pearl Ceramic & Glacier Ice)
val LightBg = Color(0xFFF5F8FC)
val LightSurfaceGlass = Color(0xF2FFFFFF)
val LightSurfaceSolid = Color(0xFFFFFFFF)
val LightSurfaceMuted = Color(0xFFEBF1F8)
val LightTextPrimary = Color(0xFF0D1726)
val LightTextSecondary = Color(0xFF4E5E75)
val LightTextTertiary = Color(0xFF7B8BA3)
val LightBorder = Color(0x140D1726)
val LightBorderStrong = Color(0x26006EE6)
val LightNavGlass = Color(0xE6F4F8FE)
val LightNavPill = Color(0x24006EE6)

// Dark Theme Surfaces (Midnight Sapphire Companion)
val DarkBg = Color(0xFF090F1A)
val DarkSurfaceGlass = Color(0xE0111B2E)
val DarkSurfaceSolid = Color(0xFF111B2E)
val DarkSurfaceMuted = Color(0xFF19263E)
val DarkTextPrimary = Color(0xFFF1F5FA)
val DarkTextSecondary = Color(0xFF9FB0C7)
val DarkTextTertiary = Color(0xFF6A7D99)
val DarkBorder = Color(0x16FFFFFF)
val DarkBorderStrong = Color(0x2A38BDF8)
val DarkNavGlass = Color(0xE0121D32)
val DarkNavPill = Color(0x2E38BDF8)

// Wrapped & Hero Accent Constants (Harmonized with Ice Blue & Nordic Sage)
val WrappedSpotifyGreen = Color(0xFF38BDF8)
val WrappedSurfaceDark = Color(0xFF0B1528)
val WrappedPink = Color(0xFF3B82F6)
val WrappedOrange = Color(0xFF0EA5E9)
val WrappedPurple = Color(0xFF1E3A8A)
val WrappedForest = Color(0xFF0E4D48)
val WrappedEmerald = Color(0xFF2A9D8F)
val WrappedMagenta = Color(0xFF2563EB)

@Immutable
data class RewindExtraColors(
    val isDark: Boolean,
    val surfaceGlass: Color,
    val surfaceMuted: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textTertiary: Color,
    val border: Color,
    val borderStrong: Color,
    val navGlass: Color,
    val navBorder: Color,
    val navPill: Color,
    val productive: Color,
    val productiveBg: Color,
    val neutral: Color,
    val neutralBg: Color,
    val wasted: Color,
    val wastedBg: Color,
    val warning: Color,
    val warningBg: Color,
    val harsh: Color,
    val harshBg: Color,
    val accentTeal: Color,
    val accentBlue: Color,
    val accentSoft: Color,
    val meshTopLeft: Color,
    val meshTopRight: Color
)

val LightExtraColors = RewindExtraColors(
    isDark = false,
    surfaceGlass = LightSurfaceGlass,
    surfaceMuted = LightSurfaceMuted,
    textPrimary = LightTextPrimary,
    textSecondary = LightTextSecondary,
    textTertiary = LightTextTertiary,
    border = LightBorder,
    borderStrong = LightBorderStrong,
    navGlass = LightNavGlass,
    navBorder = Color(0x24006EE6),
    navPill = LightNavPill,
    productive = ProductiveGreen,
    productiveBg = ProductiveGreenBgLight,
    neutral = NeutralSlate,
    neutralBg = NeutralSlateBgLight,
    wasted = WastedRed,
    wastedBg = WastedRedBgLight,
    warning = WarningAmber,
    warningBg = WarningAmberBgLight,
    harsh = HarshOrange,
    harshBg = HarshOrangeBgLight,
    accentTeal = AccentTeal,
    accentBlue = AccentBlue,
    accentSoft = Color(0x14006EE6),
    meshTopLeft = Color(0x1C38BDF8),
    meshTopRight = Color(0x14006EE6)
)

val DarkExtraColors = RewindExtraColors(
    isDark = true,
    surfaceGlass = DarkSurfaceGlass,
    surfaceMuted = DarkSurfaceMuted,
    textPrimary = DarkTextPrimary,
    textSecondary = DarkTextSecondary,
    textTertiary = DarkTextTertiary,
    border = DarkBorder,
    borderStrong = DarkBorderStrong,
    navGlass = DarkNavGlass,
    navBorder = Color(0x2438BDF8),
    navPill = DarkNavPill,
    productive = Color(0xFF4FD1C5),
    productiveBg = ProductiveGreenBgDark,
    neutral = Color(0xFF8AA7CC),
    neutralBg = NeutralSlateBgDark,
    wasted = Color(0xFFF28482),
    wastedBg = WastedRedBgDark,
    warning = Color(0xFFF3BA63),
    warningBg = WarningAmberBgDark,
    harsh = Color(0xFFF39A7D),
    harshBg = HarshOrangeBgDark,
    accentTeal = Color(0xFF38BDF8),
    accentBlue = Color(0xFF60A5FA),
    accentSoft = Color(0x2438BDF8),
    meshTopLeft = Color(0x240EA5E9),
    meshTopRight = Color(0x1E2563EB)
)

val LocalRewindColors = staticCompositionLocalOf { LightExtraColors }
