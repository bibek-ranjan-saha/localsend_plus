package com.crazylabs.localsendplus.ui.onboarding

import android.content.pm.PackageManager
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Text
import com.crazylabs.localsendplus.R
import com.crazylabs.localsendplus.tile.quickSettingsCopy
import com.crazylabs.localsendplus.ui.components.AnimatedAppear
import com.crazylabs.localsendplus.ui.components.AppIconKind
import com.crazylabs.localsendplus.ui.components.LanguagePickerOverlay
import com.crazylabs.localsendplus.ui.components.LocalControlsFocusable
import com.crazylabs.localsendplus.ui.components.TvButton
import com.crazylabs.localsendplus.ui.components.WaitingVisual
import com.crazylabs.localsendplus.ui.components.blockFocusWhen
import com.crazylabs.localsendplus.ui.theme.AppTheme
import com.crazylabs.localsendplus.ui.theme.ThemeController

/**
 * First-run walkthrough.
 *
 * Full-screen pages, one per thing the app does — welcome, receive, send, the
 * setup page that lets the user pick language, theme and accent right here, and
 * the final "Ready!" page. The Quick Settings tile page is only shown on
 * non-TV devices: Android TV has no notification shade, so advertising a tile
 * there would be misleading. Each page pairs the existing illustration language
 * ([WaitingVisual]) with one short paragraph, page dots show where you are, and
 * skipping is always one press away; nothing here blocks using the app.
 */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun OnboardingScreen(onFinish: () -> Unit) {
    val context = LocalContext.current
    val theme by ThemeController.config.collectAsState()

    // The TV flavor is always television (compile-time constant, so R8 strips
    // the Quick Settings page from the TV APK); the universal bundle still
    // detects TV devices at runtime.
    val isTelevision = com.crazylabs.localsendplus.BuildConfig.IS_TV || context.packageManager
        .hasSystemFeature(PackageManager.FEATURE_LEANBACK)

    val pages = buildList {
        add(
            OnboardingPage(
                logo = true,
                titleRes = R.string.onboard_title_1,
                bodyRes = R.string.onboard_body_1,
            )
        )
        add(
            OnboardingPage(
                icon = AppIconKind.RECEIVE,
                titleRes = R.string.onboard_title_2,
                bodyRes = R.string.onboard_body_2,
            )
        )
        add(
            OnboardingPage(
                icon = AppIconKind.SEND,
                titleRes = R.string.send_title,
                bodyRes = R.string.onboard_body_send,
            )
        )
        if (!isTelevision) {
            quickSettingsCopy?.let { copy ->
                add(
                    OnboardingPage(
                        icon = AppIconKind.FOLDER,
                        titleRes = copy.onboardingTitle,
                        bodyRes = copy.onboardingDescription,
                    )
                )
            }
        }
        add(
            OnboardingPage(
                setup = true,
                titleRes = R.string.onboard_setup_title,
                bodyRes = R.string.onboard_setup_body,
            )
        )
        add(
            OnboardingPage(
                icon = AppIconKind.TV,
                titleRes = R.string.onboard_title_4,
                bodyRes = R.string.onboard_body_4,
            )
        )
    }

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

    // MainActivity already supplies AppBackground and the safe-area padding;
    // a second AppBackground here would double the insets on phones.
    Box(Modifier.fillMaxSize()) {
        // While the language picker is up, the page behind it refuses focus —
        // the D-pad can never wander off the overlay and into the page.
        CompositionLocalProvider(LocalControlsFocusable provides !showLanguagePicker) {
            Box(
                modifier = Modifier.fillMaxSize().blockFocusWhen(showLanguagePicker),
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
                                            painter = painterResource(R.drawable.ic_app_icon),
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
                                        modifier = Modifier.semantics { heading() },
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
