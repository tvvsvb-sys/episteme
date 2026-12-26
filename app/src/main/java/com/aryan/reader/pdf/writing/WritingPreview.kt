/*
 * Episteme Reader - A native Android document reader.
 * Copyright (C) 2026 Episteme
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as
 * published by the Free Software Foundation, either version 3 of the
 * License, or (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU Affero General Public License for more details.
 *
 * You should have received a copy of the GNU Affero General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 *
 * mail: epistemereader@gmail.com
 */
package com.aryan.reader.pdf.writing

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.DrawStyle
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp
import com.aryan.reader.pdf.InkType
import com.aryan.reader.pdf.toSharedPdfInkTool
import com.aryan.reader.shared.pdf.PdfPagePoint
import com.aryan.reader.shared.pdf.SharedPdfPagePointReader
import com.aryan.reader.shared.pdf.sharedPdfPenColor
import com.aryan.reader.shared.pdf.sharedPdfPenPath
import com.aryan.reader.ui.theme.EpistemeDesign
import com.aryan.reader.ui.theme.EpistemeShapes
import kotlin.math.sin

private val previewPaper = Color(0xFFF7F8F6)
private const val SAMPLES = 60

/** A sample line in the pen's real ink, drawn by the same code as the page. */
@Composable
internal fun StrokePreview(tool: InkType, look: ToolLook, modifier: Modifier = Modifier) {
    val edge = EpistemeDesign.colors.edge
    val cache = remember(tool, look.width) { StrokeCache(tool, look.width) }
    Box(modifier.clip(EpistemeShapes.preview).background(previewPaper)) {
        Canvas(Modifier.matchParentSize()) {
            drawPath(cache.pathFor(this), sharedPdfPenColor(tool.toSharedPdfInkTool(), look.color), style = cache.style)
            drawRoundRect(edge, style = Stroke(1.dp.toPx()), cornerRadius = CornerRadius(12.dp.toPx()))
        }
    }
}

private class StrokeCache(private val tool: InkType, private val width: Float) {
    private var size = Size.Zero
    private var path = Path()
    var style: DrawStyle = Fill
        private set

    fun pathFor(scope: DrawScope): Path {
        if (scope.size == size) return path
        size = scope.size
        // As on a page 600 dp wide, so thickness here is thickness there.
        val pageWidth = with(scope) { WIDTH_UNITS_PER_PAGE.dp.toPx() }
        val margin = with(scope) { (if (size.width > 150.dp.toPx()) 24.dp else 13.dp).toPx() }
        val points = wave(size, margin).map { it.copy(x = it.x / pageWidth, y = it.y / pageWidth) }
        val penPath = sharedPdfPenPath(tool.toSharedPdfInkTool(), points, SharedPdfPagePointReader, width, pageWidth, pageWidth)
        style = if (penPath != null) {
            Fill
        } else {
            val cap = if (tool == InkType.HIGHLIGHTER) StrokeCap.Butt else StrokeCap.Round
            Stroke(width * pageWidth, cap = cap, join = StrokeJoin.Round)
        }
        path = penPath ?: Path().apply {
            points.forEachIndexed { i, p ->
                if (i == 0) moveTo(p.x * pageWidth, p.y * pageWidth) else lineTo(p.x * pageWidth, p.y * pageWidth)
            }
        }
        return path
    }

    private fun wave(size: Size, margin: Float): List<PdfPagePoint> = List(SAMPLES + 1) { i ->
        val along = i / SAMPLES.toFloat()
        PdfPagePoint(
            x = margin + along * (size.width - 2 * margin),
            y = size.height / 2f + sin(along * 11f) * size.height * 0.22f * (1f - i / 90f),
            timestamp = i * 9L,
            pressure = 0.25f + 0.5f * sin(along * Math.PI.toFloat()),
        )
    }
}

/** The mark of a favourite: a scribble in its colour and about its width. */
internal val favouriteScribble: Path by lazy { PathParser().parsePathString("M6 21c4-14 9-14 8-3s7 6 12-7").toPath() }

/** Dark ink is lightened where it would disappear on a dark panel. */
internal fun Color.readableOn(isDarkPanel: Boolean): Color {
    val opaque = copy(alpha = 1f)
    return if (isDarkPanel && opaque.luminance() < 0.26f) lerp(opaque, Color(0xFFF5F5F5), 0.62f) else opaque
}
