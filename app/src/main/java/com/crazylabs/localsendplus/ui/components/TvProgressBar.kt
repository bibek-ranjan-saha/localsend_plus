package com.crazylabs.localsendplus.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.crazylabs.localsendplus.R
import com.crazylabs.localsendplus.data.model.TransferStage
import com.crazylabs.localsendplus.ui.theme.AppTheme

/**
 * Clean, modern flat progress bar (zero gradients) with clear accessibility semantics.
 */
@Composable
fun TvProgressBar(
    progress: Float,
    modifier: Modifier = Modifier,
    indeterminate: Boolean = false,
    stage: TransferStage? = null,
) {
    val colors = AppTheme.colors
    val simpleUi = AppTheme.simpleUi
    val verifying = stage == TransferStage.VERIFYING
    val postTransfer = verifying || stage == TransferStage.PUBLISHING
    val target = progress.coerceIn(0f, 1f)

    val animated by key(stage) {
        animateFloatAsState(
            targetValue = target,
            animationSpec = if (simpleUi) snap() else spring(dampingRatio = 0.94f, stiffness = 165f, visibilityThreshold = 0.0005f),
            label = "progress",
        )
    }

    val scanPhase = if (!simpleUi && (indeterminate || verifying)) {
        val transition = rememberInfiniteTransition(label = "progressPulse")
        val p by transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(1150, easing = FastOutSlowInEasing), RepeatMode.Reverse),
            label = "progressPulsePhase",
        )
        p
    } else 0f

    val desc = stringResource(R.string.cd_progress_bar, (target * 100).toInt())

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(9.dp)
            .clip(RoundedCornerShape(4.5.dp))
            .semantics {
                contentDescription = desc
                progressBarRangeInfo = if (indeterminate) {
                    ProgressBarRangeInfo.Indeterminate
                } else {
                    ProgressBarRangeInfo(target, 0f..1f)
                }
            },
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val corner = CornerRadius(h / 2f, h / 2f)

            drawRoundRect(color = colors.track, size = Size(w, h), cornerRadius = corner)

            when {
                indeterminate -> {
                    val segW = w * 0.32f
                    val segX = (w - segW) * scanPhase
                    drawRoundRect(color = colors.accent, topLeft = Offset(segX, 0f), size = Size(segW, h), cornerRadius = corner)
                }
                postTransfer -> {
                    drawRoundRect(color = colors.accent.copy(alpha = 0.22f), size = Size(w, h), cornerRadius = corner)
                    val checkedW = (w * animated).coerceIn(0f, w)
                    if (checkedW > 0f) {
                        drawRoundRect(color = colors.success, size = Size(checkedW, h), cornerRadius = corner)
                    }
                    if (verifying && !simpleUi) {
                        val x = 8.dp.toPx() + (w - 16.dp.toPx()).coerceAtLeast(0f) * scanPhase
                        drawLine(Color.White.copy(alpha = 0.65f), Offset(x, 0f), Offset(x, h), strokeWidth = 2.dp.toPx(), cap = StrokeCap.Round)
                    }
                }
                else -> {
                    val fillW = (w * animated).coerceIn(0f, w)
                    if (fillW > 0f) {
                        drawRoundRect(color = colors.accent, size = Size(fillW, h), cornerRadius = corner)
                    }
                }
            }

            drawRoundRect(color = colors.cardBorder.copy(alpha = 0.4f), size = Size(w, h), cornerRadius = corner, style = Stroke(1.dp.toPx()))
        }
    }
}
