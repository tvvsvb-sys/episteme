package com.aryan.reader.shared.ui

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import com.aryan.reader.shared.pdf.SharedPagePattern
import com.aryan.reader.shared.pdf.SharedPagePatternGeometry
import com.aryan.reader.shared.pdf.SharedPagePatternRole
import com.aryan.reader.shared.pdf.SharedPagePatternSpec
import com.aryan.reader.shared.pdf.sharedPagePatternColorArgb
import com.aryan.reader.shared.pdf.sharedPagePatternDotDiameterPx
import com.aryan.reader.shared.pdf.sharedPagePatternGeometry
import com.aryan.reader.shared.pdf.sharedPagePatternRuleWidthPx

/** Draws [geometry] over a page of [pageSize] whose top left corner is [topLeft]. */
fun DrawScope.drawSharedPagePattern(
    geometry: SharedPagePatternGeometry,
    isDarkPaper: Boolean,
    topLeft: Offset = Offset.Zero,
    pageSize: Size = size,
) {
    if (geometry.isEmpty || pageSize.width <= 0f || pageSize.height <= 0f) return
    fun place(x: Float, y: Float) = Offset(topLeft.x + x * pageSize.width, topLeft.y + y * pageSize.height)
    val ruleWidth = sharedPagePatternRuleWidthPx(pageSize.width, pageSize.height)
    geometry.lines.forEach { line ->
        drawLine(
            color = Color(sharedPagePatternColorArgb(line.role, isDarkPaper)),
            start = place(line.startX, line.startY),
            end = place(line.endX, line.endY),
            strokeWidth = if (line.role == SharedPagePatternRole.DIVIDER) ruleWidth * 1.5f else ruleWidth,
        )
    }
    if (geometry.dots.isNotEmpty()) {
        drawPoints(
            points = geometry.dots.map { place(it.x, it.y) },
            pointMode = PointMode.Points,
            color = Color(sharedPagePatternColorArgb(SharedPagePatternRole.DOT, isDarkPaper)),
            strokeWidth = sharedPagePatternDotDiameterPx(pageSize.width, pageSize.height),
            cap = StrokeCap.Round,
        )
    }
}

/** Pattern filling this composable's bounds: iOS blank pages, thumbnails and picker previews. */
fun Modifier.sharedPagePattern(spec: SharedPagePatternSpec, isDarkPaper: Boolean): Modifier =
    if (spec.pattern == SharedPagePattern.BLANK) {
        this
    } else {
        drawWithCache {
            val geometry = sharedPagePatternGeometry(spec, size.width / size.height)
            onDrawBehind { drawSharedPagePattern(geometry, isDarkPaper) }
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
    val geometry = remember(spec, pageWidthPx, pageHeightPx) {
        sharedPagePatternGeometry(spec, pageWidthPx / pageHeightPx)
    }
    if (geometry.isEmpty) return
    Canvas(modifier) {
        drawSharedPagePattern(
            geometry = geometry,
            isDarkPaper = isDarkPaper,
            topLeft = Offset(offsetXPx, offsetYPx),
            pageSize = Size(pageWidthPx, pageHeightPx),
        )
    }
}
