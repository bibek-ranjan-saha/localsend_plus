package com.crazylabs.localsendplus.ui.components

import android.icu.text.BreakIterator
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.TextUnit
import androidx.tv.material3.LocalTextStyle
import androidx.tv.material3.Text

private val LineBreaks = Regex("[\\r\\n\\t\\u0085\\u2028\\u2029]+")

@Composable
internal fun FileNameText(
    name: String,
    fontSize: TextUnit,
    fontWeight: FontWeight,
    color: Color,
    letterSpacing: TextUnit = TextUnit.Unspecified,
) {
    val filename = remember(name) { name.replace(LineBreaks, " ") }
    val dot = filename.lastIndexOf('.')
    val hasExtension = dot in 1 until filename.lastIndex
    val style = LocalTextStyle.current.copy(fontSize = fontSize, fontWeight = fontWeight, letterSpacing = letterSpacing)
    val measurer = rememberTextMeasurer(cacheSize = 0)

    BoxWithConstraints {
        val width = constraints.maxWidth
        val displayName = remember(filename, width, style, measurer) {
            if (!hasExtension || !constraints.hasBoundedWidth) filename else {
                fitFileName(filename, dot) { candidate ->
                    !measurer.measure(
                        text = candidate, style = style, softWrap = false, maxLines = 1,
                        constraints = Constraints(maxWidth = width),
                    ).didOverflowWidth
                }
            }
        }
        Text(
            text = displayName,
            modifier = Modifier.clearAndSetSemantics { text = AnnotatedString(filename) },
            color = color,
            style = style,
            maxLines = 1,
            softWrap = false,
            overflow = if (hasExtension) TextOverflow.StartEllipsis else TextOverflow.Ellipsis,
        )
    }
}

internal fun fitFileName(filename: String, extensionStart: Int, fits: (String) -> Boolean): String {
    if (fits(filename)) return filename
    val base = filename.substring(0, extensionStart)
    val suffix = "…" + filename.substring(extensionStart)
    if (!fits(suffix)) return suffix

    // Measure whole glyph clusters so truncation never splits an emoji or combining character.
    val characters = BreakIterator.getCharacterInstance().apply { setText(base) }
    val ends = buildList {
        add(characters.first())
        var end = characters.next()
        while (end != BreakIterator.DONE) {
            add(end)
            end = characters.next()
        }
    }
    var min = 0
    var max = ends.lastIndex
    while (min < max) {
        val middle = (min + max + 1) / 2
        if (fits(base.substring(0, ends[middle]) + suffix)) min = middle else max = middle - 1
    }
    return base.substring(0, ends[min]) + suffix
}
