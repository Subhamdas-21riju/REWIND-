package com.example.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

// Brand Accent (Glacier Cobalt & Deep Emerald)
val AccentTeal = Color(0xFF0066E0)
val AccentBlue = Color(0xFF2563EB)
val AccentTealBright = Color(0xFF22C58B)

// Semantic & Chart Palette (Refined Editorial Emerald, Quartz Slate & Crimson Rose)
val ProductiveGreen = Color(0xFF0D9468)
val ProductiveGreenBgLight = Color(0x160D9468)
val ProductiveGreenBgDark = Color(0x2622C58B)

val NeutralSlate = Color(0xFF64748B)
val NeutralSlateBgLight = Color(0x1664748B)
val NeutralSlateBgDark = Color(0x248E95A2)

val WastedRed = Color(0xFFE11D48)
val WastedRedBgLight = Color(0x16E11D48)
val WastedRedBgDark = Color(0x28F44369)

val WarningAmber = Color(0xFFD97706)
val WarningAmberBgLight = Color(0x1AD97706)
val WarningAmberBgDark = Color(0x28F59E0B)

val HarshOrange = Color(0xFFEA580C)
val HarshOrangeBgLight = Color(0x1AEA580C)
val HarshOrangeBgDark = Color(0x28FB923C)

// Capsule 5-state colors
val CapsuleBlue = Color(0xFF2563EB)
val CapsuleGreen = Color(0xFF0D9468)
val CapsuleYellow = Color(0xFFD97706)
val CapsuleOrange = Color(0xFFEA580C)
val CapsuleRed = Color(0xFFE11D48)

// Light Theme Surfaces (Pearl Ceramic & Glacier Ice)
val LightBg = Color(0xFFF5F8FC)
val LightSurfaceGlass = Color(0xF5FFFFFF)
val LightSurfaceSolid = Color(0xFFFFFFFF)
val LightSurfaceMuted = Color(0xFFEBF1F8)
val LightTextPrimary = Color(0xFF0D1726)
val LightTextSecondary = Color(0xFF4E5E75)
val LightTextTertiary = Color(0xFF7B8BA3)
val LightBorder = Color(0x140D1726)
val LightBorderStrong = Color(0x260066E0)
val LightNavGlass = Color(0xE6F4F8FE)
val LightNavPill = Color(0x240066E0)

// Dark Theme Surfaces (Neutral Carbon Obsidian — Zero Blue Cast)
val DarkBg = Color(0xFF0B0C0E)
val DarkSurfaceGlass = Color(0xEB15171B)
val DarkSurfaceSolid = Color(0xFF15171B)
val DarkSurfaceMuted = Color(0xFF1F2228)
val DarkTextPrimary = Color(0xFFF4F4F5)
val DarkTextSecondary = Color(0xFFA1A1AA)
val DarkTextTertiary = Color(0xFF71717A)
val DarkBorder = Color(0x18FFFFFF)
val DarkBorderStrong = Color(0x4260A5FA)
val DarkNavGlass = Color(0xCC16181D)
val DarkNavPill = Color(0x263B82F6)

// AMOLED Theme Surfaces (True Pitch-Black OLED #000000)
val AmoledBg = Color(0xFF000000)
val AmoledSurfaceGlass = Color(0xFF090A0C)
val AmoledSurfaceSolid = Color(0xFF090A0C)
val AmoledSurfaceMuted = Color(0xFF131519)
val AmoledTextPrimary = Color(0xFFFFFFFF)
val AmoledTextSecondary = Color(0xFF9CA3AF)
val AmoledTextTertiary = Color(0xFF6B7280)
val AmoledBorder = Color(0x20FFFFFF)
val AmoledBorderStrong = Color(0x4860A5FA)
val AmoledNavGlass = Color(0xB8040507)
val AmoledNavPill = Color(0x2C3B82F6)

// Wrapped & Hero Accent Constants (Clean Graphite & Editorial Accents)
val WrappedSpotifyGreen = Color(0xFF22C58B)
val WrappedSurfaceDark = Color(0xFF121418)
val WrappedPink = Color(0xFFE11D48)
val WrappedOrange = Color(0xFF0D9468)
val WrappedPurple = Color(0xFF1E222A)
val WrappedForest = Color(0xFF0F3D2E)
val WrappedEmerald = Color(0xFF0D9468)
val WrappedMagenta = Color(0xFF333945)

@Immutable
data class RewindExtraColors(
    val isDark: Boolean,
    val isAmoled: Boolean = false,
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
    val meshTopRight: Color,
    val chartGradientProd: Pair<Color, Color>,
    val chartGradientNeutral: Pair<Color, Color>,
    val chartGradientWasted: Pair<Color, Color>
)

val LightExtraColors = RewindExtraColors(
    isDark = false,
    isAmoled = false,
    surfaceGlass = LightSurfaceGlass,
    surfaceMuted = LightSurfaceMuted,
    textPrimary = LightTextPrimary,
    textSecondary = LightTextSecondary,
    textTertiary = LightTextTertiary,
    border = LightBorder,
    borderStrong = LightBorderStrong,
    navGlass = LightNavGlass,
    navBorder = Color(0x240066E0),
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
    accentSoft = Color(0x140066E0),
    meshTopLeft = Color(0x1C38BDF8),
    meshTopRight = Color(0x140066E0),
    chartGradientProd = Color(0xFF059669) to Color(0xFF34D399),
    chartGradientNeutral = Color(0xFF475569) to Color(0xFF94A3B8),
    chartGradientWasted = Color(0xFFE11D48) to Color(0xFFFB7185)
)

val DarkExtraColors = RewindExtraColors(
    isDark = true,
    isAmoled = false,
    surfaceGlass = DarkSurfaceGlass,
    surfaceMuted = DarkSurfaceMuted,
    textPrimary = DarkTextPrimary,
    textSecondary = DarkTextSecondary,
    textTertiary = DarkTextTertiary,
    border = DarkBorder,
    borderStrong = DarkBorderStrong,
    navGlass = DarkNavGlass,
    navBorder = Color(0x263B82F6),
    navPill = DarkNavPill,
    productive = Color(0xFF22C58B),
    productiveBg = ProductiveGreenBgDark,
    neutral = Color(0xFF8E95A2),
    neutralBg = NeutralSlateBgDark,
    wasted = Color(0xFFF44369),
    wastedBg = WastedRedBgDark,
    warning = Color(0xFFF59E0B),
    warningBg = WarningAmberBgDark,
    harsh = Color(0xFFFB923C),
    harshBg = HarshOrangeBgDark,
    accentTeal = Color(0xFF3B82F6),
    accentBlue = Color(0xFF60A5FA),
    accentSoft = Color(0x223B82F6),
    meshTopLeft = Color(0x0C3B82F6),
    meshTopRight = Color(0x08FFFFFF),
    chartGradientProd = Color(0xFF10B981) to Color(0xFF4ADE80),
    chartGradientNeutral = Color(0xFF71717A) to Color(0xFFA1A1AA),
    chartGradientWasted = Color(0xFFE11D48) to Color(0xFFFB7185)
)

val AmoledExtraColors = DarkExtraColors.copy(
    isDark = true,
    isAmoled = true,
    surfaceGlass = AmoledSurfaceGlass,
    surfaceMuted = AmoledSurfaceMuted,
    textPrimary = AmoledTextPrimary,
    textSecondary = AmoledTextSecondary,
    textTertiary = AmoledTextTertiary,
    border = AmoledBorder,
    borderStrong = AmoledBorderStrong,
    navGlass = AmoledNavGlass,
    navBorder = Color(0x303B82F6),
    navPill = AmoledNavPill,
    meshTopLeft = Color.Transparent,
    meshTopRight = Color.Transparent
)

val LocalRewindColors = staticCompositionLocalOf { LightExtraColors }
