package com.example.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

// Brand Accent (Samsung One UI Blue)
val AccentTeal = Color(0xFF2563EB)
val AccentBlue = Color(0xFF0284C7)
val AccentTealBright = Color(0xFF3B82F6)

// Semantic Colors
val ProductiveGreen = Color(0xFF2E7D5B)
val ProductiveGreenBgLight = Color(0x1F2E7D5B)
val ProductiveGreenBgDark = Color(0x2E34A874)

val NeutralSlate = Color(0xFF6B7B93)
val NeutralSlateBgLight = Color(0x1A6B7B93)
val NeutralSlateBgDark = Color(0x298798B3)

val WastedRed = Color(0xFFC04646)
val WastedRedBgLight = Color(0x21C04646)
val WastedRedBgDark = Color(0x30E05E5E)

val WarningAmber = Color(0xFFB5891B)
val WarningAmberBgLight = Color(0x24B5891B)
val WarningAmberBgDark = Color(0x30D4A62E)

val HarshOrange = Color(0xFFC96F28)
val HarshOrangeBgLight = Color(0x24C96F28)
val HarshOrangeBgDark = Color(0x30E68A3E)

// Capsule 5-state colors
val CapsuleBlue = Color(0xFF2563EB)
val CapsuleGreen = Color(0xFF16A34A)
val CapsuleYellow = Color(0xFFCA8A04)
val CapsuleOrange = Color(0xFFEA580C)
val CapsuleRed = Color(0xFFDC2626)

// Light Theme Surfaces
val LightBg = Color(0xFFF3F4F6)
val LightSurfaceGlass = Color(0xE6FFFFFF)
val LightSurfaceSolid = Color(0xFFFFFFFF)
val LightSurfaceMuted = Color(0xFFEBEDF0)
val LightTextPrimary = Color(0xFF14171C)
val LightTextSecondary = Color(0xFF5D6673)
val LightTextTertiary = Color(0xFF838D9A)
val LightBorder = Color(0x1414171C)
val LightBorderStrong = Color(0x2414171C)
val LightNavGlass = Color(0xA6FFFFFF)
val LightNavPill = Color(0x222563EB)

// Dark Theme Surfaces (OLED Charcoal)
val DarkBg = Color(0xFF0C0D10)
val DarkSurfaceGlass = Color(0xE017191E)
val DarkSurfaceSolid = Color(0xFF17191E)
val DarkSurfaceMuted = Color(0xFF22252C)
val DarkTextPrimary = Color(0xFFF3F5F8)
val DarkTextSecondary = Color(0xFF9BA4B2)
val DarkTextTertiary = Color(0xFF6F7887)
val DarkBorder = Color(0x14FFFFFF)
val DarkBorderStrong = Color(0x24FFFFFF)
val DarkNavGlass = Color(0xA8181B22)
val DarkNavPill = Color(0x2C3B82F6)

// Wrapped Spotify-Inspired Constants
val WrappedSpotifyGreen = Color(0xFF1ED760)
val WrappedSurfaceDark = Color(0xFF121212)
val WrappedPink = Color(0xFFFF2E93)
val WrappedOrange = Color(0xFFFF6B2B)
val WrappedPurple = Color(0xFF2D1065)
val WrappedForest = Color(0xFF0B3B24)
val WrappedEmerald = Color(0xFF14833B)
val WrappedMagenta = Color(0xFFC81D77)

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
    navBorder = Color(0x1714171C),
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
    accentSoft = Color(0x1F2563EB),
    meshTopLeft = Color(0x162563EB),
    meshTopRight = Color(0x120EA5E9)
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
    navBorder = Color(0x1AFFFFFF),
    navPill = DarkNavPill,
    productive = Color(0xFF47B382),
    productiveBg = ProductiveGreenBgDark,
    neutral = Color(0xFF8C9CB5),
    neutralBg = NeutralSlateBgDark,
    wasted = Color(0xFFE56A6A),
    wastedBg = WastedRedBgDark,
    warning = Color(0xFFE0B23A),
    warningBg = WarningAmberBgDark,
    harsh = Color(0xFFEB8F46),
    harshBg = HarshOrangeBgDark,
    accentTeal = Color(0xFF3B82F6),
    accentBlue = Color(0xFF38BDF8),
    accentSoft = Color(0x283B82F6),
    meshTopLeft = Color(0x212563EB),
    meshTopRight = Color(0x1C38BDF8)
)

val LocalRewindColors = staticCompositionLocalOf { LightExtraColors }
