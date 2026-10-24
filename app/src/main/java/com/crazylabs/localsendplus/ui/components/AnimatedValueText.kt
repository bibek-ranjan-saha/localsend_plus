package com.crazylabs.localsendplus.ui.components

import android.os.Build
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Text
import com.crazylabs.localsendplus.ui.theme.AppTheme

/**
 * A value that rolls to its new text instead of swapping abruptly.
 *
 * The direction follows the number the text represents: a larger value enters
 * from below and pushes the old value up, a smaller value does the opposite.
 * A short blur pass softens both layers while they move, matching the way
 * animated numeric text feels in Apple's interfaces. Simple UI and very old
 * GPUs still get a clean cross-fade and slide; blur degrades to a no-op where
 * the platform cannot render it.
 *
 * Only the value should be passed here. Keep the surrounding label ("Speed",
 * "Expected time") outside so its position stays completely still while the
 * value rolls underneath it.
 */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun AnimatedValueText(
    text: String,
    numericValue: Double,
    modifier: Modifier = Modifier,
    fontSize: TextUnit,
    color: Color,
    fontWeight: FontWeight = FontWeight.Normal,
) {
    val simple = AppTheme.simpleUi
    var previousNumber by remember { mutableStateOf<Double?>(null) }
    val increasing = previousNumber?.let { numericValue >= it } ?: true
    LaunchedEffect(numericValue) { previousNumber = numericValue }

    val blurRadius = remember { Animatable(0f) }
    var hasRenderedOnce by remember { mutableStateOf(false) }
    LaunchedEffect(text) {
        if (!hasRenderedOnce) {
            hasRenderedOnce = true
            return@LaunchedEffect
        }
        if (simple) {
            blurRadius.snapTo(0f)
            return@LaunchedEffect
        }
        blurRadius.snapTo(2.4f)
        blurRadius.animateTo(
            targetValue = 0f,
            animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing),
        )
    }

    AnimatedContent(
        targetState = text,
        modifier = modifier.blur(
            radius = blurRadius.value.dp,
            edgeTreatment = BlurredEdgeTreatment.Unbounded,
        ),
        transitionSpec = {
            if (simple) {
                EnterTransition.None togetherWith ExitTransition.None
            } else if (increasing) {
                (slideInVertically(
                    animationSpec = tween(260, easing = FastOutSlowInEasing),
                    initialOffsetY = { it },
                ) + fadeIn(tween(150))) togetherWith
                    (slideOutVertically(
                        animationSpec = tween(180, easing = FastOutSlowInEasing),
                        targetOffsetY = { -it },
                    ) + fadeOut(tween(130)))
            } else {
                (slideInVertically(
                    animationSpec = tween(260, easing = FastOutSlowInEasing),
                    initialOffsetY = { -it },
                ) + fadeIn(tween(150))) togetherWith
                    (slideOutVertically(
                        animationSpec = tween(180, easing = FastOutSlowInEasing),
                        targetOffsetY = { it },
                    ) + fadeOut(tween(130)))
            }
        },
        contentAlignment = Alignment.CenterStart,
        label = "transferValue",
    ) { value ->
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ValueText(
                text = value,
                fontSize = fontSize,
                color = color,
                fontWeight = fontWeight,
            )
        } else {
            // RenderEffect-backed blur needs Android 12. On older TVs, a soft
            // set of offset copies gives the same short motion-blur impression
            // without allocating bitmaps or raising CPU use beyond the ~250 ms
            // transition.
            Box {
                if (blurRadius.value > 0.05f) {
                    val ghostAlpha = (blurRadius.value / 2.4f) * 0.15f
                    val ghostColor = color.copy(alpha = ghostAlpha)
                    ValueText(
                        text = value,
                        fontSize = fontSize,
                        color = ghostColor,
                        fontWeight = fontWeight,
                        modifier = Modifier.offset(x = (-1).dp),
                    )
                    ValueText(
                        text = value,
                        fontSize = fontSize,
                        color = ghostColor,
                        fontWeight = fontWeight,
                        modifier = Modifier.offset(x = 1.dp),
                    )
                    ValueText(
                        text = value,
                        fontSize = fontSize,
                        color = ghostColor,
                        fontWeight = fontWeight,
                        modifier = Modifier.offset(y = (-1).dp),
                    )
                    ValueText(
                        text = value,
                        fontSize = fontSize,
                        color = ghostColor,
                        fontWeight = fontWeight,
                        modifier = Modifier.offset(y = 1.dp),
                    )
                }
                ValueText(
                    text = value,
                    fontSize = fontSize,
                    color = color,
                    fontWeight = fontWeight,
                )
            }
        }
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun ValueText(
    text: String,
    fontSize: TextUnit,
    color: Color,
    fontWeight: FontWeight,
    modifier: Modifier = Modifier,
) {
    Text(
        text = text,
        modifier = modifier,
        fontSize = fontSize,
        fontWeight = fontWeight,
        color = color,
        maxLines = 1,
        overflow = TextOverflow.Clip,
    )
}
