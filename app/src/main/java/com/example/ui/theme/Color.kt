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

// Dark Theme Surfaces (Neutral Carbon Obsidian — Zero Blue Cast)
val DarkBg = Color(0xFF0B0C0E)
val DarkSurfaceGlass = Color(0xEA16181D)
val DarkSurfaceSolid = Color(0xFF15171B)
val DarkSurfaceMuted = Color(0xFF20232A)
val DarkTextPrimary = Color(0xFFF3F4F6)
val DarkTextSecondary = Color(0xFFA1A7B3)
val DarkTextTertiary = Color(0xFF6E7582)
val DarkBorder = Color(0x17FFFFFF)
val DarkBorderStrong = Color(0x2BFFFFFF)
val DarkNavGlass = Color(0xD817191E)
val DarkNavPill = Color(0x22FFFFFF)

// Wrapped & Hero Accent Constants (Clean Graphite & Nordic Accents)
val WrappedSpotifyGreen = Color(0xFF38C6B4)
val WrappedSurfaceDark = Color(0xFF14161B)
val WrappedPink = Color(0xFFE06D6A)
val WrappedOrange = Color(0xFF2A9D8F)
val WrappedPurple = Color(0xFF20242C)
val WrappedForest = Color(0xFF133E3A)
val WrappedEmerald = Color(0xFF2A9D8F)
val WrappedMagenta = Color(0xFF3A4454)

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
    navBorder = Color(0x24FFFFFF),
    navPill = DarkNavPill,
    productive = Color(0xFF3CC2B2),
    productiveBg = ProductiveGreenBgDark,
    neutral = Color(0xFF8AA3C4),
    neutralBg = NeutralSlateBgDark,
    wasted = Color(0xFFF07B78),
    wastedBg = WastedRedBgDark,
    warning = Color(0xFFF3BA63),
    warningBg = WarningAmberBgDark,
    harsh = Color(0xFFF39A7D),
    harshBg = HarshOrangeBgDark,
    accentTeal = Color(0xFF3CC2B2),
    accentBlue = Color(0xFF829EC2),
    accentSoft = Color(0x18FFFFFF),
    meshTopLeft = Color(0x0AFFFFFF),
    meshTopRight = Color(0x06FFFFFF)
)

val LocalRewindColors = staticCompositionLocalOf { LightExtraColors }
