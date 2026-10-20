package com.crazylabs.localsendplus.ui.onboarding

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Border
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Surface
import androidx.tv.material3.SurfaceDefaults
import androidx.tv.material3.Text
import com.crazylabs.localsendplus.R
import com.crazylabs.localsendplus.ui.components.AccentSwatch
import com.crazylabs.localsendplus.ui.components.AnimatedAppear
import com.crazylabs.localsendplus.ui.components.AppBackground
import com.crazylabs.localsendplus.ui.components.AppIconKind
import com.crazylabs.localsendplus.ui.components.LanguagePickerOverlay
import com.crazylabs.localsendplus.ui.components.LocalControlsFocusable
import com.crazylabs.localsendplus.ui.components.TvButton
import com.crazylabs.localsendplus.ui.components.WaitingVisual
import com.crazylabs.localsendplus.ui.settings.LanguageCatalog
import com.crazylabs.localsendplus.ui.theme.AccentOption
import com.crazylabs.localsendplus.ui.theme.AppTheme
import com.crazylabs.localsendplus.ui.theme.ThemeController
import com.crazylabs.localsendplus.ui.theme.ThemeMode

/**
 * First-run walkthrough.
 *
 * Six full-screen pages, one per thing the app does — welcome, receive, send,
 * the extras (file manager, Quick Settings tile, voice assistant) — then a
 * setup page that shows every feature and lets the user pick their language,
 * theme and accent right here, before the final "Ready!" page. Each page pairs
 * the existing illustration language ([WaitingVisual]) with one short
 * paragraph, page dots show where you are, and skipping is always one press
 * away; nothing here blocks using the app.
 */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun OnboardingScreen(onFinish: () -> Unit) {
    val context = LocalContext.current
    val theme by ThemeController.config.collectAsState()

    val pages = listOf(
        OnboardingPage(
            logo = true,
            titleRes = R.string.onboard_title_1,
            bodyRes = R.string.onboard_body_1,
        ),
        OnboardingPage(
            icon = AppIconKind.RECEIVE,
            titleRes = R.string.onboard_title_2,
            bodyRes = R.string.onboard_body_2,
        ),
        OnboardingPage(
            icon = AppIconKind.SEND,
            titleRes = R.string.send_title,
            bodyRes = R.string.onboard_body_send,
        ),
        OnboardingPage(
            icon = AppIconKind.FOLDER,
            titleRes = R.string.onboard_title_3,
            bodyRes = R.string.onboard_body_3,
        ),
        OnboardingPage(
            setup = true,
            titleRes = R.string.onboard_setup_title,
            bodyRes = R.string.onboard_setup_body,
        ),
        OnboardingPage(
            icon = AppIconKind.TV,
            titleRes = R.string.onboard_title_4,
            bodyRes = R.string.onboard_body_4,
        ),
    )

    // Saveable: picking a language recreates the activity, and the walkthrough
    // must come back on the same page — not restart from the welcome screen.
    var index by rememberSaveable { mutableStateOf(0) }
    var showLanguagePicker by remember { mutableStateOf(false) }
    val last = index == pages.lastIndex

    // The primary action owns focus on every page — Next, or Get started on
    // the last page — instead of Skip. Skipping is still one press away, but
    // it is no longer what OK does by accident.
    val nextFocus = remember { FocusRequester() }
    LaunchedEffect(index) { runCatching { nextFocus.requestFocus() } }

    AppBackground {
        // While the language picker is up, the page behind it refuses focus —
        // the D-pad can never wander off the overlay and into the page.
        CompositionLocalProvider(LocalControlsFocusable provides !showLanguagePicker) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    modifier = Modifier
                        .widthIn(max = 900.dp)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    key(index) {
                        AnimatedAppear {
                            if (pages[index].setup) {
                                SetupPage(
                                    title = stringResource(pages[index].titleRes),
                                    body = stringResource(pages[index].bodyRes),
                                    onOpenLanguage = { showLanguagePicker = true },
                                )
                            } else {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    if (pages[index].logo) {
                                        Image(
                                            painter = painterResource(R.drawable.ic_app_logo),
                                            contentDescription = null,
                                            modifier = Modifier.size(200.dp),
                                        )
                                    } else {
                                        WaitingVisual(
                                            icon = pages[index].icon,
                                            size = 200.dp,
                                            searching = true,
                                        )
                                    }
                                    Spacer(Modifier.height(28.dp))
                                    Text(
                                        text = stringResource(pages[index].titleRes),
                                        fontSize = 30.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = AppTheme.colors.textPrimary,
                                        textAlign = TextAlign.Center,
                                    )
                                    Spacer(Modifier.height(12.dp))
                                    Text(
                                        text = stringResource(pages[index].bodyRes),
                                        fontSize = 16.sp,
                                        color = AppTheme.colors.textSecondary,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.widthIn(max = 640.dp).fillMaxWidth(),
                                    )
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(28.dp))

                    // Page dots.
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        pages.forEachIndexed { i, _ ->
                            Box(
                                modifier = Modifier
                                    .size(if (i == index) 10.dp else 8.dp)
                                    .background(
                                        color = if (i == index) {
                                            AppTheme.colors.accent
                                        } else {
                                            AppTheme.colors.textMuted.copy(alpha = 0.4f)
                                        },
                                        shape = CircleShape,
                                    ),
                            )
                        }
                    }

                    Spacer(Modifier.height(28.dp))

                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (index > 0) {
                            TvButton(
                                label = stringResource(R.string.go_back),
                                onClick = { index-- },
                            )
                        }
                        if (!last) {
                            TvButton(
                                label = stringResource(R.string.onboard_skip),
                                onClick = onFinish,
                            )
                            TvButton(
                                label = stringResource(R.string.onboard_next),
                                modifier = Modifier.focusRequester(nextFocus),
                                primary = true,
                                onClick = { index++ },
                            )
                        } else {
                            TvButton(
                                label = stringResource(R.string.onboard_get_started),
                                modifier = Modifier.focusRequester(nextFocus),
                                primary = true,
                                onClick = onFinish,
                            )
                        }
                    }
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
    }
}

private data class OnboardingPage(
    val titleRes: Int,
    val bodyRes: Int,
    val icon: AppIconKind = AppIconKind.TV,
    /** When true, shows the app logo instead of the waiting animation. */
    val logo: Boolean = false,
    /** When true, renders the feature list + language/theme/accent choices. */
    val setup: Boolean = false,
)

/**
 * The "Make it yours" page: every feature in one glance, then the three
 * choices people actually care about — language, theme and accent — applied
 * instantly so the user watches the app change while picking. Everything here
 * is also in Settings; this is just the head start.
 */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun SetupPage(
    title: String,
    body: String,
    onOpenLanguage: () -> Unit,
) {
    val context = LocalContext.current
    val colors = AppTheme.colors
    val theme by ThemeController.config.collectAsState()

    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = title,
            fontSize = 30.sp,
            fontWeight = FontWeight.ExtraBold,
            color = colors.textPrimary,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(10.dp))
        Text(
            text = body,
            fontSize = 16.sp,
            color = colors.textSecondary,
            textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(max = 680.dp).fillMaxWidth(),
        )
        Spacer(Modifier.height(20.dp))

        // Everything the app does, at a glance. Two fixed rows of three: a
        // single row would squeeze and wrap the chips in longer translations.
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            FeatureChip(stringResource(R.string.onboard_feature_transfer))
            FeatureChip(stringResource(R.string.file_manager_title))
            FeatureChip(stringResource(R.string.onboard_feature_languages))
        }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            FeatureChip(stringResource(R.string.onboard_feature_themes))
            FeatureChip(stringResource(R.string.onboard_feature_private))
            FeatureChip(stringResource(R.string.settings_simple_ui))
        }

        Spacer(Modifier.height(22.dp))

        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Text(
                    text = stringResource(R.string.settings_language),
                    fontSize = 14.sp,
                    color = colors.textMuted,
                    modifier = Modifier.width(104.dp),
                )
                TvButton(
                    label = if (theme.languageTag == null) {
                        stringResource(R.string.settings_language_system)
                    } else {
                        LanguageCatalog.labelFor(theme.languageTag)
                            ?: stringResource(R.string.settings_language_system)
                    },
                    containerColor = colors.surface,
                    onClick = onOpenLanguage,
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Text(
                    text = stringResource(R.string.settings_theme),
                    fontSize = 14.sp,
                    color = colors.textMuted,
                    modifier = Modifier.width(104.dp),
                )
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
                            compact = true,
                            containerColor = if (selected) colors.accent else colors.surface,
                            contentColor = if (selected) colors.onAccent else colors.textSecondary,
                            onClick = { ThemeController.setThemeMode(context, mode) },
                        )
                    }
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Text(
                    text = stringResource(R.string.settings_accent),
                    fontSize = 14.sp,
                    color = colors.textMuted,
                    modifier = Modifier.width(104.dp),
                )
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
    }
}

/** A non-interactive pill naming one feature. */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun FeatureChip(label: String) {
    val colors = AppTheme.colors
    Surface(
        shape = RoundedCornerShape(50),
        colors = SurfaceDefaults.colors(containerColor = colors.card),
        border = Border(BorderStroke(1.dp, colors.cardBorder)),
    ) {
        Text(
            text = label,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            color = colors.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
