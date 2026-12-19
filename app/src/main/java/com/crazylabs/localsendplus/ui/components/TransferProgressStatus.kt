package com.crazylabs.localsendplus.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Text
import com.crazylabs.localsendplus.R
import com.crazylabs.localsendplus.data.model.TransferSession
import com.crazylabs.localsendplus.data.model.TransferStage
import com.crazylabs.localsendplus.data.model.formatBytes
import com.crazylabs.localsendplus.ui.theme.AppTheme
import kotlin.math.roundToInt

/**
 * The single progress value for a session.
 *
 * Transferring shows normal byte progress. Once the body is complete, the
 * same bar switches to the checksum/publish phase instead of a second bar
 * appearing elsewhere. Finalizing and waiting are indeterminate because no
 * measurable progress is available for those steps.
 */
fun TransferSession.transferBarProgress(): Float? = when (stage) {
    TransferStage.TRANSFERRING -> (progressPercent / 100f).coerceIn(0f, 1f)
    TransferStage.VERIFYING,
    TransferStage.PUBLISHING -> stageProgress.coerceIn(0f, 1f)

    TransferStage.FINALIZING,
    TransferStage.WAITING_FOR_RECEIVER -> null
}

@Composable
internal fun TransferSession.progressLabel(): String = when (stage) {
    TransferStage.TRANSFERRING ->
        stringResource(
            R.string.progress_label,
            formatBytes(transferredBytes),
            formatBytes(totalBytes),
        )

    TransferStage.FINALIZING -> stringResource(R.string.transfer_stage_saving)
    TransferStage.VERIFYING -> stringResource(R.string.transfer_stage_verifying)
    TransferStage.PUBLISHING -> stringResource(R.string.transfer_stage_publishing)
    TransferStage.WAITING_FOR_RECEIVER -> stringResource(R.string.transfer_stage_waiting)
}

/** The one descriptive line that belongs to the progress bar. */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun TransferProgressLine(session: TransferSession, compact: Boolean = false) {
    val colors = AppTheme.colors
    val verifying = session.stage == TransferStage.VERIFYING
    val label = session.progressLabel()
    val percent = when (session.stage) {
        TransferStage.TRANSFERRING -> session.progressPercent
        TransferStage.VERIFYING, TransferStage.PUBLISHING ->
            (session.stageProgress * 100f).roundToInt().coerceIn(0, 100)
        else -> null
    }
    val animatedPercent by animateIntAsState(
        targetValue = percent ?: 0,
        animationSpec = if (AppTheme.simpleUi) {
            snap()
        } else {
            tween(durationMillis = 420, easing = FastOutSlowInEasing)
        },
        label = "transferPercent",
    )

    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            if (verifying) AppSpinner(size = 14.dp, color = colors.accentSecondary, strokeWidth = 2.dp)
            Text(
                text = label,
                modifier = Modifier.weight(1f),
                fontSize = if (compact) 12.sp else 14.sp,
                color = if (session.stage == TransferStage.TRANSFERRING) {
                    colors.textSecondary
                } else {
                    colors.accentSecondary
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (percent != null) {
                ProgressPercentBadge(
                    percent = animatedPercent,
                    verifying = verifying,
                    compact = compact,
                )
            }
        }
        if (verifying && !compact) {
            Text(
                text = stringResource(R.string.transfer_verifying_hint),
                modifier = Modifier.padding(start = 21.dp),
                fontSize = 11.sp,
                color = colors.textMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun ProgressPercentBadge(percent: Int, verifying: Boolean, compact: Boolean) {
    val colors = AppTheme.colors
    // Plain tabular numerals: no pill, no fill, no border. The percentage
    // sits on the same baseline as the status label instead of floating in
    // its own container.
    Text(
        text = "${percent.coerceIn(0, 100)}%",
        fontSize = if (compact) 16.sp else 18.sp,
        fontWeight = FontWeight.Bold,
        color = if (verifying) colors.success else colors.accent,
        maxLines = 1,
        style = TextStyle(fontFeatureSettings = "tnum"),
    )
}

/**
 * Speed and expected time in everyday language. Only the values animate; the
 * words "Speed" and "Expected time" never move, so the row stays readable
 * while numbers roll.
 */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun TransferLiveMetrics(session: TransferSession, compact: Boolean = false) {
    if (session.stage != TransferStage.TRANSFERRING || session.speedBytesPerSecond <= 0L) return

    val colors = AppTheme.colors
    val fontSize = if (compact) 13.sp else 14.sp
    val speed = session.speedBytesPerSecond
    val expectedSeconds = session.estimatedSecondsRemaining
    val speedValue = stringResource(R.string.transfer_per_second, formatBytes(speed))
    val expectedValue = friendlyDurationText(expectedSeconds)

    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Text(
                text = stringResource(R.string.transfer_speed_label),
                fontSize = fontSize,
                color = colors.textMuted,
                maxLines = 1,
            )
            Text(
                text = speedValue,
                fontSize = fontSize,
                fontWeight = FontWeight.SemiBold,
                color = colors.textSecondary,
                maxLines = 1,
                style = TextStyle(fontFeatureSettings = "tnum"),
            )
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Text(
                text = stringResource(R.string.transfer_expected_time_label),
                fontSize = fontSize,
                color = colors.textMuted,
                maxLines = 1,
            )
            Text(
                text = expectedValue,
                fontSize = fontSize,
                fontWeight = FontWeight.SemiBold,
                color = colors.textSecondary,
                maxLines = 1,
                style = TextStyle(fontFeatureSettings = "tnum"),
            )
        }
    }
}

/** "9 minutes", "1 hour 5 minutes", "less than a minute" — no clock notation. */
@Composable
fun friendlyDurationText(seconds: Long): String {
    if (seconds <= 0L) return stringResource(R.string.transfer_time_almost_done)
    if (seconds < 60L) return stringResource(R.string.transfer_time_less_than_minute)

    var hours = (seconds / 3600L).toInt()
    var minutes = ((seconds % 3600L + 30L) / 60L).toInt()
    if (minutes == 60) {
        hours += 1
        minutes = 0
    }

    if (hours > 0) {
        val hourText = pluralStringResource(R.plurals.transfer_time_hours, hours, hours)
        if (minutes == 0) return hourText
        val minuteText = pluralStringResource(R.plurals.transfer_time_minutes, minutes, minutes)
        return "$hourText $minuteText"
    }

    val roundedMinutes = ((seconds + 59L) / 60L).toInt().coerceAtLeast(1)
    return pluralStringResource(
        R.plurals.transfer_time_minutes,
        roundedMinutes,
        roundedMinutes,
    )
}
