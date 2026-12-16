package com.crazylabs.localsendplus.ui.settings

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.content.res.Configuration
import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Text
import com.crazylabs.localsendplus.BuildConfig
import com.crazylabs.localsendplus.R
import com.crazylabs.localsendplus.ui.components.AccentSwatch
import com.crazylabs.localsendplus.ui.components.LanguagePickerOverlay
import com.crazylabs.localsendplus.ui.components.LocalControlsFocusable
import com.crazylabs.localsendplus.ui.components.ScreenScaffold
import com.crazylabs.localsendplus.ui.components.SectionHeader
import com.crazylabs.localsendplus.ui.components.TvButton
import com.crazylabs.localsendplus.ui.components.TvToggleRow
import com.crazylabs.localsendplus.ui.components.blockFocusWhen
import com.crazylabs.localsendplus.ui.theme.AccentOption
import com.crazylabs.localsendplus.ui.theme.AppTheme
import com.crazylabs.localsendplus.ui.theme.ThemeController
import com.crazylabs.localsendplus.ui.theme.ThemeMode

/**
 * Settings, laid out with the shared TV language:
 *
 * - every actionable line is a focusable row with an outside focus ring, so the
 *   remote can drive the whole screen and nothing is ever a tiny target;
 * - **Appearance** lets the user pick light/dark, an accent colour and a
 *   language, and every choice applies instantly across the app;
 * - read-only lines stay visually quieter and out of the focus path.
 */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun SettingsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val colors = AppTheme.colors
    val theme by ThemeController.config.collectAsState()

    val prefs = remember { context.getSharedPreferences("localsend_prefs", Context.MODE_PRIVATE) }

    var deviceName by remember { mutableStateOf(prefs.getString("device_name", Build.MODEL) ?: Build.MODEL) }
    var skipChecksum by remember { mutableStateOf(prefs.getBoolean("skip_checksum_verification", false)) }
    var autoAccept by remember { mutableStateOf(prefs.getBoolean("auto_accept", false)) }
    var startOnBoot by remember { mutableStateOf(prefs.getBoolean("start_on_boot", false)) }
    var notifyIncoming by remember { mutableStateOf(prefs.getBoolean("notify_incoming", true)) }
    var notifyComplete by remember { mutableStateOf(prefs.getBoolean("notify_complete", true)) }
    var notifyIncomplete by remember { mutableStateOf(prefs.getBoolean("notify_incomplete", true)) }
    var aiIntegration by remember { mutableStateOf(prefs.getBoolean("ai_integration", false)) }
    var showLanguagePicker by remember { mutableStateOf(false) }
    var showNameEditor by remember { mutableStateOf(false) }
    var showFinderStorage by remember { mutableStateOf(false) }
    var finderStorageEnabled by remember {
        mutableStateOf(
            runCatching { com.crazylabs.localsendplus.core.LocalSendCore.settings.finderStorageEnabled }
                .getOrDefault(prefs.getBoolean("finder_storage_enabled", false))
        )
    }
    var aboutKind by remember { mutableStateOf<AboutKind?>(null) }
    val overlayOpen = showLanguagePicker || showNameEditor || showFinderStorage || aboutKind != null

    // Focus the first control on arrival so the remote is useful immediately.
    val firstFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { firstFocus.requestFocus() } }

    // When an overlay closes, focus goes back to the row that opened it — the
    // remote must never end up with nothing focused.
    val languageFocus = remember { FocusRequester() }
    val editNameFocus = remember { FocusRequester() }
    var languageWasOpen by remember { mutableStateOf(false) }
    var nameWasOpen by remember { mutableStateOf(false) }
    LaunchedEffect(showLanguagePicker) {
        if (showLanguagePicker) {
            languageWasOpen = true
        } else if (languageWasOpen) {
            runCatching { languageFocus.requestFocus() }
        }
    }
    LaunchedEffect(showNameEditor) {
        if (showNameEditor) {
            nameWasOpen = true
        } else if (nameWasOpen) {
            runCatching { editNameFocus.requestFocus() }
        }
    }

    // The legal/help rows: remember which one opened an overlay, so focus can
    // return to that exact row when the overlay closes.
    val privacyFocus = remember { FocusRequester() }
    val licensesFocus = remember { FocusRequester() }
    val faqFocus = remember { FocusRequester() }
    var aboutWasOpen by remember { mutableStateOf(false) }
    var lastAboutKind by remember { mutableStateOf<AboutKind?>(null) }
    LaunchedEffect(aboutKind) {
        val open = aboutKind
        if (open != null) {
            aboutWasOpen = true
            lastAboutKind = open
        } else if (aboutWasOpen) {
            val target = when (lastAboutKind) {
                AboutKind.PRIVACY -> privacyFocus
                AboutKind.LICENSES -> licensesFocus
                AboutKind.FAQ -> faqFocus
                null -> null
            }
            target?.let { runCatching { it.requestFocus() } }
        }
    }

    // Quick Settings tiles only exist on phones/tablets: TV launchers have no
    // tile shade, so the whole section is hidden there instead of shown dead.
    val isTelevision = remember(context) {
        (context.resources.configuration.uiMode and Configuration.UI_MODE_TYPE_MASK) ==
            Configuration.UI_MODE_TYPE_TELEVISION
    }

    fun savePrefs() {
        prefs.edit()
            .putString("device_name", deviceName)
            .putBoolean("skip_checksum_verification", skipChecksum)
            .putBoolean("auto_accept", autoAccept)
            .putBoolean("start_on_boot", startOnBoot)
            .putBoolean("notify_incoming", notifyIncoming)
            .putBoolean("notify_complete", notifyComplete)
            .putBoolean("notify_incomplete", notifyIncomplete)
            .putBoolean("ai_integration", aiIntegration)
            .apply()
    }

    /** Renaming writes through to the protocol identity, so discovery picks
     * it up on the next announce without restarting anything. */
    fun saveDeviceName(name: String) {
        val trimmed = name.trim().ifBlank { Build.MODEL }
        deviceName = trimmed
        savePrefs()
        runCatching { com.crazylabs.localsendplus.core.LocalSendCore.settings.deviceName = trimmed }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // While an overlay is up, the page behind it refuses focus entirely —
        // the D-pad can never wander off the dialog (the exact bug where the
        // language list was open but focus sat on the screen behind it).
        CompositionLocalProvider(LocalControlsFocusable provides !overlayOpen) {
            ScreenScaffold(
                title = stringResource(R.string.settings_title),
                onBack = onBack,
                modifier = Modifier.blockFocusWhen(overlayOpen),
            ) {
            SettingsOptionsList(
                context = context,
                firstFocus = firstFocus,
                languageFocus = languageFocus,
                editNameFocus = editNameFocus,
                privacyFocus = privacyFocus,
                licensesFocus = licensesFocus,
                faqFocus = faqFocus,
                deviceName = deviceName,
                skipChecksum = skipChecksum,
                autoAccept = autoAccept,
                startOnBoot = startOnBoot,
                notifyIncoming = notifyIncoming,
                notifyComplete = notifyComplete,
                notifyIncomplete = notifyIncomplete,
                aiIntegration = aiIntegration,
                isTelevision = isTelevision,
                onSkipChecksumChange = {
                    skipChecksum = it
                    com.crazylabs.localsendplus.core.LocalSendCore.settings.skipChecksumVerification = it
                },
                onAutoAcceptChange = { autoAccept = it; savePrefs() },
                onStartOnBootChange = { startOnBoot = it; savePrefs() },
                onNotifyIncomingChange = { notifyIncoming = it; savePrefs() },
                onNotifyCompleteChange = { notifyComplete = it; savePrefs() },
                onNotifyIncompleteChange = { notifyIncomplete = it; savePrefs() },
                onAiIntegrationChange = { aiIntegration = it; savePrefs() },
                onOpenLanguage = { showLanguagePicker = true },
                onEditName = { showNameEditor = true },
                onOpenAbout = { aboutKind = it },
                onOpenFinderStorage = { showFinderStorage = true },
            )
        }
        }

        if (showLanguagePicker) {
            LanguagePickerOverlay(
                currentTag = theme.languageTag,
                onPick = { tag ->
                    ThemeController.setLanguage(context, tag)
                    showLanguagePicker = false
                },
                onDismiss = { showLanguagePicker = false },
            )
        }

        if (showNameEditor) {
            EditNameOverlay(
                initial = deviceName,
                onSave = { name ->
                    saveDeviceName(name)
                    showNameEditor = false
                },
                onDismiss = { showNameEditor = false },
            )
        }

        if (showFinderStorage && !isTelevision) {
            com.crazylabs.localsendplus.finderstorage.FinderStorageSettingsOverlay(
                context = context,
                enabled = finderStorageEnabled,
                onToggleEnabled = { enabled ->
                    finderStorageEnabled = enabled
                    com.crazylabs.localsendplus.core.LocalSendCore.setFinderStorageEnabled(enabled)
                },
                onClose = { showFinderStorage = false },
            )
        }

        val openAbout = aboutKind
        if (openAbout != null) {
            AboutTextOverlay(
                title = stringResource(
                    when (openAbout) {
                        AboutKind.PRIVACY -> R.string.settings_privacy_policy
                        AboutKind.LICENSES -> R.string.settings_licenses
                        AboutKind.FAQ -> R.string.settings_faq
                    }
                ),
                body = when (openAbout) {
                    AboutKind.PRIVACY -> stringResource(R.string.about_privacy_body)
                    AboutKind.LICENSES ->
                        stringResource(R.string.about_licenses_body) + "\n\n" +
                            stringResource(R.string.open_source_notice)
                    AboutKind.FAQ -> stringResource(if (isTelevision) R.string.about_faq_body else R.string.about_faq_body_device)
                },
                onDismiss = { aboutKind = null },
            )
        }
    }
}
