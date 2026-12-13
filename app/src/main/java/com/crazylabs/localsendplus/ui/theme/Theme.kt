package com.crazylabs.localsendplus.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.darkColorScheme
import androidx.tv.material3.lightColorScheme

/**
 * The current palette. Screens read it through [AppTheme.colors] rather than
 * importing fixed constants, which is what makes light mode and custom accents
 * work everywhere without touching each component.
 */
val LocalAppColors = staticCompositionLocalOf { darkColors(AccentOption.TEAL) }

/**
 * True when the user turned on "Simple UI": decorative motion is skipped
 * everywhere it is read (focus pop, sonar rings, radar sweep, appear fades).
 * Provided by [LocalSendPlusTheme] so a single preference slows the whole app
 * down gracefully on old hardware.
 */
val LocalSimpleUi = staticCompositionLocalOf { false }

/**
 * True when the user enabled the shared morphing focus ring in Settings.
 */
val LocalMorphFocusRing = staticCompositionLocalOf { false }

object AppTheme {
    val colors: AppColors
        @Composable
        @ReadOnlyComposable
        get() = LocalAppColors.current

    val simpleUi: Boolean
        @Composable
        @ReadOnlyComposable
        get() = LocalSimpleUi.current

    val morphFocusRing: Boolean
        @Composable
        @ReadOnlyComposable
        get() = LocalMorphFocusRing.current
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun LocalSendPlusTheme(content: @Composable () -> Unit) {
    val config by ThemeController.config.collectAsState()

    val dark = when (config.themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
    }

    val colors = if (dark) darkColors(config.accent) else lightColors(config.accent)

    val scheme = if (dark) {
        darkColorScheme(
            primary = colors.accent,
            onPrimary = colors.onAccent,
            primaryContainer = colors.accentGlow,
            onPrimaryContainer = colors.textPrimary,
            secondary = colors.accentSecondary,
            onSecondary = colors.onAccent,
            background = colors.background,
            onBackground = colors.textPrimary,
            surface = colors.surface,
            onSurface = colors.textPrimary,
            surfaceVariant = colors.card,
            onSurfaceVariant = colors.textSecondary,
            error = colors.error,
            onError = colors.onAccent,
        )
    } else {
        lightColorScheme(
            primary = colors.accent,
            onPrimary = colors.onAccent,
            primaryContainer = colors.accentGlow,
            onPrimaryContainer = colors.textPrimary,
            secondary = colors.accentSecondary,
            onSecondary = colors.onAccent,
            background = colors.background,
            onBackground = colors.textPrimary,
            surface = colors.surface,
            onSurface = colors.textPrimary,
            surfaceVariant = colors.card,
            onSurfaceVariant = colors.textSecondary,
            error = colors.error,
            onError = colors.onAccent,
        )
    }

    CompositionLocalProvider(
        LocalAppColors provides colors,
        LocalSimpleUi provides config.simpleUi,
        LocalMorphFocusRing provides config.morphFocusRing,
    ) {
        MaterialTheme(colorScheme = scheme, content = content)
    }
}
