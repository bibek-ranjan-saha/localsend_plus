package com.crazylabs.localsendplus.ui.settings

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.content.res.Configuration
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.snap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Surface
import androidx.tv.material3.SurfaceDefaults
import androidx.tv.material3.Text
import com.crazylabs.localsendplus.BuildConfig
import com.crazylabs.localsendplus.R
import com.crazylabs.localsendplus.ui.components.AccentSwatch
import com.crazylabs.localsendplus.ui.components.LanguagePickerOverlay
import com.crazylabs.localsendplus.ui.components.LocalControlsFocusable
import com.crazylabs.localsendplus.ui.components.ScreenScaffold
import com.crazylabs.localsendplus.ui.components.SectionHeader
import com.crazylabs.localsendplus.ui.components.TvButton
import com.crazylabs.localsendplus.ui.components.TvFocusFrame
import com.crazylabs.localsendplus.ui.components.TvToggleRow
import com.crazylabs.localsendplus.ui.components.rememberClickSound
import com.crazylabs.localsendplus.ui.components.rememberFocusScale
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
    var autoAccept by remember { mutableStateOf(prefs.getBoolean("auto_accept", false)) }
    var startOnBoot by remember { mutableStateOf(prefs.getBoolean("start_on_boot", false)) }
    var notifyIncoming by remember { mutableStateOf(prefs.getBoolean("notify_incoming", true)) }
    var notifyComplete by remember { mutableStateOf(prefs.getBoolean("notify_complete", true)) }
    var notifyIncomplete by remember { mutableStateOf(prefs.getBoolean("notify_incomplete", true)) }
    var aiIntegration by remember { mutableStateOf(prefs.getBoolean("ai_integration", false)) }
    var showLanguagePicker by remember { mutableStateOf(false) }
    var showNameEditor by remember { mutableStateOf(false) }
    var aboutKind by remember { mutableStateOf<AboutKind?>(null) }
    val overlayOpen = showLanguagePicker || showNameEditor || aboutKind != null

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
            ) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
            // ── Appearance ────────────────────────────────────────────────
            item { SectionHeader(stringResource(R.string.settings_appearance_section)) }

            item {
                SettingsGroup(
                    label = stringResource(R.string.settings_theme),
                    description = stringResource(R.string.settings_theme_desc),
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
                                    }
                                ),
                                modifier = if (mode == ThemeMode.SYSTEM) {
                                    Modifier.focusRequester(firstFocus)
                                } else {
                                    Modifier
                                },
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
                SettingsGroup(
                    label = stringResource(R.string.settings_accent),
                    description = stringResource(R.string.settings_accent_desc),
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AccentOption.entries.forEach { option ->
                            AccentSwatch(
                                color = option.seed,
                                selected = theme.accent == option,
                                onClick = { ThemeController.setAccent(context, option) },
                            )
                        }
                    }
                }
            }

            item {
                SettingsGroup(
                    label = stringResource(R.string.settings_language),
                    description = stringResource(R.string.settings_language_desc),
                ) {
                    TvButton(
                        label = if (theme.languageTag == null) {
                            stringResource(R.string.settings_language_system)
                        } else {
                            LanguageCatalog.labelFor(theme.languageTag)
                                ?: stringResource(R.string.settings_language_system)
                        },
                        modifier = Modifier.focusRequester(languageFocus),
                        containerColor = colors.surface,
                        fillWidth = true,
                        onClick = { showLanguagePicker = true },
                    )
                }
            }

            // ── Performance ───────────────────────────────────────────────
            item { SectionHeader(stringResource(R.string.settings_performance_section)) }
            item {
                TvToggleRow(
                    label = stringResource(R.string.settings_simple_ui),
                    description = stringResource(R.string.settings_simple_ui_desc),
                    checked = theme.simpleUi,
                    onCheckedChange = { ThemeController.setSimpleUi(context, it) },
                )
            }

            // ── Device ────────────────────────────────────────────────────
            item { SectionHeader(stringResource(R.string.settings_device_section)) }
            item {
                SettingsGroup(
                    label = stringResource(R.string.settings_device_name),
                    description = stringResource(R.string.settings_device_name_hint),
                ) {
                    Text(
                        text = deviceName,
                        fontSize = 15.sp,
                        color = colors.accent,
                    )
                    TvButton(
                        label = stringResource(R.string.action_edit),
                        modifier = Modifier.focusRequester(editNameFocus),
                        containerColor = colors.surface,
                        fillWidth = true,
                        onClick = { showNameEditor = true },
                    )
                }
            }

            // ── Network ───────────────────────────────────────────────────
            item { SectionHeader(stringResource(R.string.settings_network_section)) }
            item {
                TvToggleRow(
                    label = stringResource(R.string.settings_auto_accept),
                    description = if (autoAccept) {
                        stringResource(R.string.settings_auto_accept_warning)
                    } else {
                        stringResource(R.string.settings_auto_accept_desc)
                    },
                    descriptionColor = if (autoAccept) colors.warning else colors.textMuted,
                    checked = autoAccept,
                    onCheckedChange = { autoAccept = it; savePrefs() },
                )
            }
            item {
                TvToggleRow(
                    label = stringResource(R.string.settings_start_on_boot),
                    description = stringResource(R.string.settings_start_on_boot_desc),
                    checked = startOnBoot,
                    onCheckedChange = { startOnBoot = it; savePrefs() },
                )
            }

            // ── Notifications ─────────────────────────────────────────────
            item { SectionHeader(stringResource(R.string.settings_notifications_section)) }
            item {
                TvToggleRow(
                    label = stringResource(R.string.settings_notify_incoming),
                    description = stringResource(R.string.settings_notify_incoming_desc),
                    checked = notifyIncoming,
                    onCheckedChange = { notifyIncoming = it; savePrefs() },
                )
            }
            item {
                TvToggleRow(
                    label = stringResource(R.string.settings_notify_complete),
                    description = stringResource(R.string.settings_notify_complete_desc),
                    checked = notifyComplete,
                    onCheckedChange = { notifyComplete = it; savePrefs() },
                )
            }
            item {
                TvToggleRow(
                    label = stringResource(R.string.settings_notify_incomplete),
                    description = stringResource(R.string.settings_notify_incomplete_desc),
                    descriptionColor = if (notifyIncomplete) colors.textMuted else colors.warning,
                    checked = notifyIncomplete,
                    onCheckedChange = { notifyIncomplete = it; savePrefs() },
                )
            }

            // ── Quick Settings tile (phone/tablet only) ───────────────────
            if (!isTelevision && Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                item { SectionHeader(stringResource(R.string.settings_quick_tile)) }
                item {
                    InfoRow(
                        label = stringResource(R.string.settings_quick_tile),
                        value = null,
                        description = stringResource(R.string.settings_quick_tile_desc),
                    )
                }
            }

            // ── AI integration (API 36+) ──────────────────────────────────
            if (Build.VERSION.SDK_INT >= 36) {
                item { SectionHeader(stringResource(R.string.settings_ai_section)) }
                item {
                    TvToggleRow(
                        label = stringResource(R.string.settings_ai_toggle),
                        description = stringResource(R.string.settings_ai_toggle_desc),
                        checked = aiIntegration,
                        onCheckedChange = { aiIntegration = it; savePrefs() },
                    )
                }
            }

            // ── Protocol ──────────────────────────────────────────────────
            item { SectionHeader(stringResource(R.string.settings_protocol_section)) }
            item {
                InfoRow(
                    label = stringResource(R.string.settings_protocol_section),
                    value = null,
                    description = stringResource(R.string.settings_protocol_info, 53317),
                )
            }

            // ── About ─────────────────────────────────────────────────────
            // Version, privacy policy, licences and FAQ — the "required
            // paperwork" every store listing expects, readable on the TV.
            item { SectionHeader(stringResource(R.string.settings_about_section)) }
            item {
                NavRow(label = stringResource(R.string.settings_review), description = stringResource(R.string.settings_review_desc),
                    onClick = { openPlayListing(context) })
            }
            item {
                NavRow(label = stringResource(R.string.settings_feedback), description = stringResource(R.string.settings_feedback_desc),
                    onClick = {
                        val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:"))
                            .putExtra(Intent.EXTRA_SUBJECT, context.getString(R.string.feedback_subject))
                        runCatching { context.startActivity(Intent.createChooser(intent, context.getString(R.string.settings_feedback))) }
                    })
            }
            item {
                NavRow(label = stringResource(R.string.settings_update), description = stringResource(R.string.settings_update_desc),
                    onClick = { openPlayListing(context) })
            }
            item {
                InfoRow(
                    label = stringResource(R.string.settings_about_version),
                    value = stringResource(R.string.version_info, BuildConfig.VERSION_NAME),
                    description = stringResource(R.string.settings_about_version_desc),
                )
            }
            item {
                NavRow(
                    label = stringResource(R.string.settings_privacy_policy),
                    description = stringResource(R.string.settings_privacy_policy_desc),
                    modifier = Modifier.focusRequester(privacyFocus),
                    onClick = { aboutKind = AboutKind.PRIVACY },
                )
            }
            item {
                NavRow(
                    label = stringResource(R.string.settings_licenses),
                    description = stringResource(R.string.settings_licenses_desc),
                    modifier = Modifier.focusRequester(licensesFocus),
                    onClick = { aboutKind = AboutKind.LICENSES },
                )
            }
            item {
                NavRow(
                    label = stringResource(R.string.settings_faq),
                    description = stringResource(R.string.settings_faq_desc),
                    modifier = Modifier.focusRequester(faqFocus),
                    onClick = { aboutKind = AboutKind.FAQ },
                )
            }

            item { Spacer(Modifier.height(28.dp)) }
            }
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
                    AboutKind.FAQ -> stringResource(R.string.about_faq_body)
                },
                onDismiss = { aboutKind = null },
            )
        }
    }
}

private fun openPlayListing(context: Context) {
    val uri = Uri.parse("market://details?id=${context.packageName}")
    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        .onFailure {
            runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=${context.packageName}"))) }
        }
}

/**
 * A titled block of controls. The block itself is not focusable — only the
 * controls inside it are — so the remote never gets stuck on a decorative card.
 */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun SettingsGroup(
    label: String,
    description: String,
    content: @Composable () -> Unit,
) {
    val colors = AppTheme.colors
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = SurfaceDefaults.colors(containerColor = colors.card),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column {
                Text(
                    text = label,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textPrimary,
                )
                Text(
                    text = description,
                    fontSize = 13.sp,
                    color = colors.textMuted,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
            content()
        }
    }
}

/** A read-only line. Not focusable on purpose — there is nothing to activate. */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun InfoRow(label: String, value: String?, description: String) {
    val colors = AppTheme.colors
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = SurfaceDefaults.colors(containerColor = colors.card),
    ) {
        Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 18.dp)) {
            Text(text = label, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = colors.textPrimary)
            if (value != null) {
                Text(
                    text = value,
                    fontSize = 15.sp,
                    color = colors.accent,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
            Text(
                text = description,
                fontSize = 13.sp,
                color = colors.textMuted,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
    }
}

/**
 * Device-name editor.
 *
 * A plain text field inside the standard dialog shell: typing on a TV goes
 * through the system on-screen keyboard, so the field grabs focus on open and
 * the Done key saves. Blank input falls back to the device model rather than
 * saving an empty name that would confuse other devices.
 */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun EditNameOverlay(
    initial: String,
    onSave: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = AppTheme.colors
    var text by remember { mutableStateOf(TextFieldValue(initial)) }

    // Focus starts on the primary action (Done), not on Cancel — pressing OK
    // straight away does the thing the user came here for. One D-pad press up
    // reaches the field to type; OK there opens the keyboard.
    val saveFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { saveFocus.requestFocus() } }
    BackHandler { onDismiss() }

    Box(
        modifier = Modifier.fillMaxSize().background(Color(0xCC000000)),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            modifier = Modifier.widthIn(max = 560.dp).fillMaxWidth(0.95f),
            shape = RoundedCornerShape(18.dp),
            colors = SurfaceDefaults.colors(containerColor = colors.card),
        ) {
            Column(modifier = Modifier.padding(24.dp)) {
                Text(
                    text = stringResource(R.string.device_name_title),
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = stringResource(R.string.settings_device_name_hint),
                    fontSize = 13.sp,
                    color = colors.textMuted,
                )
                Spacer(Modifier.height(16.dp))

                BasicTextField(
                    value = text,
                    onValueChange = { text = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    textStyle = TextStyle(
                        fontSize = 17.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.textPrimary,
                    ),
                    cursorBrush = SolidColor(colors.accent),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(
                        onDone = { onSave(text.text) },
                    ),
                    decorationBox = { innerTextField ->
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(colors.surface, RoundedCornerShape(12.dp))
                                .border(2.dp, colors.accent, RoundedCornerShape(12.dp))
                                .padding(horizontal = 18.dp, vertical = 16.dp),
                        ) {
                            innerTextField()
                        }
                    },
                )

                Spacer(Modifier.height(16.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TvButton(
                        label = stringResource(R.string.cancel),
                        onClick = onDismiss,
                    )
                    TvButton(
                        label = stringResource(R.string.settings_save),
                        modifier = Modifier.focusRequester(saveFocus),
                        primary = true,
                        onClick = { onSave(text.text) },
                    )
                }
            }
        }
    }
}

/** Which legal/help page an overlay is showing. */
private enum class AboutKind { PRIVACY, LICENSES, FAQ }

/**
 * A settings line that opens a reading page: same focus language as the toggle
 * rows (outside ring + shared pop), but a chevron instead of a switch, because
 * it navigates rather than flips.
 */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun NavRow(
    label: String,
    description: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val colors = AppTheme.colors
    val gate = LocalControlsFocusable.current
    val cornerRadius = 14.dp
    var focused by remember { mutableStateOf(false) }
    val clickSound = rememberClickSound()
    val tint by animateColorAsState(
        targetValue = if (focused) lerp(colors.card, colors.accent, 0.14f) else colors.card,
        animationSpec = if (AppTheme.simpleUi) snap() else tween(150),
        label = "navRowTint",
    )
    val scale = rememberFocusScale(focused)
    TvFocusFrame(
        focused = focused,
        cornerRadius = cornerRadius,
        ringColor = colors.accent,
        modifier = modifier.graphicsLayer {
            scaleX = scale
            scaleY = scale
        },
    ) {
        Surface(
            onClick = {
                clickSound()
                onClick()
            },
            modifier = Modifier
                .fillMaxWidth()
                .focusProperties { canFocus = gate }
                .onFocusChanged { focused = it.isFocused },
            shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(cornerRadius)),
            colors = ClickableSurfaceDefaults.colors(
                containerColor = tint,
                focusedContainerColor = tint,
            ),
            border = ClickableSurfaceDefaults.border(
                border = Border(BorderStroke(1.dp, colors.cardBorder)),
            ),
            scale = ClickableSurfaceDefaults.scale(focusedScale = 1f, pressedScale = 0.99f),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 18.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = label,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.textPrimary,
                    )
                    Text(
                        text = description,
                        fontSize = 13.sp,
                        color = colors.textMuted,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
                Text(
                    text = "\u203A",
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    color = colors.accent,
                )
            }
        }
    }
}

/**
 * A scrollable reading overlay for the legal texts and the FAQ.
 *
 * The overlay opens with the Close button focused: it is the only action and
 * it is visible at once, so one OK press dismisses — no hunting for focus in
 * the text. Pressing Up moves into the document; each paragraph is its own
 * focus target and carries the same focus cue as every other control (outside
 * ring + tint), so the remote walks down the text visibly and the list keeps
 * the focused line in view. A paragraph with two lines renders its first line
 * as a heading, which is what turns the FAQ string into questions with
 * answers. Back and Close both dismiss.
 */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun AboutTextOverlay(
    title: String,
    body: String,
    onDismiss: () -> Unit,
) {
    val colors = AppTheme.colors
    val paragraphs = remember(body) { body.split("\n\n") }
    val closeFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { closeFocus.requestFocus() } }
    BackHandler { onDismiss() }

    Box(
        modifier = Modifier.fillMaxSize().background(Color(0xCC000000)),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            modifier = Modifier.widthIn(max = 780.dp).fillMaxWidth(0.95f).fillMaxHeight(0.92f),
            shape = RoundedCornerShape(18.dp),
            colors = SurfaceDefaults.colors(containerColor = colors.card),
        ) {
            Column(modifier = Modifier.padding(24.dp)) {
                Text(
                    text = title,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary,
                )
                Spacer(Modifier.height(16.dp))

                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    itemsIndexed(paragraphs) { _, paragraph ->
                        AboutParagraph(text = paragraph)
                    }
                }

                Spacer(Modifier.height(16.dp))
                TvButton(
                    label = stringResource(R.string.close),
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .focusRequester(closeFocus),
                    onClick = onDismiss,
                )
            }
        }
    }
}

/**
 * One block of reading text; focusable so the remote can scroll the page.
 *
 * Focus looks like focus everywhere else: an outside ring plus a tint shift on
 * the block, so the user always knows which paragraph they are on instead of
 * walking through unlit text.
 */
@Composable
private fun AboutParagraph(text: String) {
    val colors = AppTheme.colors
    val lines = remember(text) { text.split("\n") }
    var focused by remember { mutableStateOf(false) }
    val tint by animateColorAsState(
        targetValue = if (focused) lerp(colors.card, colors.accent, 0.12f) else Color.Transparent,
        animationSpec = if (AppTheme.simpleUi) snap() else tween(150),
        label = "aboutParagraphTint",
    )
    val cornerRadius = 10.dp
    TvFocusFrame(
        focused = focused,
        cornerRadius = cornerRadius,
        ringColor = colors.accent,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(tint, RoundedCornerShape(cornerRadius))
                // onFocusChanged must sit BEFORE focusable() to observe the
                // target it creates — the other way round nothing is reported
                // and the ring/tint never light up.
                .onFocusChanged { focused = it.isFocused }
                .focusable()
                .padding(horizontal = 14.dp, vertical = 10.dp),
        ) {
            if (lines.size > 1) {
                Text(
                    text = lines.first(),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textPrimary,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = lines.drop(1).joinToString("\n"),
                    fontSize = 14.sp,
                    lineHeight = 21.sp,
                    color = colors.textSecondary,
                )
            } else {
                Text(
                    text = text,
                    fontSize = 14.sp,
                    lineHeight = 21.sp,
                    color = colors.textSecondary,
                )
            }
        }
    }
}
