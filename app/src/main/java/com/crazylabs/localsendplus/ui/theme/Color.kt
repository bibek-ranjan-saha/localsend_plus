package com.crazylabs.localsendplus.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import com.crazylabs.localsendplus.R

/**
 * Accent colours the user can pick from in Settings, so the app can be made
 * their own. Only the accent changes — the neutral surfaces stay tuned for
 * contrast on a TV, which keeps every combination readable.
 */
enum class AccentOption(val key: String, val labelRes: Int, val seed: Color) {
    INDIGO("indigo", R.string.accent_indigo, Color(0xFF5865F2)),
    VIOLET("violet", R.string.accent_violet, Color(0xFFA855F7)),
    ROSE("rose", R.string.accent_rose, Color(0xFFF43F5E)),
    AMBER("amber", R.string.accent_amber, Color(0xFFF59E0B)),
    EMERALD("emerald", R.string.accent_emerald, Color(0xFF10B981)),
    TEAL("teal", R.string.accent_teal, Color(0xFF14B8A6)),
    SKY("sky", R.string.accent_sky, Color(0xFF0EA5E9)),
    SLATE("slate", R.string.accent_slate, Color(0xFF7C89B8));

    companion object {
        fun fromKey(key: String?): AccentOption =
            entries.firstOrNull { it.key == key } ?: INDIGO
    }
}

/**
 * The app's semantic palette for one (mode, accent) pair.
 *
 * Screens never hardcode colours; they read [AppTheme.colors], so switching to
 * light mode or a new accent restyles the whole app instantly and consistently.
 */
@Immutable
data class AppColors(
    val isLight: Boolean,
    val accent: Color,
    val accentSecondary: Color,
    val accentGlow: Color,
    val onAccent: Color,
    val background: Color,
    val backgroundAlt: Color,
    val surface: Color,
    val card: Color,
    val cardBorder: Color,
    val divider: Color,
    val track: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val success: Color,
    val warning: Color,
    val error: Color,
    val incomplete: Color,
    val info: Color,
)

internal fun darkColors(accent: AccentOption): AppColors {
    val seed = accent.seed
    return AppColors(
        isLight = false,
        accent = seed,
        accentSecondary = lerp(seed, Color.White, 0.30f),
        accentGlow = lerp(seed, Color.Black, 0.30f),
        onAccent = Color.White,
        background = Color(0xFF0B0D17),
        backgroundAlt = Color(0xFF141A33),
        surface = Color(0xFF131629),
        card = Color(0xFF1C2140),
        cardBorder = Color(0xFF2A3057),
        divider = Color(0xFF232848),
        track = Color(0xFF2A3157),
        textPrimary = Color(0xFFF7F8FF),
        textSecondary = Color(0xFFAEB5D6),
        textMuted = Color(0xFF6E76A0),
        success = Color(0xFF43B581),
        warning = Color(0xFFFAA61A),
        error = Color(0xFFF04747),
        incomplete = Color(0xFFFF9800),
        info = Color(0xFF4FC3F7),
    )
}

internal fun lightColors(accent: AccentOption): AppColors {
    val seed = accent.seed
    return AppColors(
        isLight = true,
        accent = seed,
        accentSecondary = lerp(seed, Color.Black, 0.22f),
        accentGlow = lerp(seed, Color.Black, 0.34f),
        onAccent = Color.White,
        background = Color(0xFFF4F6FC),
        backgroundAlt = Color(0xFFE8ECF9),
        surface = Color(0xFFFFFFFF),
        card = Color(0xFFFFFFFF),
        cardBorder = Color(0xFFDCE1F0),
        divider = Color(0xFFE3E7F3),
        track = Color(0xFFD7DCEB),
        textPrimary = Color(0xFF101427),
        textSecondary = Color(0xFF4B5375),
        textMuted = Color(0xFF7A83A6),
        success = Color(0xFF1E9E6A),
        warning = Color(0xFFB87400),
        error = Color(0xFFD3383B),
        incomplete = Color(0xFFC96A00),
        info = Color(0xFF1B7FC4),
    )
}
