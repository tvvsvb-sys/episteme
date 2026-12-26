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

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp
import com.aryan.reader.pdf.InkType
import com.aryan.reader.ui.theme.EpistemeColors

/** The pens are drawn point up in a box this wide; the barrel runs out of its bottom. */
internal const val PEN_ART_WIDTH = 40f
internal const val PEN_ART_HEIGHT = 84f

/** What a pen shows of its settings, and the colour for outlines on the current panel. */
internal data class PenArtColors(val ink: Color, val tipWidth: Float, val panel: EpistemeColors) {
    val outline: Color get() = panel.ink
}

private class ArtLayer(
    data: String,
    val stroke: ArtStroke? = null,
    val color: (PenArtColors) -> Color,
) {
    val path: Path = PathParser().parsePathString(data).toPath()
}

private class ArtStroke(val width: (PenArtColors) -> Float, val cap: StrokeCap, dash: FloatArray? = null) {
    val effect = dash?.let { PathEffect.dashPathEffect(it) }
}

private val inkColor: (PenArtColors) -> Color = { it.ink }
private val outlineColor: (PenArtColors) -> Color = { it.outline }

private fun fixed(argb: Long, alpha: Float = 1f): (PenArtColors) -> Color {
    val color = Color(argb).copy(alpha = alpha)
    return { color }
}

/** Nearly black parts, lighter on a dark panel so that they do not vanish into it. */
private fun darkPart(argb: Long): (PenArtColors) -> Color {
    val color = Color(argb)
    val lighter = lerp(color, Color(0xFFDDE8E2), 0.42f)
    return { if (it.panel.isDark) lighter else color }
}

private fun shade(alpha: Float) = fixed(0xFF000000, alpha)
private fun shine(alpha: Float) = fixed(0xFFFFFFFF, alpha)

private fun roundRect(x: Float, y: Float, w: Float, h: Float, r: Float) =
    "M${x + r} ${y}h${w - 2 * r}a$r $r 0 0 1 $r ${r}v${h - 2 * r}a$r $r 0 0 1 ${-r} ${r}h${2 * r - w}" +
        "a$r $r 0 0 1 ${-r} ${-r}v${2 * r - h}a$r $r 0 0 1 $r ${-r}z"

private fun rect(x: Float, y: Float, w: Float, h: Float) = "M$x ${y}h${w}v${h}h${-w}z"

/** A barrel with light on its left and shade on its right. */
private fun barrel(x: Float, y: Float, w: Float, h: Float, corner: Float = 2f, color: (PenArtColors) -> Color) = listOf(
    ArtLayer(roundRect(x, y, w, h, corner), color = color),
    ArtLayer(rect(x + w * 0.14f, y, w * 0.16f, h), color = shine(0.42f)),
    ArtLayer(rect(x + w * 0.7f, y, w * 0.3f, h), color = shade(0.2f)),
)

/** White band with a line as thick and as coloured as the pen writes. */
private fun widthBand(x: Float, w: Float, y: Float = 35f) = listOf(
    ArtLayer(rect(x, y, w, 12f), color = shine(1f)),
    ArtLayer("M${x + 2.5f} ${y + 6f}h${w - 5f}", ArtStroke({ it.tipWidth }, StrokeCap.Butt), inkColor),
)

private fun highlighterBarrel(corner: Float, bandY: Float) =
    listOf(ArtLayer("M12 19h16l3 11H9z", color = darkPart(0xFF3C4742))) +
        barrel(7f, 30f, 26f, 60f, corner) { lerp(Color.White, it.ink, 0.86f) } + widthBand(7f, 26f, bandY)

private val ballpoint = listOf(
    ArtLayer("M18.1 4.4a1.9 1.9 0 1 0 3.8 0a1.9 1.9 0 1 0 -3.8 0z", color = inkColor),
    ArtLayer("M18.4 5h3.2l5 19H13.4z", color = fixed(0xFFAAB5B0)),
    ArtLayer("M18.4 5h1.2l-1 19h-5.2z", color = shine(0.7f)),
) + barrel(12f, 24f, 16f, 5f, 1f, inkColor) + barrel(11f, 29f, 18f, 60f, color = fixed(0xFFDFE6E2)) + widthBand(11f, 18f)

private val gel = listOf(
    ArtLayer("M17.8 4.6a2.2 2.2 0 1 0 4.4 0a2.2 2.2 0 1 0 -4.4 0z", color = inkColor),
    ArtLayer("M17.6 5.5h4.8L25 18H15z", color = fixed(0xFF8D9994)),
    ArtLayer("M17.6 5.5h1.6L18 18h-3z", color = shine(0.6f)),
) + barrel(13f, 18f, 14f, 14f, 3f, inkColor) +
    barrel(11f, 31f, 18f, 60f) { lerp(Color(0xFFEEF3F0), it.ink, 0.34f) } + widthBand(11f, 18f)

private val fountain = listOf(
    ArtLayer("M20 2c2 9 8 14 8 21 0 4-2 7-3 9H15c-1-2-3-5-3-9 0-7 6-12 8-21Z", color = fixed(0xFFCFAE58)),
    ArtLayer("M20 2c-2 9-8 14-8 21 0 4 2 7 3 9h3z", color = shine(0.45f)),
    ArtLayer("M20 5v14", ArtStroke({ 1.1f }, StrokeCap.Butt), fixed(0xFF54471F)),
    ArtLayer("M18 20.5a2 2 0 1 0 4 0a2 2 0 1 0 -4 0z", color = fixed(0xFF54471F)),
    ArtLayer("M18.7 6.4 20 2l1.3 4.4z", color = inkColor),
) + barrel(13f, 32f, 14f, 10f, color = darkPart(0xFF24322C)) + barrel(11f, 42f, 18f, 48f, color = inkColor) + widthBand(11f, 18f, 38f)

private val calligraphy = listOf(
    ArtLayer("M12 4.5 28 2.5 26 24 24 32H16l-2-8z", color = fixed(0xFFB9C3BE)),
    ArtLayer("M12 4.5 17.5 3.8 17 32h-1l-2-8z", color = shine(0.6f)),
    ArtLayer("M12 4.5 28 2.5l-.4 4.2-15.2 1.9z", color = inkColor),
    ArtLayer("M20 10v11", ArtStroke({ 1.2f }, StrokeCap.Butt), fixed(0xFF4A5651)),
) + barrel(13f, 32f, 14f, 6f, color = fixed(0xFF5A2A35)) + barrel(11f, 38f, 18f, 52f, color = fixed(0xFF7C3546)) + widthBand(11f, 18f, 39f)

private val brush = listOf(
    ArtLayer("M20 1.5c3 7 7 11 6.5 19-.2 4-1.5 6-2.5 8h-8c-1-2-2.3-4-2.5-8-.5-8 3.5-12 6.5-19Z", color = inkColor),
    ArtLayer("M20 1.5c-3 7-7 11-6.5 19 .2 4 1.5 6 2.5 8h2c-2-9-1-18 2-27Z", color = shine(0.28f)),
) + barrel(14f, 28f, 12f, 8f, 1f, fixed(0xFFC3A24C)) + barrel(12f, 35f, 16f, 55f, color = fixed(0xFF2D3A5C)) + widthBand(12f, 16f, 37f)

private val pencil = listOf(
    ArtLayer("M20 3 29 27H11Z", color = fixed(0xFFE0BB86)),
    ArtLayer("M20 3 15 27h-4z", color = shine(0.35f)),
    ArtLayer("m20 3 9 24h-5z", color = shade(0.12f)),
    ArtLayer("M20 3 16.8 11.6c2 1.3 4.4 1.3 6.4 0z", color = inkColor),
    ArtLayer(
        "M11 27c1.2-3.4 3.8-3.4 5 0 1.3-3.4 6.7-3.4 8 0 1.2-3.4 3.8-3.4 5 0v63H11z",
        color = fixed(0xFF2F7A60),
    ),
    ArtLayer("M11 27c1.2-3.4 3.8-3.4 5 0v63h-5z", color = shine(0.3f)),
    ArtLayer("M24 27c1.2-3.4 3.8-3.4 5 0v63h-5z", color = shade(0.22f)),
) + widthBand(11f, 18f)

private val marker = listOf(
    ArtLayer("M15 10c0-8 10-8 10 0v9H15z", color = inkColor),
    ArtLayer("M22 4.6c2 .8 3 2.6 3 5.4v9h-3z", color = shade(0.18f)),
    ArtLayer("M12 19h16l2 11H10z", color = darkPart(0xFF2C3531)),
) + barrel(8f, 30f, 24f, 60f, 4f, inkColor) + widthBand(8f, 24f)

private val flatHighlighter = listOf(
    ArtLayer("M13.5 9 26 3.5V19H13.5z", color = inkColor),
    ArtLayer("M22 5.3 26 3.5V19h-4z", color = shade(0.14f)),
) + highlighterBarrel(corner = 4f, bandY = 35f)

private val roundHighlighter = listOf(
    ArtLayer("M13 13c0-12 14-12 14 0v7H13z", color = inkColor),
    ArtLayer("M23 5.3c2.6 1.2 4 3.7 4 7.7v7h-4z", color = shade(0.13f)),
) + highlighterBarrel(corner = 13f, bandY = 37f)

private val eraser = listOf(
    ArtLayer("M10 11q0-5 5-6l11-1q5 0 5 5v24H10z", color = fixed(0xFFE98F88)),
    ArtLayer("M10 11q0-5 5-6l2-.2V33h-7z", color = shine(0.4f)),
    ArtLayer("M26 4q5 0 5 5v24h-5z", color = shade(0.12f)),
) + barrel(8f, 30f, 25f, 60f, 3f, fixed(0xFF3F6CAB)) + ArtLayer(rect(8f, 38f, 25f, 5f), color = shine(0.9f))

private val lasso = listOf(
    ArtLayer(
        "M6 19a14 15 0 1 1 28 0a14 15 0 1 1 -28 0z",
        ArtStroke({ 3f }, StrokeCap.Round, floatArrayOf(6.5f, 4.2f)),
        outlineColor,
    ),
    ArtLayer("M15.5 36a4.5 4.5 0 1 0 9 0a4.5 4.5 0 1 0 -9 0z", ArtStroke({ 3f }, StrokeCap.Butt), outlineColor),
    ArtLayer("M20 41c-5 9 6 13 1 22-3 6 1 10 0 21", ArtStroke({ 3f }, StrokeCap.Round), outlineColor),
)

/** A letter on a writing line, in the same outline style as the lasso. */
private val text = listOf(
    ArtLayer("M8.5 13V7h23v6M20 7v29M15 36h10", ArtStroke({ 3.2f }, StrokeCap.Round), outlineColor),
    ArtLayer("M7 46h26", ArtStroke({ 3f }, StrokeCap.Round, floatArrayOf(6.5f, 5.2f)), outlineColor),
)

private val InkType.artwork: List<ArtLayer>
    get() = when (this) {
        InkType.PEN -> ballpoint
        InkType.GEL_PEN -> gel
        InkType.FOUNTAIN_PEN -> fountain
        InkType.CALLIGRAPHY_PEN -> calligraphy
        InkType.BRUSH -> brush
        InkType.PENCIL -> pencil
        InkType.MARKER -> marker
        InkType.HIGHLIGHTER -> flatHighlighter
        InkType.HIGHLIGHTER_ROUND -> roundHighlighter
        InkType.ERASER -> eraser
        InkType.SELECT -> lasso
        InkType.TEXT -> text
    }

/** The width shown on the pen's band, in artwork units. */
internal fun bandLineWidth(tool: InkType, look: ToolLook): Float {
    val width = look.width * WIDTH_UNITS_PER_PAGE
    return if (tool.isHighlighter) (width / 4f).coerceIn(2f, 9f) else (width * 0.75f).coerceIn(0.9f, 9f)
}

/** Draws [tool] into a box of [size], keeping its proportions. */
internal fun DrawScope.drawPenArt(tool: InkType, colors: PenArtColors, topLeft: Offset, size: Size) {
    val factor = minOf(size.width / PEN_ART_WIDTH, size.height / PEN_ART_HEIGHT)
    val inset = Offset((size.width - PEN_ART_WIDTH * factor) / 2f, (size.height - PEN_ART_HEIGHT * factor) / 2f)
    translate(topLeft.x + inset.x, topLeft.y + inset.y) {
        scale(factor, factor, Offset.Zero) {
            clipRect(0f, 0f, PEN_ART_WIDTH, PEN_ART_HEIGHT) {
                if (colors.panel.isDark) drawLightEdge(tool.artwork)
                tool.artwork.forEach { drawArtLayer(it, colors) }
            }
        }
    }
}

/** Under the pen, so that only the outside of it shows: keeps black pens apart from a dark panel. */
private fun DrawScope.drawLightEdge(layers: List<ArtLayer>) {
    layers.forEach { layer ->
        if (layer.stroke == null) drawPath(layer.path, darkPanelEdge, style = Stroke(1.6f, join = StrokeJoin.Round))
    }
}

private val darkPanelEdge = Color(0xFF93A39B)

private fun DrawScope.drawArtLayer(layer: ArtLayer, colors: PenArtColors) {
    val stroke = layer.stroke
    drawPath(
        path = layer.path,
        color = layer.color(colors),
        style = if (stroke == null) Fill else Stroke(stroke.width(colors), cap = stroke.cap, pathEffect = stroke.effect),
    )
}

/**
 * One tool of the tray: [rise] 0 is resting, 1 is in hand. [turn] is 0 on the bottom edge and up to
 * a half circle on the others, so that pens always point at the page. [side] goes from 0 to 1 as
 * the slot becomes the square one of a side tray.
 */
internal fun DrawScope.drawTrayTool(
    tool: InkType,
    colors: PenArtColors,
    accent: Color,
    rise: Float,
    turn: Float,
    side: Float,
) {
    val width = 48.dp.toPx()
    val height = size.height
    val left = (size.width - width) / 2f
    // A letter stays upright on every edge.
    val isLetter = tool == InkType.TEXT
    rotate(turn, center) {
        // The raised tip may leave the tray, the barrel never does.
        clipRect(left - 8.dp.toPx(), -40.dp.toPx() * (1f - side), left + width + 8.dp.toPx(), height) {
            drawToolHighlight(accent, rise, left, width, inset = 5.dp.toPx() - 3.dp.toPx() * side)
            val top = (17f - 5f * side - rise * (23f - 14f * side)).dp.toPx()
            if (!isLetter) drawPenArt(tool, colors, Offset(left + 5.dp.toPx(), top), Size(38.dp.toPx(), 80.dp.toPx()))
        }
    }
    if (isLetter) {
        drawPenArt(tool, colors, Offset(left + 5.dp.toPx(), center.y - 21.dp.toPx()), Size(38.dp.toPx(), 80.dp.toPx()))
    }
}

private fun DrawScope.drawToolHighlight(accent: Color, rise: Float, left: Float, width: Float, inset: Float) {
    if (rise <= 0f) return
    val x = left + 3.dp.toPx()
    val box = Size(width - 6.dp.toPx(), size.height - 2 * inset)
    val corner = CornerRadius(15.dp.toPx())
    drawRoundRect(accent.copy(alpha = 0.24f * rise), Offset(x, inset), box, corner)
    val area = Path().apply {
        addRoundRect(RoundRect(x, inset, x + box.width, inset + box.height, corner))
    }
    val above = Path().apply {
        addRoundRect(
            RoundRect(x, inset - 4.dp.toPx(), x + box.width, inset + box.height - 4.dp.toPx(), corner)
        )
    }
    // The crescent along the bottom edge.
    val foot = Path().apply { op(area, above, PathOperation.Difference) }
    drawPath(foot, accent.copy(alpha = rise))
}
