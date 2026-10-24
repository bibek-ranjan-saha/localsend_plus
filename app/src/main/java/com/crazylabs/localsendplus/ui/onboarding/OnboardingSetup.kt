package com.crazylabs.localsendplus.ui.onboarding

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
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
import com.crazylabs.localsendplus.ui.components.AppIconKind
import com.crazylabs.localsendplus.ui.components.TvButton
import com.crazylabs.localsendplus.ui.settings.LanguageCatalog
import com.crazylabs.localsendplus.ui.theme.AccentOption
import com.crazylabs.localsendplus.ui.theme.AppTheme
import com.crazylabs.localsendplus.ui.theme.ThemeController
import com.crazylabs.localsendplus.ui.theme.ThemeMode

internal data class OnboardingPage(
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
internal fun SetupPage(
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
