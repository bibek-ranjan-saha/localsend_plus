package com.crazylabs.localsendplus.ui.send

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Border
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Surface
import androidx.tv.material3.SurfaceDefaults
import androidx.tv.material3.Text
import com.crazylabs.localsendplus.R
import com.crazylabs.localsendplus.data.model.formatBytes
import com.crazylabs.localsendplus.ui.components.TvButton
import com.crazylabs.localsendplus.ui.theme.AppTheme
import com.crazylabs.localsendplus.ui.theme.MotionTokens
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Where the user is in the send flow: three numbered steps (device, files,
 * send). Numbers rather than words, so it needs no translation; the step's
 * own heading below says what to do. Done steps get a check mark.
 */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
internal fun StepIndicator(currentStep: Int, totalSteps: Int = 3, modifier: Modifier = Modifier) {
    val colors = AppTheme.colors
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        for (step in 1..totalSteps) {
            val done = step < currentStep
            val current = step == currentStep
            val spec = if (AppTheme.simpleUi) snap<Color>() else tween<Color>(MotionTokens.ControlColorDurationMs * 2, easing = FastOutSlowInEasing)
            val fill by animateColorAsState(
                targetValue = when {
                    current -> colors.accent
                    done -> colors.accent.copy(alpha = 0.28f)
                    else -> Color.Transparent
                },
                animationSpec = spec,
                label = "stepFill",
            )
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .background(fill, CircleShape)
                    .border(
                        width = 2.dp,
                        color = if (current || done) colors.accent else colors.cardBorder,
                        shape = CircleShape,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = if (done) "✓" else step.toString(),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = when {
                        current -> colors.onAccent
                        done -> colors.textPrimary
                        else -> colors.textSecondary
                    },
                )
            }
            if (step < totalSteps) {
                Box(
                    modifier = Modifier
                        .width(18.dp)
                        .height(2.dp)
                        .background(if (done) colors.accent else colors.cardBorder),
                )
            }
        }
    }
}

/**
 * Pinned under the file list: how many files are picked, their total size,
 * and the Send button, so the next step is always in view.
 */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
internal fun SelectionBar(
    selected: Set<String>,
    onSend: () -> Unit,
    visibleFileCount: Int = 0,
    onSelectAll: () -> Unit = {},
    onClearSelection: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val colors = AppTheme.colors
    // Sizes come from the file system, so they are read off the main thread.
    val totalBytes by produceState(initialValue = 0L, selected) {
        value = withContext(Dispatchers.IO) {
            selected.sumOf { path -> File(path).let { if (it.isFile) it.length() else 0L } }
        }
    }
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = SurfaceDefaults.colors(containerColor = colors.card),
        border = Border(BorderStroke(1.dp, colors.cardBorder)),
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val narrow = maxWidth < 520.dp
            val summary: @Composable (Modifier) -> Unit = { colMod ->
                Column(modifier = colMod) {
                    Text(
                        text = if (selected.isEmpty()) stringResource(R.string.send_no_files_selected)
                        else pluralStringResource(R.plurals.file_count_plural, selected.size, selected.size),
                        fontSize = if (narrow) 15.sp else 17.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (selected.isEmpty()) colors.textSecondary else colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (selected.isNotEmpty() && totalBytes > 0) {
                        Text(
                            text = stringResource(R.string.total_size, formatBytes(totalBytes)),
                            fontSize = 13.sp,
                            color = colors.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            val barActions: @Composable () -> Unit = {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (visibleFileCount > 0) {
                        TvButton(label = stringResource(R.string.send_select_all), compact = true, onClick = onSelectAll)
                    }
                    if (selected.isNotEmpty()) {
                        TvButton(label = stringResource(R.string.send_clear_selection), compact = true, onClick = onClearSelection)
                        TvButton(label = pluralStringResource(R.plurals.send_action, selected.size, selected.size), compact = narrow, primary = true, onClick = onSend)
                    }
                }
            }
            if (narrow) {
                Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    summary(Modifier.fillMaxWidth())
                    barActions()
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    summary(Modifier.weight(1f))
                    barActions()
                }
            }
        }
    }
}
