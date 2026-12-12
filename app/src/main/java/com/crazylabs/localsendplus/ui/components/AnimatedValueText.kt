package com.crazylabs.localsendplus.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Text
import com.crazylabs.localsendplus.ui.theme.AppTheme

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

    AnimatedContent(
        targetState = text,
        modifier = modifier,
        transitionSpec = {
            if (simple) {
                EnterTransition.None togetherWith ExitTransition.None
            } else {
                val dir = if (increasing) 1 else -1
                (slideInVertically(tween(220, easing = FastOutSlowInEasing)) { dir * it } + fadeIn(tween(140))) togetherWith
                    (slideOutVertically(tween(160, easing = FastOutSlowInEasing)) { -dir * it } + fadeOut(tween(120)))
            }
        },
        contentAlignment = Alignment.CenterStart,
        label = "transferValue",
    ) { value ->
        Text(
            text = value,
            fontSize = fontSize,
            fontWeight = fontWeight,
            color = color,
            maxLines = 1,
            overflow = TextOverflow.Clip,
        )
    }
}
