package com.crazylabs.localsendplus.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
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
            entries.firstOrNull { it.key == key } ?: TEAL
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
    val accentOption: AccentOption,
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
    /** Accent-derived outline with contrast against the surrounding surfaces. */
    val focusRing: Color,
) {
    /** Branded action fill with room for a distinct high-contrast focus fill. */
    val primaryButton: Color
        get() = if (isLight) lerp(accent, surface, 0.46f) else lerp(accent, card, 0.58f)

    fun focusRingAgainst(container: Color): Color {
        val fill = container.compositeOver(card).luminance()
        fun contrast(color: Color): Float {
            val ring = color.luminance()
            return (maxOf(fill, ring) + 0.05f) / (minOf(fill, ring) + 0.05f)
        }
        if (contrast(focusRing) >= 3f) return focusRing
        val endpoint = if (contrast(Color.White) > contrast(Color.Black)) Color.White else Color.Black
        val tinted = lerp(focusRing, endpoint, 0.8f)
        return if (contrast(tinted) >= 3f) tinted else endpoint
    }

    /** Tonal focus fill for surfaces that keep their existing text and icon colors. */
    fun focusedSurface(container: Color): Color = accent.copy(alpha = 0.28f).compositeOver(container)

    /** Focus fill for controls that already have a saturated background. */
    fun focusedColor(container: Color): Color =
        lerp(container, if (isLight) Color.Black else Color.White, 0.35f)
}

internal fun darkColors(accent: AccentOption): AppColors {
    val seed = lerp(accent.seed, Color.White, 0.22f)
    return AppColors(
        accentOption = accent,
        isLight = false,
        accent = seed,
        accentSecondary = lerp(seed, Color.White, 0.30f),
        accentGlow = lerp(seed, Color.Black, 0.30f),
        onAccent = Color(0xFF08151C),
        background = Color(0xFF0B111A),
        backgroundAlt = Color(0xFF101A26),
        surface = Color(0xFF101A26),
        card = Color(0xFF182433),
        cardBorder = Color(0xFF314050),
        divider = Color(0xFF233142),
        track = Color(0xFF2A3A4C),
        textPrimary = Color(0xFFF2F4F5),
        textSecondary = Color(0xFFBCC9D7),
        textMuted = Color(0xFF9BABBE),
        success = Color(0xFF43B581),
        warning = Color(0xFFFAA61A),
        error = Color(0xFFC93747),
        incomplete = Color(0xFFFF9800),
        info = Color(0xFF4FC3F7),
        focusRing = lerp(accent.seed, Color.White, 0.38f),
    )
}

internal fun lightColors(accent: AccentOption): AppColors {
    val seed = lerp(accent.seed, Color.Black, if (accent.seed.luminance() > 0.30f) 0.34f else 0.18f)
    return AppColors(
        accentOption = accent,
        isLight = true,
        accent = seed,
        accentSecondary = lerp(seed, Color.Black, 0.22f),
        accentGlow = lerp(seed, Color.Black, 0.34f),
        onAccent = Color.White,
        background = Color(0xFFF1F5F9),
        backgroundAlt = Color(0xFFE6EDF4),
        surface = Color(0xFFFFFFFF),
        card = Color(0xFFFFFFFF),
        cardBorder = Color(0xFFDCE5ED),
        divider = Color(0xFFDBE4ED),
        track = Color(0xFFE2EAF2),
        textPrimary = Color(0xFF102033),
        textSecondary = Color(0xFF495D72),
        textMuted = Color(0xFF5C6D80),
        success = Color(0xFF087650),
        warning = Color(0xFFB87400),
        error = Color(0xFFBC293D),
        incomplete = Color(0xFFC96A00),
        info = Color(0xFF1B7FC4),
        focusRing = seed,
    )
}
