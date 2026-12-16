package com.crazylabs.localsendplus.ui.settings

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import com.crazylabs.localsendplus.BuildConfig
import com.crazylabs.localsendplus.R
import com.crazylabs.localsendplus.ui.components.AccentSwatch
import com.crazylabs.localsendplus.ui.components.SectionHeader
import com.crazylabs.localsendplus.ui.components.TvButton
import com.crazylabs.localsendplus.ui.components.TvToggleRow
import com.crazylabs.localsendplus.ui.components.showFocusIndication
import com.crazylabs.localsendplus.ui.theme.AccentOption
import com.crazylabs.localsendplus.ui.theme.AppTheme
import com.crazylabs.localsendplus.ui.theme.ThemeController
import com.crazylabs.localsendplus.ui.theme.ThemeMode

@Composable
internal fun SettingsOptionsList(
    context: Context,
    firstFocus: FocusRequester,
    languageFocus: FocusRequester,
    editNameFocus: FocusRequester,
    privacyFocus: FocusRequester,
    licensesFocus: FocusRequester,
    faqFocus: FocusRequester,
    deviceName: String,
    skipChecksum: Boolean,
    autoAccept: Boolean,
    startOnBoot: Boolean,
    notifyIncoming: Boolean,
    notifyComplete: Boolean,
    notifyIncomplete: Boolean,
    aiIntegration: Boolean,
    isTelevision: Boolean,
    onSkipChecksumChange: (Boolean) -> Unit,
    onAutoAcceptChange: (Boolean) -> Unit,
    onStartOnBootChange: (Boolean) -> Unit,
    onNotifyIncomingChange: (Boolean) -> Unit,
    onNotifyCompleteChange: (Boolean) -> Unit,
    onNotifyIncompleteChange: (Boolean) -> Unit,
    onAiIntegrationChange: (Boolean) -> Unit,
    onOpenLanguage: () -> Unit,
    onEditName: () -> Unit,
    onOpenAbout: (AboutKind) -> Unit,
    onOpenFinderStorage: () -> Unit = {},
) {
    val colors = AppTheme.colors
    val theme by ThemeController.config.collectAsState()
    val showFocus = showFocusIndication()
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        item { SettingsSectionHeader(stringResource(R.string.settings_appearance_section), first = true) }
        item {
            SettingsGroup(
                stringResource(R.string.settings_theme),
                stringResource(if (isTelevision) R.string.settings_theme_desc else R.string.settings_theme_desc_device),
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    ThemeMode.entries.forEach { mode ->
                        val selected = theme.themeMode == mode
                        TvButton(
                            label = stringResource(
                                when (mode) {
                                    ThemeMode.SYSTEM -> R.string.settings_theme_system
                                    ThemeMode.DARK -> R.string.settings_theme_dark
                                    ThemeMode.LIGHT -> R.string.settings_theme_light
                                },
                            ),
                            modifier = if (mode == ThemeMode.SYSTEM) Modifier.focusRequester(firstFocus) else Modifier,
                            compact = true,
                            containerColor = if (selected) colors.accent else colors.surface,
                            contentColor = if (selected) colors.onAccent else colors.textSecondary,
                            onClick = { ThemeController.setThemeMode(context, mode) },
                        )
                    }
                }
            }
        }
        item {
            SettingsGroup(stringResource(R.string.settings_accent), stringResource(R.string.settings_accent_desc)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AccentOption.entries.forEach { option ->
                        AccentSwatch(color = option.seed, selected = theme.accent == option, onClick = { ThemeController.setAccent(context, option) })
                    }
                }
            }
        }
        item {
            SettingsGroup(
                stringResource(R.string.settings_language),
                stringResource(if (isTelevision) R.string.settings_language_desc else R.string.settings_language_desc_device),
            ) {
                TvButton(
                    label = if (theme.languageTag == null) stringResource(R.string.settings_language_system)
                    else LanguageCatalog.labelFor(theme.languageTag) ?: stringResource(R.string.settings_language_system),
                    modifier = Modifier.focusRequester(languageFocus),
                    containerColor = colors.surface,
                    fillWidth = true,
                    onClick = onOpenLanguage,
                )
            }
        }
        if (showFocus) {
            item { SettingsSectionHeader(stringResource(R.string.settings_performance_section)) }
            item {
                TvToggleRow(
                    label = stringResource(R.string.settings_simple_ui),
                    description = stringResource(R.string.settings_simple_ui_desc),
                    checked = theme.simpleUi,
                    onCheckedChange = { ThemeController.setSimpleUi(context, it) },
                )
            }
            item {
                TvToggleRow(
                    label = stringResource(R.string.settings_morph_focus_ring),
                    description = stringResource(R.string.settings_morph_focus_ring_desc),
                    checked = theme.morphFocusRing,
                    onCheckedChange = { ThemeController.setMorphFocusRing(context, it) },
                )
            }
        }
        item { SettingsSectionHeader(stringResource(R.string.settings_device_section)) }
        item {
            SettingsGroup(
                stringResource(R.string.settings_device_name),
                stringResource(if (isTelevision) R.string.settings_device_name_hint else R.string.settings_device_name_hint_device),
            ) {
                Text(text = deviceName, fontSize = 15.sp, color = colors.accent)
                TvButton(
                    label = stringResource(R.string.action_edit),
                    modifier = Modifier.focusRequester(editNameFocus),
                    containerColor = colors.surface,
                    fillWidth = true,
                    onClick = onEditName,
                )
            }
        }
        item { SettingsSectionHeader(stringResource(R.string.settings_network_section)) }
        item {
            TvToggleRow(
                label = stringResource(R.string.settings_skip_checksum),
                description = stringResource(R.string.settings_skip_checksum_desc),
                descriptionColor = if (skipChecksum) colors.warning else colors.textMuted,
                checked = skipChecksum,
                onCheckedChange = onSkipChecksumChange,
            )
        }
        item {
            TvToggleRow(
                label = stringResource(R.string.settings_auto_accept),
                description = stringResource(if (autoAccept) R.string.settings_auto_accept_warning else R.string.settings_auto_accept_desc),
                descriptionColor = if (autoAccept) colors.warning else colors.textMuted,
                checked = autoAccept,
                onCheckedChange = onAutoAcceptChange,
            )
        }
        item {
            TvToggleRow(
                label = stringResource(R.string.settings_start_on_boot),
                description = stringResource(if (isTelevision) R.string.settings_start_on_boot_desc else R.string.settings_start_on_boot_desc_device),
                checked = startOnBoot,
                onCheckedChange = onStartOnBootChange,
            )
        }
        item { SettingsSectionHeader(stringResource(R.string.settings_notifications_section)) }
        item {
            TvToggleRow(
                label = stringResource(R.string.settings_notify_incoming),
                description = stringResource(R.string.settings_notify_incoming_desc),
                checked = notifyIncoming,
                onCheckedChange = onNotifyIncomingChange,
            )
        }
        item {
            TvToggleRow(
                label = stringResource(R.string.settings_notify_complete),
                description = stringResource(R.string.settings_notify_complete_desc),
                checked = notifyComplete,
                onCheckedChange = onNotifyCompleteChange,
            )
        }
        item {
            TvToggleRow(
                label = stringResource(R.string.settings_notify_incomplete),
                description = stringResource(R.string.settings_notify_incomplete_desc),
                descriptionColor = if (notifyIncomplete) colors.textMuted else colors.warning,
                checked = notifyIncomplete,
                onCheckedChange = onNotifyIncompleteChange,
            )
        }
        if (!isTelevision && Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            item { SettingsSectionHeader(stringResource(R.string.settings_quick_tile)) }
            item { InfoRow(stringResource(R.string.settings_quick_tile), null, stringResource(R.string.settings_quick_tile_desc)) }
        }
        if (!isTelevision) {
            item { SettingsSectionHeader("Mac Finder Storage") }
            item {
                NavRow(
                    "Mac Finder Wireless Access",
                    "Expose shared storage over TLS to Unified Finder Storage on macOS",
                ) { onOpenFinderStorage() }
            }
        }
        if (Build.VERSION.SDK_INT >= 36) {
            item { SettingsSectionHeader(stringResource(R.string.settings_ai_section)) }
            item {
                TvToggleRow(
                    label = stringResource(R.string.settings_ai_toggle),
                    description = stringResource(if (isTelevision) R.string.settings_ai_toggle_desc else R.string.settings_ai_toggle_desc_device),
                    checked = aiIntegration,
                    onCheckedChange = onAiIntegrationChange,
                )
            }
        }
        item { SettingsSectionHeader(stringResource(R.string.settings_protocol_section)) }
        item { InfoRow(stringResource(R.string.settings_protocol_section), null, stringResource(R.string.settings_protocol_info, 53317)) }
        item { SettingsSectionHeader(stringResource(R.string.settings_about_section)) }
        item { NavRow(stringResource(R.string.settings_review), stringResource(R.string.settings_review_desc)) { openPlayListing(context) } }
        item {
            NavRow(stringResource(R.string.settings_feedback), stringResource(R.string.settings_feedback_desc)) {
                val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:$FEEDBACK_EMAIL"))
                    .putExtra(Intent.EXTRA_EMAIL, arrayOf(FEEDBACK_EMAIL))
                    .putExtra(Intent.EXTRA_SUBJECT, context.getString(R.string.feedback_subject))
                val chooser = Intent.createChooser(intent, context.getString(R.string.settings_feedback))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                runCatching { context.startActivity(chooser) }
                    .onFailure { openPlayListing(context) }
            }
        }
        item { NavRow(stringResource(R.string.settings_update), stringResource(R.string.settings_update_desc)) { openPlayListing(context) } }
        item {
            InfoRow(
                stringResource(R.string.settings_about_version),
                stringResource(R.string.version_info, BuildConfig.VERSION_NAME),
                stringResource(if (isTelevision) R.string.settings_about_version_desc else R.string.settings_about_version_desc_device),
            )
        }
        item { NavRow(stringResource(R.string.settings_privacy_policy), stringResource(R.string.settings_privacy_policy_desc), Modifier.focusRequester(privacyFocus)) { onOpenAbout(AboutKind.PRIVACY) } }
        item { NavRow(stringResource(R.string.settings_licenses), stringResource(R.string.settings_licenses_desc), Modifier.focusRequester(licensesFocus)) { onOpenAbout(AboutKind.LICENSES) } }
        item { NavRow(stringResource(R.string.settings_faq), stringResource(R.string.settings_faq_desc), Modifier.focusRequester(faqFocus)) { onOpenAbout(AboutKind.FAQ) } }
    }
}

@Composable
private fun SettingsSectionHeader(text: String, first: Boolean = false) {
    SectionHeader(
        text = text,
        modifier = Modifier.padding(start = 5.dp, end = 5.dp, top = if (first) 4.dp else 18.dp, bottom = 2.dp),
    )
}

private const val FEEDBACK_EMAIL = "bibeksahabiki@gmail.com"
