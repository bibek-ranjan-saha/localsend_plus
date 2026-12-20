package com.crazylabs.localsendplus.ui.theme

import android.content.Context
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import com.crazylabs.localsendplus.core.FirebaseEvents
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** How the app picks between light and dark surfaces. */
enum class ThemeMode(val key: String) {
    SYSTEM("system"),
    DARK("dark"),
    LIGHT("light");

    companion object {
        fun fromKey(key: String?): ThemeMode = entries.firstOrNull { it.key == key } ?: SYSTEM
    }
}

enum class FocusStyle(val key: String) {
    RING("ring"),
    NORMAL("normal");

    companion object {
        fun fromKey(key: String?): FocusStyle = entries.firstOrNull { it.key == key } ?: NORMAL
    }
}

/** Everything the user can change about how the app looks and speaks. */
data class ThemeConfig(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val accent: AccentOption = AccentOption.TEAL,
    /** BCP-47 tag, or null to follow the system language. */
    val languageTag: String? = null,
    /**
     * Strips the decorative motion — no infinite transfer
     * loops, no appear animations. Made for old TV boxes whose GPU would
     * otherwise spend every frame animating decorations nobody is watching.
     */
    val simpleUi: Boolean = false,
    val focusStyle: FocusStyle = FocusStyle.NORMAL,
    /**
     * Enables the Prime-Video-style shared focus ring that morphs across
     * controls. Disabled by default.
     */
    val morphFocusRing: Boolean = false,
)

/**
 * Single source of truth for appearance preferences.
 *
 * Kept as a tiny process-wide object (no DI) so the theme can be read before
 * anything else is wired up, and so a change in Settings restyles the whole app
 * through one [StateFlow] — no activity restart needed for colour or mode.
 *
 * Language is the exception: it is delegated to [AppCompatDelegate] so the
 * platform applies the locale correctly to resources everywhere, including
 * notifications and the Quick Settings tiles.
 */
object ThemeController {

    private const val PREFS = "localsend_prefs"
    private const val KEY_MODE = "theme_mode"
    private const val KEY_ACCENT = "accent_key"
    private const val KEY_LANGUAGE = "language_tag"
    private const val KEY_SIMPLE_UI = "simple_ui"
    private const val KEY_FOCUS_STYLE = "focus_style"
    private const val KEY_MORPH_FOCUS_RING = "morph_focus_ring"

    private val _config = MutableStateFlow(ThemeConfig())
    val config: StateFlow<ThemeConfig> = _config.asStateFlow()

    /** Reads stored preferences. Safe to call more than once. */
    fun init(context: Context) {
        val prefs = prefs(context)
        _config.value = ThemeConfig(
            themeMode = ThemeMode.fromKey(prefs.getString(KEY_MODE, null)),
            accent = AccentOption.fromKey(prefs.getString(KEY_ACCENT, null)),
            languageTag = prefs.getString(KEY_LANGUAGE, null),
            simpleUi = prefs.getBoolean(KEY_SIMPLE_UI, false),
            focusStyle = FocusStyle.fromKey(prefs.getString(KEY_FOCUS_STYLE, null)),
            morphFocusRing = prefs.getBoolean(KEY_MORPH_FOCUS_RING, false),
        )
    }

    /**
     * The saved language, read straight from disk.
     *
     * Needed from `attachBaseContext`, which runs before [init] and before the
     * activity exists — this is how the chosen language survives a restart on
     * Android 12 and older, where there is no system per-app language store.
     */
    fun storedLanguageTag(context: Context): String? =
        prefs(context).getString(KEY_LANGUAGE, null)

    fun setThemeMode(context: Context, mode: ThemeMode) {
        FirebaseEvents.track("preference_changed", "setting" to "theme", "value" to mode.key)
        prefs(context).edit().putString(KEY_MODE, mode.key).apply()
        _config.update { it.copy(themeMode = mode) }
    }

    fun setAccent(context: Context, accent: AccentOption) {
        FirebaseEvents.track("preference_changed", "setting" to "accent", "value" to accent.key)
        prefs(context).edit().putString(KEY_ACCENT, accent.key).apply()
        _config.update { it.copy(accent = accent) }
    }

    /** Toggles the low-motion "Simple UI" mode. Applies instantly. */
    fun setSimpleUi(context: Context, enabled: Boolean) {
        FirebaseEvents.track("preference_changed", "setting" to "simple_ui", "enabled" to enabled)
        prefs(context).edit().putBoolean(KEY_SIMPLE_UI, enabled).apply()
        _config.update { it.copy(simpleUi = enabled) }
    }

    fun setFocusStyle(context: Context, style: FocusStyle) {
        FirebaseEvents.track("preference_changed", "setting" to "focus_style", "value" to style.key)
        prefs(context).edit().putString(KEY_FOCUS_STYLE, style.key).apply()
        _config.update { it.copy(focusStyle = style) }
    }

    /** Toggles the morphing focus ring overlay. Disabled by default. */
    fun setMorphFocusRing(context: Context, enabled: Boolean) {
        FirebaseEvents.track("preference_changed", "setting" to "morph_focus_ring", "enabled" to enabled)
        prefs(context).edit().putBoolean(KEY_MORPH_FOCUS_RING, enabled).apply()
        _config.update { it.copy(morphFocusRing = enabled) }
    }

    /**
     * Applies a language immediately. Passing null returns to the system
     * language. The platform recreates activities as needed.
     */
    fun setLanguage(context: Context, tag: String?) {
        FirebaseEvents.track("preference_changed", "setting" to "language", "value" to (tag ?: "system"))
        val editor = prefs(context).edit()
        if (tag == null) editor.remove(KEY_LANGUAGE) else editor.putString(KEY_LANGUAGE, tag)
        editor.apply()

        val locales = if (tag == null) {
            LocaleListCompat.getEmptyLocaleList()
        } else {
            LocaleListCompat.forLanguageTags(tag)
        }
        AppCompatDelegate.setApplicationLocales(locales)

        _config.update { it.copy(languageTag = tag) }
    }

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
