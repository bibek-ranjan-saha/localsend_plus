@file:OptIn(androidx.tv.material3.ExperimentalTvMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.crazylabs.localsendplus.ui.files

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import com.crazylabs.localsendplus.R
import com.crazylabs.localsendplus.ui.components.AppIconKind
import com.crazylabs.localsendplus.ui.components.TvButton
import com.crazylabs.localsendplus.ui.theme.AppTheme

@Composable
internal fun PlaybackChrome(
    title: String,
    subtitle: String,
    playing: Boolean,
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
    onSeekBy: (Long) -> Unit,
    onPrevious: (() -> Unit)? = null,
    onNext: (() -> Unit)? = null,
    onOpenExternal: (() -> Unit)? = null,
    volumeBoost: Boolean? = null,
    onToggleVolumeBoost: (() -> Unit)? = null,
    shareLabel: String? = null,
    onDelete: (() -> Unit)? = null,
) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val compact = maxWidth < 640.dp
        ViewerHeader(title, subtitle, onClose, onShare, shareLabel, onOpenExternal, onDelete)
        Column(
            modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.52f), Color.Black.copy(alpha = 0.92f))))
                .padding(horizontal = if (compact) 14.dp else 32.dp, vertical = if (compact) 12.dp else 18.dp),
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
            Spacer(Modifier.height(8.dp))
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(if (compact) 2.dp else 10.dp, Alignment.CenterHorizontally),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                if (onPrevious != null) {
                    TvButton(stringResource(R.string.player_previous), compact = true, icon = AppIconKind.PREVIOUS,
                        iconOnly = true, onClick = onPrevious)
                }
                SeekButton(false, onSeekBy)
                TvButton(
                    label = stringResource(if (playing) R.string.media_pause else R.string.media_play),
                    icon = if (playing) AppIconKind.PAUSE else AppIconKind.PLAY,
                    iconOnly = true,
                    primary = true,
                    modifier = Modifier.focusRequester(playFocus),
                    onClick = { onInteraction(); onTogglePlay() },
                )
                SeekButton(true, onSeekBy)
                if (onNext != null) {
                    TvButton(stringResource(R.string.player_next), compact = true, icon = AppIconKind.NEXT,
                        iconOnly = true, onClick = onNext)
                }
            }
            if (onToggleVolumeBoost != null && volumeBoost != null) {
                TvButton(
                    label = stringResource(if (volumeBoost) R.string.vol_boost_on else R.string.vol_boost_off),
                    compact = true,
                    modifier = Modifier.align(Alignment.CenterHorizontally),
                    icon = AppIconKind.VOLUME,
                    primary = volumeBoost,
                    onClick = { onInteraction(); onToggleVolumeBoost() },
                )
            }
        }
    }
}

@Composable
private fun SeekButton(forward: Boolean, onSeekBy: (Long) -> Unit) {
    val label = stringResource(if (forward) R.string.media_seek_forward else R.string.media_seek_back)
    TvButton(if (forward) "+10s" else "−10s", compact = true,
        accessibilityLabel = label,
        onClick = { onSeekBy(if (forward) 10_000L else -10_000L) })
}

@Composable
internal fun ViewerHeader(
    title: String,
    subtitle: String,
    onClose: () -> Unit,
    onShare: () -> Unit,
    shareLabel: String?,
    onOpenExternal: (() -> Unit)?,
    onDelete: (() -> Unit)?,
    closeFocus: FocusRequester? = null,
) {
    BoxWithConstraints(Modifier.fillMaxWidth().background(Color.Black.copy(alpha = 0.78f))) {
        val compact = maxWidth < 780.dp
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = if (compact) 10.dp else 28.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(if (compact) 2.dp else 8.dp),
        ) {
            Column(Modifier.weight(1f).padding(horizontal = 6.dp)) {
                Text(title, color = Color.White, fontSize = if (compact) 16.sp else 19.sp, fontWeight = FontWeight.SemiBold,
                    maxLines = if (compact) 2 else 1, overflow = TextOverflow.Ellipsis)
                if (subtitle.isNotBlank()) {
                    Text(subtitle, color = AppTheme.colors.textSecondary, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            if (onOpenExternal != null) {
                TvButton(stringResource(R.string.open_with_title), compact = true, iconOnly = compact, icon = AppIconKind.OPEN, onClick = onOpenExternal)
            }
            TvButton(shareLabel ?: stringResource(R.string.action_share), compact = true, iconOnly = compact,
                icon = if (shareLabel == null) AppIconKind.SHARE else AppIconKind.RECEIVE, onClick = onShare)
            if (onDelete != null) {
                TvButton(stringResource(R.string.delete_file), compact = true, iconOnly = compact, icon = AppIconKind.TRASH,
                    containerColor = AppTheme.colors.error, onClick = onDelete)
            }
            TvButton(stringResource(R.string.close), compact = true, iconOnly = compact, icon = AppIconKind.CLOSE,
                modifier = if (closeFocus != null) Modifier.focusRequester(closeFocus) else Modifier, onClick = onClose)
        }
    }
}
