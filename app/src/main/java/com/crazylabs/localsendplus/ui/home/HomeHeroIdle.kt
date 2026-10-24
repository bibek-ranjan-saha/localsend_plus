package com.crazylabs.localsendplus.ui.home

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Text
import com.crazylabs.localsendplus.R
import com.crazylabs.localsendplus.ui.components.AppIconKind
import com.crazylabs.localsendplus.ui.components.TvButton
import com.crazylabs.localsendplus.ui.components.WaitingVisual
import com.crazylabs.localsendplus.ui.theme.AppTheme
import com.crazylabs.localsendplus.util.NetworkMonitor

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
internal fun RowScope.HeroIdle(
    on: Boolean,
    deviceName: String,
    peerCount: Int,
    primaryFocus: FocusRequester,
    toggleLabel: String,
    onToggle: () -> Unit,
    onSend: () -> Unit,
) {
    val colors = AppTheme.colors
    PulseDot(active = on, modifier = Modifier.size(76.dp))
    Column(modifier = Modifier.weight(1f)) {
        Text(
            text = if (on) {
                stringResource(R.string.tile_label_active)
            } else {
                stringResource(R.string.tile_label_inactive)
            },
            fontSize = 22.sp,
            fontWeight = FontWeight.ExtraBold,
            color = colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = if (on) {
                stringResource(R.string.monitor_waiting_sender_desc, deviceName)
            } else {
                stringResource(R.string.monitor_offline_desc, deviceName)
            },
            fontSize = 14.sp,
            color = colors.textSecondary,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = stringResource(R.string.devices_online, peerCount),
            fontSize = 13.sp,
            color = if (peerCount > 0) colors.success else colors.textMuted,
            maxLines = 1,
        )
    }
    // The buttons must own an exact width: `fillWidth` buttons otherwise eat
    // every pixel of the row, squeezing the text column to zero width — the
    // text then wraps one character per line and stretches the banner to the
    // height of the screen. Fixed column, fixed problem.
    Column(
        modifier = Modifier.width(196.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        TvButton(
            label = toggleLabel,
            modifier = Modifier.focusRequester(primaryFocus),
            primary = !on,
            fillWidth = true,
            onClick = onToggle,
        )
        TvButton(
            label = stringResource(R.string.send_title),
            containerColor = colors.card,
            fillWidth = true,
            onClick = onSend,
        )
    }
}

/**
 * No Wi-Fi or Ethernet: sending and receiving are both impossible (everything
 * is LAN, there is no cloud fallback), so the banner says so outright and
 * offers the wireless settings instead of leaving an empty device list.
 */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
internal fun RowScope.HeroNoNetwork(primaryFocus: FocusRequester) {
    val context = LocalContext.current
    val colors = AppTheme.colors
    WaitingVisual(icon = AppIconKind.LINK, size = 88.dp, searching = false)
    Column(modifier = Modifier.weight(1f)) {
        Text(
            text = stringResource(R.string.no_network),
            fontSize = 22.sp,
            fontWeight = FontWeight.ExtraBold,
            color = colors.textPrimary,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = stringResource(R.string.no_network_hint),
            fontSize = 14.sp,
            color = colors.textSecondary,
        )
        Spacer(Modifier.height(12.dp))
        TvButton(
            label = stringResource(R.string.open_settings),
            modifier = Modifier.focusRequester(primaryFocus),
            primary = true,
            fillWidth = true,
            onClick = { NetworkMonitor.openWirelessSettings(context) },
        )
    }
}

/**
 * The state beacon: a solid core wrapped in sonar rings that keep expanding
 * outwards while receiving is on. It speaks the same accent-coloured language
 * as the waiting visuals — three rings on the same 2.6s cycle, a soft bloom
 * breathing underneath — so the banner belongs to the family instead of being
 * a fixed-coloured one-off.
 *
 * When receiving is off the rings stop and the core simply dims: readable from
 * across the room without reading a word.
 */
@Composable
internal fun PulseDot(active: Boolean, modifier: Modifier = Modifier) {
    val colors = AppTheme.colors

    // Simple UI mode: the rings and bloom hold one still frame instead of
    // looping — the beacon still reads at a glance, with zero per-frame cost.
    val simple = AppTheme.simpleUi
    val phase: Float
    val breathe: Float
    if (simple) {
        phase = 0.35f
        breathe = 0.5f
    } else {
        val transition = rememberInfiniteTransition(label = "pulse")

        // One linear phase drives all three rings; each ring reads it a third of a
        // cycle apart, so a new ring leaves as the previous one fades.
        val p by transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 2600, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "pulsePhase",
        )
        phase = p
        val b by transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 3400, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "pulseBreathe",
        )
        breathe = b
    }

    val accent = colors.accent
    val core = if (active) accent else colors.textMuted
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        if (active) {
            // Ambient bloom — the same soft radial wash the other visuals use.
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val s = 0.80f + breathe * 0.20f
                        scaleX = s
                        scaleY = s
                        alpha = 0.45f + breathe * 0.30f
                    }
                    .background(
                        Brush.radialGradient(
                            listOf(accent.copy(alpha = 0.30f), accent.copy(alpha = 0f)),
                        ),
                        CircleShape,
                    ),
            )
            // Three staggered sonar rings.
            listOf(0f, 1f / 3f, 2f / 3f).forEach { offset ->
                val t = (phase + offset) % 1f
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            val s = 0.38f + t * 0.62f
                            scaleX = s
                            scaleY = s
                            alpha = (1f - t) * 0.55f
                        }
                        .border(2.dp, accent, CircleShape),
                )
            }
        }
        // The core bead: lit from above and ringed like the waiting disc, so
        // "on" still reads as a small physical object, not a flat dot.
        Box(
            modifier = Modifier
                .size(32.dp)
                .graphicsLayer { alpha = if (active) 1f else 0.5f }
                .clip(CircleShape)
                .background(
                    Brush.verticalGradient(
                        listOf(lerp(core, Color.White, if (active) 0.32f else 0.12f), core),
                    ),
                )
                .border(
                    width = 1.dp,
                    color = core.copy(alpha = 0.55f),
                    shape = CircleShape,
                ),
        )
    }
}
