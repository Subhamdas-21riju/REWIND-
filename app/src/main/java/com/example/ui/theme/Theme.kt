package com.example.ui.theme

import android.app.Activity
import android.provider.Settings
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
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

@Composable
fun RewindTheme(
    themePreference: ThemePreference = ThemePreference.SYSTEM,
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val useDark = when (themePreference) {
        ThemePreference.SYSTEM -> systemDark
        ThemePreference.LIGHT -> false
        ThemePreference.DARK -> true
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

    val targetExtras = if (useDark) DarkExtraColors else LightExtraColors
    val dur = if (reducedMotion) 0 else 280
    val animBg = animateColorAsState(if (useDark) DarkBg else LightBg, tween(dur), label = "bg").value
    val animSurface = animateColorAsState(if (useDark) DarkSurfaceSolid else LightSurfaceSolid, tween(dur), label = "surf").value
    val animText = animateColorAsState(targetExtras.textPrimary, tween(dur), label = "txt").value
    val animGlass = animateColorAsState(targetExtras.surfaceGlass, tween(dur), label = "glass").value
    val animMuted = animateColorAsState(targetExtras.surfaceMuted, tween(dur), label = "muted").value

    val animatedExtras = targetExtras.copy(
        surfaceGlass = animGlass,
        surfaceMuted = animMuted,
        textPrimary = animText
    )

    val colorScheme = if (useDark) {
        darkColorScheme(
            primary = animatedExtras.accentTeal,
            secondary = animatedExtras.accentBlue,
            background = animBg,
            surface = animSurface,
            surfaceVariant = animMuted,
            onPrimary = Color.White,
            onSecondary = Color.White,
            onBackground = animText,
            onSurface = animText,
            onSurfaceVariant = animatedExtras.textSecondary,
            outline = animatedExtras.border,
            error = animatedExtras.wasted
        )
    } else {
        lightColorScheme(
            primary = animatedExtras.accentTeal,
            secondary = animatedExtras.accentBlue,
            background = animBg,
            surface = animSurface,
            surfaceVariant = animMuted,
            onPrimary = Color.White,
            onSecondary = Color.White,
            onBackground = animText,
            onSurface = animText,
            onSurfaceVariant = animatedExtras.textSecondary,
            outline = animatedExtras.border,
            error = animatedExtras.wasted
        )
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
        LocalRewindColors provides animatedExtras,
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
