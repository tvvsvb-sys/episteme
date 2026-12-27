package com.aryan.reader.shared.ui

import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import com.aryan.reader.shared.pdf.SharedPageLabel
import com.aryan.reader.shared.pdf.SharedPagePattern
import com.aryan.reader.shared.pdf.SharedPagePatternGeometry
import com.aryan.reader.shared.pdf.SharedPagePatternLabel
import com.aryan.reader.shared.pdf.SharedPagePatternRole
import com.aryan.reader.shared.pdf.SharedPagePatternSpacing
import com.aryan.reader.shared.pdf.SharedPagePatternSpec
import com.aryan.reader.shared.pdf.sharedPagePatternColorArgb
import com.aryan.reader.shared.pdf.sharedPagePatternDotDiameterPx
import com.aryan.reader.shared.pdf.sharedPagePatternGeometry
import com.aryan.reader.shared.pdf.sharedPagePatternLineWidthPx
import kotlin.math.min

private val dayNames = listOf("Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday")
private val personNames = listOf("I", "you", "he, she", "we", "you (plural)", "they")

/** The words printed on templates, from the app's string resources. */
fun SharedStringResolver.sharedPageLabel(label: SharedPagePatternLabel): String = when (label.text) {
    SharedPageLabel.DATE -> string("page_label_date", "Date")
    SharedPageLabel.WORD -> string("page_label_word", "Word")
    SharedPageLabel.MEANING -> string("page_label_meaning", "Meaning")
    SharedPageLabel.EXAMPLE -> string("page_label_example", "Example")
    SharedPageLabel.VERB -> string("page_label_verb", "Verb")
    SharedPageLabel.TENSE -> string("page_label_tense", "Tense")
    SharedPageLabel.TASKS -> string("page_label_tasks", "Tasks")
    SharedPageLabel.NOTES -> string("page_label_notes", "Notes")
    SharedPageLabel.HOUR -> string("page_label_hour", "%1\$d:00", label.index)
    SharedPageLabel.PERSON -> string("page_label_person_${label.index + 1}", personNames[label.index])
    SharedPageLabel.DAY -> string("page_label_day_${label.index + 1}", dayNames[label.index])
}

/** A pattern measured for one page size, ready to be drawn as often as needed. */
class SharedPagePatternDrawing internal constructor(
    private val geometry: SharedPagePatternGeometry,
    private val isDarkPaper: Boolean,
    private val pageSize: Size,
    private val texts: List<Pair<TextLayoutResult, Offset>>,
    /** Wide dots are also larger ones. */
    private val dotScale: Float,
) {
    fun draw(scope: DrawScope, topLeft: Offset = Offset.Zero) = with(scope) {
        fun place(x: Float, y: Float) = Offset(topLeft.x + x * pageSize.width, topLeft.y + y * pageSize.height)
        geometry.lines.forEach { line ->
            drawLine(
                color = Color(sharedPagePatternColorArgb(line.role, isDarkPaper)),
                start = place(line.startX, line.startY),
                end = place(line.endX, line.endY),
                strokeWidth = sharedPagePatternLineWidthPx(line.role, pageSize.width, pageSize.height),
            )
        }
        if (geometry.dots.isNotEmpty()) {
            drawPoints(
                points = geometry.dots.map { place(it.x, it.y) },
                pointMode = PointMode.Points,
                color = Color(sharedPagePatternColorArgb(SharedPagePatternRole.DOT, isDarkPaper)),
                strokeWidth = sharedPagePatternDotDiameterPx(pageSize.width, pageSize.height) * dotScale,
                cap = StrokeCap.Round,
            )
        }
        texts.forEach { (text, offset) -> drawText(text, topLeft = topLeft + offset) }
    }
}

/** Smaller letters are left out: in a thumbnail they would only be smudges. */
private const val MinLabelPx = 7f

fun sharedPagePatternDrawing(
    spec: SharedPagePatternSpec,
    isDarkPaper: Boolean,
    pageSize: Size,
    density: Density,
    measurer: TextMeasurer,
    strings: SharedStringResolver,
): SharedPagePatternDrawing {
    val geometry = sharedPagePatternGeometry(spec, pageSize.width / pageSize.height)
    val color = Color(sharedPagePatternColorArgb(SharedPagePatternRole.LABEL, isDarkPaper))
    val texts = geometry.labels.mapNotNull { label ->
        val sizePx = label.size * min(pageSize.width, pageSize.height)
        if (sizePx < MinLabelPx) return@mapNotNull null
        val text = measurer.measure(
            text = strings.sharedPageLabel(label),
            style = TextStyle(color, with(density) { sizePx.toSp() }, FontWeight.Medium),
            overflow = TextOverflow.Ellipsis,
            maxLines = 1,
            constraints = Constraints(maxWidth = (label.maxWidth * pageSize.width).toInt().coerceAtLeast(1)),
            density = density,
        )
        text to Offset(label.x * pageSize.width, label.centreY * pageSize.height - text.size.height / 2f)
    }
    val dotScale = when (spec.spacing) {
        SharedPagePatternSpacing.NARROW -> 0.8f
        SharedPagePatternSpacing.MEDIUM -> 1.1f
        SharedPagePatternSpacing.WIDE -> 1.7f
    }
    return SharedPagePatternDrawing(geometry, isDarkPaper, pageSize, texts, dotScale)
}

/**
 * Draws the pattern behind the content, over a page of [pageSize] at [topLeft]. By default the
 * page is this composable's own bounds, as for iOS pages, thumbnails and picker previews.
 */
fun Modifier.sharedPagePattern(
    spec: SharedPagePatternSpec,
    isDarkPaper: Boolean,
    topLeft: Offset = Offset.Zero,
    pageSize: Size? = null,
): Modifier = if (spec.pattern == SharedPagePattern.BLANK) {
    this
} else {
    composed {
        val measurer = rememberTextMeasurer(cacheSize = 0)
        val strings = LocalSharedStringResolver.current
        drawWithCache {
            val page = pageSize ?: size
            val drawing = page.takeIf { it.width >= 1f && it.height >= 1f }
                ?.let { sharedPagePatternDrawing(spec, isDarkPaper, it, this, measurer, strings) }
            onDrawBehind { drawing?.draw(this, topLeft) }
        }
    }
}

/** Pattern for a page centred inside a larger canvas, as the Android page renderer lays it out. */
@Composable
fun SharedPagePatternLayer(
    spec: SharedPagePatternSpec,
    isDarkPaper: Boolean,
    pageWidthPx: Float,
    pageHeightPx: Float,
    offsetXPx: Float,
    offsetYPx: Float,
    modifier: Modifier = Modifier,
) {
    Spacer(modifier.sharedPagePattern(spec, isDarkPaper, Offset(offsetXPx, offsetYPx), Size(pageWidthPx, pageHeightPx)))
}
