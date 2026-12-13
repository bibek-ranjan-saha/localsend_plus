@file:OptIn(androidx.tv.material3.ExperimentalTvMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.crazylabs.localsendplus.ui.files

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import com.crazylabs.localsendplus.R
import com.crazylabs.localsendplus.ui.components.LocalControlsFocusable
import com.crazylabs.localsendplus.ui.components.TvButton
import com.crazylabs.localsendplus.ui.components.TvFocusFrame
import com.crazylabs.localsendplus.ui.components.touchClickable
import com.crazylabs.localsendplus.ui.theme.AppTheme

@Composable
internal fun PlaybackChrome(
    title: String,
    subtitle: String,
    playing: Boolean,
    prepared: Boolean,
    failed: Boolean,
    positionState: State<Long>,
    durationMs: Long,
    bufferedState: State<Float>,
    accent: Color,
    previewLoader: (suspend (Long) -> Bitmap?)?,
    playFocus: FocusRequester,
    onClose: () -> Unit,
    onShare: () -> Unit,
    onTogglePlay: () -> Unit,
    onSeek: (Long) -> Unit,
    onInteraction: () -> Unit,
    fallbackArt: Bitmap? = null,
    onTimelineFocusChanged: (Boolean) -> Unit = {},
    showHeader: Boolean = true,
    onSeekBy: ((Long) -> Unit)? = null,
    onPrevious: (() -> Unit)? = null,
    onNext: (() -> Unit)? = null,
    onOpenExternal: (() -> Unit)? = null,
    volumeBoost: Boolean? = null,
    onToggleVolumeBoost: (() -> Unit)? = null,
    shareLabel: String? = null,
    onDelete: (() -> Unit)? = null,
) {
    val barBg = Color.Black.copy(alpha = 0.80f)
    val pillBg = Color.White.copy(alpha = 0.16f)
    Box(Modifier.fillMaxSize()) {
        if (showHeader) {
            Row(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .background(barBg)
                    .padding(horizontal = 32.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = title,
                        color = Color.White,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (subtitle.isNotBlank()) {
                        Text(
                            text = subtitle,
                            color = Color.White.copy(alpha = 0.65f),
                            fontSize = 12.sp,
                            maxLines = 1,
                            modifier = Modifier.padding(top = 2.dp),
                        )
                    }
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(vertical = 4.dp),
                ) {
                    if (onOpenExternal != null) {
                        TvButton(label = stringResource(R.string.open_with_title), compact = true, containerColor = pillBg, contentColor = Color.White, onClick = onOpenExternal)
                    }
                    TvButton(label = shareLabel ?: stringResource(R.string.action_share), compact = true, containerColor = pillBg, contentColor = Color.White, onClick = onShare)
                    if (onDelete != null) {
                        TvButton(label = stringResource(R.string.delete_file), compact = true, containerColor = AppTheme.colors.error, contentColor = Color.White, onClick = onDelete)
                    }
                    TvButton(label = stringResource(R.string.close), compact = true, containerColor = pillBg, contentColor = Color.White, onClick = onClose)
                }
            }
        }

        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(barBg)
                .padding(horizontal = 32.dp, vertical = 16.dp),
        ) {
            PlayerTimeline(
                positionState = positionState,
                durationMs = durationMs,
                bufferedState = bufferedState,
                accent = accent,
                previewLoader = previewLoader,
                fallbackArt = fallbackArt,
                onSeek = onSeek,
                onInteraction = onInteraction,
                onFocusChanged = onTimelineFocusChanged,
            )
            Spacer(Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                PlayerIconButton(
                    label = stringResource(R.string.media_seek_back),
                    onClick = { onInteraction(); onSeekBy?.invoke(-10_000) ?: onSeek(positionState.value - 10_000) },
                ) { Text("\u221210s", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1) }

                PlayerIconButton(
                    label = stringResource(if (playing) R.string.media_pause else R.string.media_play),
                    onClick = { onInteraction(); onTogglePlay() },
                    size = 56.dp,
                    primary = true,
                    focusRequester = playFocus,
                ) { PlayPauseGlyph(playing = playing, color = AppTheme.colors.onAccent) }

                PlayerIconButton(
                    label = stringResource(R.string.media_seek_forward),
                    onClick = { onInteraction(); onSeekBy?.invoke(10_000) ?: onSeek(positionState.value + 10_000) },
                ) { Text("+10s", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1) }

                Spacer(Modifier.weight(1f))

                if (!prepared && !failed) {
                    Text(stringResource(R.string.player_buffering), color = Color.White.copy(alpha = 0.65f), fontSize = 12.sp, maxLines = 1)
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(vertical = 2.dp),
                ) {
                    onPrevious?.let {
                        TvButton(label = stringResource(R.string.player_previous), compact = true, containerColor = pillBg, contentColor = Color.White, onClick = it)
                    }
                    onNext?.let {
                        TvButton(label = stringResource(R.string.player_next), compact = true, containerColor = pillBg, contentColor = Color.White, onClick = it)
                    }
                    if (onToggleVolumeBoost != null && volumeBoost != null) {
                        TvButton(
                            label = stringResource(if (volumeBoost) R.string.vol_boost_on else R.string.vol_boost_off),
                            compact = true,
                            containerColor = if (volumeBoost) accent else pillBg,
                            contentColor = if (volumeBoost) AppTheme.colors.onAccent else Color.White,
                            onClick = { onInteraction(); onToggleVolumeBoost() },
                        )
                    }
                    if (!showHeader) {
                        if (onOpenExternal != null) TvButton(label = stringResource(R.string.open_with_title), compact = true, containerColor = pillBg, contentColor = Color.White, onClick = onOpenExternal)
                        TvButton(label = shareLabel ?: stringResource(R.string.action_share), compact = true, containerColor = pillBg, contentColor = Color.White, onClick = onShare)
                        if (onDelete != null) TvButton(label = stringResource(R.string.delete_file), compact = true, containerColor = AppTheme.colors.error, contentColor = Color.White, onClick = onDelete)
                        TvButton(label = stringResource(R.string.close), compact = true, containerColor = pillBg, contentColor = Color.White, onClick = onClose)
                    }
                }
            }
        }
    }
}

@Composable
private fun PlayerIconButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 46.dp,
    primary: Boolean = false,
    focusRequester: FocusRequester? = null,
    content: @Composable () -> Unit,
) {
    val colors = AppTheme.colors
    val gate = LocalControlsFocusable.current
    var focused by remember { mutableStateOf(false) }
    val bg = when {
        primary -> colors.accent
        focused -> colors.accent
        else -> Color.White.copy(alpha = 0.16f)
    }
    TvFocusFrame(focused = focused, cornerRadius = size / 2, ringColor = colors.focusRing, modifier = modifier, scaleOnFocus = false) {
        Surface(
            onClick = onClick,
            modifier = Modifier
                .size(size)
                .semantics { contentDescription = label; role = Role.Button }
                .touchClickable(enabled = gate, onClick = onClick)
                .focusProperties { canFocus = gate }
                .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
                .onFocusChanged { focused = it.isFocused },
            shape = ClickableSurfaceDefaults.shape(CircleShape),
            colors = ClickableSurfaceDefaults.colors(containerColor = bg, focusedContainerColor = bg),
            scale = ClickableSurfaceDefaults.scale(focusedScale = 1f, pressedScale = 0.93f),
        ) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { content() }
        }
    }
}

@Composable
private fun PlayPauseGlyph(playing: Boolean, color: Color) {
    Canvas(Modifier.size(20.dp)) {
        if (playing) {
            val bw = size.width * 0.24f
            val gap = size.width * 0.18f
            val r = CornerRadius(2.dp.toPx())
            drawRoundRect(color = color, topLeft = Offset(size.width * 0.16f, size.height * 0.08f), size = Size(bw, size.height * 0.84f), cornerRadius = r)
            drawRoundRect(color = color, topLeft = Offset(size.width * 0.16f + bw + gap, size.height * 0.08f), size = Size(bw, size.height * 0.84f), cornerRadius = r)
        } else {
            drawPath(Path().apply {
                moveTo(size.width * 0.2f, size.height * 0.06f)
                lineTo(size.width * 0.94f, size.height * 0.5f)
                lineTo(size.width * 0.2f, size.height * 0.94f)
                close()
            }, color)
        }
    }
}
