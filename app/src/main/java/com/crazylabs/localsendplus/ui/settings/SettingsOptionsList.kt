package com.crazylabs.localsendplus.ui.settings

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.crazylabs.localsendplus.BuildConfig
import com.crazylabs.localsendplus.R
import com.crazylabs.localsendplus.ui.components.AccentSwatch
import com.crazylabs.localsendplus.ui.components.AppIconKind
import com.crazylabs.localsendplus.ui.components.RequestInitialFocus
import com.crazylabs.localsendplus.ui.components.SectionHeader
import com.crazylabs.localsendplus.ui.components.TvButton
import com.crazylabs.localsendplus.ui.components.TvToggleRow
import com.crazylabs.localsendplus.ui.theme.AccentOption
import com.crazylabs.localsendplus.ui.theme.AppTheme
import com.crazylabs.localsendplus.ui.theme.FocusStyle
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
    finderFocus: FocusRequester,
    deviceName: String,
    skipChecksum: Boolean,
    publishSharedCopy: Boolean,
    autoAccept: Boolean,
    startOnBoot: Boolean,
    notifyIncoming: Boolean,
    notifyComplete: Boolean,
    notifyIncomplete: Boolean,
    aiIntegration: Boolean,
    isTelevision: Boolean,
    onSkipChecksumChange: (Boolean) -> Unit,
    onPublishSharedCopyChange: (Boolean) -> Unit,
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
    var category by rememberSaveable { mutableStateOf(SettingsCategory.DEVICE) }
    val entryCategory = remember { category }
    RequestInitialFocus(firstFocus)
    fun LazyListScope.optionsFor(section: SettingsCategory) {
        when (section) {
            SettingsCategory.DEVICE -> {
                item {
                    NavRow(
                        label = stringResource(R.string.settings_device_name),
                        description = deviceName,
                        modifier = Modifier.focusRequester(editNameFocus),
                        descriptionMaxLines = 1,
                        onClick = onEditName,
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
                // BuildConfig.IS_TV is a compile-time constant, so the TV release
                // strips these phone/tablet-only rows entirely.
                if (!BuildConfig.IS_TV && !isTelevision && Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                    item { SettingsSectionHeader(stringResource(R.string.settings_quick_tile)) }
                    item { InfoRow(stringResource(R.string.settings_quick_tile), null, stringResource(R.string.settings_quick_tile_desc)) }
                }
                if (!BuildConfig.IS_TV && !isTelevision) {
                    item { SettingsSectionHeader("Mac Finder Storage") }
                    item {
                        NavRow(
                            "Mac Finder Wireless Access",
                            "Expose shared storage over TLS to Unified Finder Storage on macOS",
                            modifier = Modifier.focusRequester(finderFocus),
                            onClick = onOpenFinderStorage,
                        )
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
            }
            SettingsCategory.APPEARANCE -> {
                item {
                    SettingsGroup(
                        stringResource(R.string.settings_theme),
                        stringResource(if (isTelevision) R.string.settings_theme_desc else R.string.settings_theme_desc_device),
                    ) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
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
                                    compact = true,
                                    containerColor = if (selected) colors.accent else colors.surface,
                                    contentColor = if (selected) colors.onAccent else colors.textSecondary,
                                    selected = selected,
                                    onClick = { ThemeController.setThemeMode(context, mode) },
                                )
                            }
                        }
                    }
                }
                item {
                    SettingsGroup(stringResource(R.string.settings_accent), stringResource(R.string.settings_accent_desc)) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            AccentOption.entries.forEach { option ->
                                AccentSwatch(
                                    color = option.seed,
                                    selected = theme.accent == option,
                                    label = stringResource(option.labelRes),
                                    onClick = { ThemeController.setAccent(context, option) },
                                )
                            }
                        }
                    }
                }
                item {
                    SettingsGroup(
                        stringResource(R.string.settings_focus_style),
                        stringResource(R.string.settings_focus_style_desc),
                    ) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            FocusStyle.entries.forEach { style ->
                                val selected = theme.focusStyle == style
                                TvButton(
                                    label = stringResource(
                                        when (style) {
                                            FocusStyle.RING -> R.string.settings_focus_style_ring
                                            FocusStyle.NORMAL -> R.string.settings_focus_style_normal
                                        },
                                    ),
                                    compact = true,
                                    containerColor = if (selected) colors.accent else colors.surface,
                                    contentColor = if (selected) colors.onAccent else colors.textSecondary,
                                    selected = selected,
                                    onClick = { ThemeController.setFocusStyle(context, style) },
                                )
                            }
                        }
                    }
                }
                item {
                    val ringSelected = theme.focusStyle == FocusStyle.RING
                    TvToggleRow(
                        label = stringResource(R.string.settings_morph_focus_ring),
                        description = stringResource(R.string.settings_morph_focus_ring_desc),
                        checked = theme.morphFocusRing,
                        onCheckedChange = { ThemeController.setMorphFocusRing(context, it) },
                        enabled = ringSelected,
                        focusable = ringSelected,
                    )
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
                item { SettingsSectionHeader(stringResource(R.string.settings_performance_section)) }
                item {
                    TvToggleRow(
                        label = stringResource(R.string.settings_simple_ui),
                        description = stringResource(R.string.settings_simple_ui_desc),
                        checked = theme.simpleUi,
                        onCheckedChange = { ThemeController.setSimpleUi(context, it) },
                    )
                }
            }
            SettingsCategory.NETWORK -> {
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
                        label = stringResource(R.string.settings_playable_copy),
                        description = stringResource(R.string.settings_playable_copy_desc),
                        descriptionColor = if (!publishSharedCopy) colors.warning else colors.textMuted,
                        checked = publishSharedCopy,
                        onCheckedChange = onPublishSharedCopyChange,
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
                item { SettingsSectionHeader(stringResource(R.string.settings_protocol_section)) }
                item { InfoRow(stringResource(R.string.settings_protocol_section), null, stringResource(R.string.settings_protocol_info, 53317)) }
            }
            SettingsCategory.NOTIFICATIONS -> {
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
            }
            SettingsCategory.ABOUT -> {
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
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth >= 640.dp
        val categories: @Composable () -> Unit = {
            SettingsCategory.entries.forEach { entry ->
                val active = entry == category
                TvButton(
                    label = stringResource(entry.label),
                    modifier = if (entry == entryCategory) Modifier.focusRequester(firstFocus) else Modifier,
                    icon = if (wide) entry.icon else null,
                    fillWidth = wide,
                    compact = !wide,
                    containerColor = if (active) colors.accent else if (wide) Color.Transparent else colors.card,
                    selected = active,
                    onClick = { category = entry },
                )
            }
        }
        val options: @Composable (Modifier) -> Unit = { modifier ->
            key(category) {
                LazyColumn(
                    modifier = modifier.focusGroup(),
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    optionsFor(category)
                }
            }
        }

        if (wide) {
            Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(28.dp)) {
                Column(
                    modifier = Modifier.width(218.dp).verticalScroll(rememberScrollState())
                        .focusGroup().padding(vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) { categories() }
                options(Modifier.weight(1f).fillMaxHeight())
            }
        } else {
            Column(Modifier.fillMaxSize()) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth().focusGroup().padding(bottom = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) { categories() }
                options(Modifier.weight(1f).fillMaxWidth())
            }
        }
    }
}

private enum class SettingsCategory(val label: Int, val icon: AppIconKind) {
    DEVICE(R.string.settings_device_section, AppIconKind.PHONE),
    APPEARANCE(R.string.settings_appearance_section, AppIconKind.IMAGE),
    NETWORK(R.string.settings_network_section, AppIconKind.WIFI),
    NOTIFICATIONS(R.string.settings_notifications_section, AppIconKind.VOLUME),
    ABOUT(R.string.settings_about_section, AppIconKind.FILE),
}

@Composable
private fun SettingsSectionHeader(text: String) {
    SectionHeader(
        text = text,
        modifier = Modifier.padding(start = 5.dp, end = 5.dp, top = 14.dp, bottom = 2.dp),
    )
}

private const val FEEDBACK_EMAIL = "bibeksahabiki@gmail.com"
