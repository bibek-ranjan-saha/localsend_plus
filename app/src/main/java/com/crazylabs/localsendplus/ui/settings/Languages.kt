package com.crazylabs.localsendplus.ui.settings

/**
 * The languages the app ships with.
 *
 * Names are written in their own language on purpose — someone looking for
 * their language scans for the shape of their own script, not for an English
 * translation of it.
 *
 * Tags are BCP-47 and match the resource folders under `res/`; `null` means
 * "follow the TV", which is the default and what most people will want.
 */
data class LanguageOption(val tag: String?, val label: String)

object LanguageCatalog {

    /** Sentinel shown first; [LanguageOption.tag] is null for it. */
    const val SYSTEM_TAG = ""

    val options: List<LanguageOption> = listOf(
        LanguageOption(null, "System default"),
        LanguageOption("ar", "العربية"),
        LanguageOption("be", "Беларуская"),
        LanguageOption("bn", "বাংলা"),
        LanguageOption("ca", "Català"),
        LanguageOption("cs", "Čeština"),
        LanguageOption("da", "Dansk"),
        LanguageOption("de", "Deutsch"),
        LanguageOption("el", "Ελληνικά"),
        LanguageOption("en", "English"),
        LanguageOption("es", "Español"),
        LanguageOption("et", "Eesti"),
        LanguageOption("fa", "فارسی"),
        LanguageOption("fi", "Suomi"),
        LanguageOption("fr", "Français"),
        LanguageOption("gl", "Galego"),
        LanguageOption("he", "עברית"),
        LanguageOption("hi", "हिन्दी"),
        LanguageOption("hr", "Hrvatski"),
        LanguageOption("hu", "Magyar"),
        LanguageOption("id", "Bahasa Indonesia"),
        LanguageOption("it", "Italiano"),
        LanguageOption("ja", "日本語"),
        LanguageOption("ko", "한국어"),
        LanguageOption("lt", "Lietuvių"),
        LanguageOption("lv", "Latviešu"),
        LanguageOption("mk", "Македонски"),
        LanguageOption("ms", "Bahasa Melayu"),
        LanguageOption("nb", "Norsk bokmål"),
        LanguageOption("nl", "Nederlands"),
        LanguageOption("pl", "Polski"),
        LanguageOption("pt", "Português"),
        LanguageOption("pt-BR", "Português (Brasil)"),
        LanguageOption("ro", "Română"),
        LanguageOption("ru", "Русский"),
        LanguageOption("sk", "Slovenčina"),
        LanguageOption("sl", "Slovenščina"),
        LanguageOption("sr", "Српски"),
        LanguageOption("sv", "Svenska"),
        LanguageOption("th", "ไทย"),
        LanguageOption("tr", "Türkçe"),
        LanguageOption("uk", "Українська"),
        LanguageOption("vi", "Tiếng Việt"),
        LanguageOption("zh-CN", "简体中文"),
        LanguageOption("zh-TW", "繁體中文"),
    )

    fun labelFor(tag: String?): String? =
        options.firstOrNull { it.tag == tag }?.label
}
