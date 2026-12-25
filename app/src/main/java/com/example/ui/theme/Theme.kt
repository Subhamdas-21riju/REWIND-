package com.example.ui.theme

import android.app.Activity
import android.provider.Settings
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.example.data.model.ThemePreference

val LocalReducedMotion = staticCompositionLocalOf { false }

private val OneUiShapes = Shapes(
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(26.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

private val LightColorScheme = lightColorScheme(
    primary = AccentTeal,
    secondary = AccentBlue,
    background = LightBg,
    surface = LightSurfaceSolid,
    surfaceVariant = LightSurfaceMuted,
    onPrimary = Color.White,
    onSecondary = Color.White,
    onBackground = LightTextPrimary,
    onSurface = LightTextPrimary,
    onSurfaceVariant = LightTextSecondary,
    outline = LightBorder,
    error = WastedRed
)

private val DarkColorScheme = darkColorScheme(
    primary = DarkExtraColors.accentTeal,
    secondary = DarkExtraColors.accentBlue,
    background = DarkBg,
    surface = DarkSurfaceSolid,
    surfaceVariant = DarkSurfaceMuted,
    onPrimary = Color(0xFF0B0C0E),
    onSecondary = Color(0xFF0B0C0E),
    onBackground = DarkTextPrimary,
    onSurface = DarkTextPrimary,
    onSurfaceVariant = DarkTextSecondary,
    outline = DarkBorder,
    error = DarkExtraColors.wasted
)

private val AmoledColorScheme = darkColorScheme(
    primary = AmoledExtraColors.accentTeal,
    secondary = AmoledExtraColors.accentBlue,
    background = AmoledBg,
    surface = AmoledSurfaceSolid,
    surfaceVariant = AmoledSurfaceMuted,
    onPrimary = Color(0xFF000000),
    onSecondary = Color(0xFF000000),
    onBackground = AmoledTextPrimary,
    onSurface = AmoledTextPrimary,
    onSurfaceVariant = AmoledTextSecondary,
    outline = AmoledBorder,
    error = AmoledExtraColors.wasted
)

@Composable
fun RewindTheme(
    themePreference: ThemePreference = ThemePreference.SYSTEM,
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val useAmoled = themePreference == ThemePreference.AMOLED
    val useDark = when (themePreference) {
        ThemePreference.SYSTEM -> systemDark
        ThemePreference.LIGHT -> false
        ThemePreference.DARK, ThemePreference.AMOLED -> true
    }

    val context = LocalContext.current
    val reducedMotion = remember(context) {
        runCatching {
            val scale = Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f
            )
            scale == 0f
        }.getOrDefault(false)
    }

    val extras = when {
        useAmoled -> AmoledExtraColors
        useDark -> DarkExtraColors
        else -> LightExtraColors
    }
    val colorScheme = when {
        useAmoled -> AmoledColorScheme
        useDark -> DarkColorScheme
        else -> LightColorScheme
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !useDark
                isAppearanceLightNavigationBars = !useDark
            }
        }
    }

    CompositionLocalProvider(
        LocalRewindColors provides extras,
        LocalReducedMotion provides reducedMotion
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = RewindTypography,
            shapes = OneUiShapes,
            content = content
        )
    }
}

object RewindTheme {
    val colors: RewindExtraColors
        @Composable get() = LocalRewindColors.current
}
