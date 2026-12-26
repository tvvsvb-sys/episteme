package com.aryan.reader.shared.pdf

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SharedPdfInkEraserTest {
    private val aspect = 0.7f

    private fun pt(x: Float, visualY: Float, i: Int, pressure: Float = PDF_INK_UNKNOWN) =
        PdfPagePoint(x, visualY * aspect, 1_000L + i * 8, pressure)

    private fun line(pressure: Float = PDF_INK_UNKNOWN) = List(101) { pt(0.1f + it * 0.004f, 0.5f, it, pressure) }

    private fun erase(
        tool: PdfInkTool,
        points: List<PdfPagePoint>,
        from: PdfPagePoint?,
        to: PdfPagePoint,
        radius: Float = 0.02f,
        width: Float = 0.008f,
    ): List<List<PdfPagePoint>> {
        val sweep = SharedPdfEraserSweep(from, to, radius, aspect)
        return sharedPdfInkPiecesOutside(tool, points, sweep.hits(points, SharedPdfPagePointReader, sharedPdfEraserReach(tool, width)))
    }

    @Test
    fun aTouchInTheMiddleLeavesTwoPiecesWhoseInkEndsAtTheEraser() {
        val pieces = erase(PdfInkTool.PEN, line(), null, pt(0.3f, 0.5f, 0))
        assertEquals(2, pieces.size)
        // Radius .02 and half a stroke width: the round tips end exactly at .28 and .32.
        assertEquals(0.276f, pieces[0].last().x, 2e-5f)
        assertEquals(0.324f, pieces[1].first().x, 2e-5f)
        assertEquals(line().first(), pieces[0].first())
        assertEquals(line().last(), pieces[1].last())
        assertTrue(pieces.all { piece -> piece.zipWithNext { a, b -> a.timestamp <= b.timestamp }.all { it } })
    }

    @Test
    fun aFlatHighlighterIsCutAtTheEraserItself() {
        val pieces = erase(PdfInkTool.HIGHLIGHTER, line(), null, pt(0.3f, 0.5f, 0), width = 0.035f)
        assertEquals(0.28f, pieces[0].last().x, 2e-5f)
    }

    @Test
    fun aMissReturnsTheSameStroke() {
        val points = line()
        assertTrue(erase(PdfInkTool.PEN, points, null, pt(0.3f, 0.6f, 0)).single() === points)
    }

    @Test
    fun aFastSwipeCutsWhatLiesBetweenItsSamples() {
        // Both samples are far from the line; only the path between them crosses it.
        val pieces = erase(PdfInkTool.PEN, line(), pt(0.3f, 0.3f, 0), pt(0.3f, 0.7f, 0))
        assertEquals(2, pieces.size)
        assertEquals(0.276f, pieces[0].last().x, 2e-5f)
    }

    @Test
    fun sparseStrokesAreCutBetweenTheirPoints() {
        val pieces = erase(PdfInkTool.PEN, listOf(pt(0.1f, 0.5f, 0), pt(0.9f, 0.5f, 1)), null, pt(0.5f, 0.5f, 0))
        assertEquals(listOf(0.1f, 0.476f), pieces[0].map { it.x })
        assertEquals(listOf(0.524f, 0.9f), pieces[1].map { it.x })
    }

    @Test
    fun aSwipeAlongTheWholeStrokeLeavesNothing() {
        assertEquals(emptyList(), erase(PdfInkTool.PEN, line(), pt(0.05f, 0.5f, 0), pt(0.6f, 0.505f, 0)))
        assertEquals(emptyList(), erase(PdfInkTool.PEN, listOf(pt(0.3f, 0.5f, 0)), null, pt(0.31f, 0.5f, 0)))
    }

    /** Checked against a plain dense walk: no ink under the eraser survives, no other ink is lost. */
    @Test
    fun exactlyTheCoveredPartOfACurveGoes() {
        val loop = List(200) { i ->
            val a = i * 2 * PI / 60
            pt(0.3f + i * 0.001f + 0.05f * cos(a).toFloat(), 0.5f + 0.05f * sin(a).toFloat(), i)
        }
        val from = pt(0.28f, 0.42f, 0)
        val to = pt(0.45f, 0.56f, 0)
        val pieces = erase(PdfInkTool.PEN, loop, from, to, radius = 0.01f)
        fun walk(points: List<PdfPagePoint>) = points.zipWithNext().flatMap { (a, b) ->
            (0 until 20).map { k -> Pair(a.x + (b.x - a.x) * k / 20, (a.y + (b.y - a.y) * k / 20) / aspect) }
        }
        fun distance(p: Pair<Float, Float>): Float {
            val ex = to.x - from.x
            val ey = (to.y - from.y) / aspect
            val t = (((p.first - from.x) * ex + (p.second - from.y / aspect) * ey) / (ex * ex + ey * ey)).coerceIn(0f, 1f)
            return hypot(p.first - from.x - ex * t, p.second - from.y / aspect - ey * t)
        }
        assertTrue(pieces.size > 2)
        assertTrue(pieces.flatMap(::walk).all { distance(it) > 0.014f - 5e-5f })
        val spacing = 0.0052f / 20
        val kept = pieces.flatMap(::walk)
        for (p in walk(loop)) if (distance(p) > 0.014f + 2 * spacing) {
            assertTrue(kept.any { abs(it.first - p.first) < 2 * spacing && abs(it.second - p.second) < 2 * spacing }, "lost $p")
        }
    }

    /** Pieces keep the width the stroke had, at every pen, right up to the cut. */
    @Test
    fun cuttingDoesNotReshapeTheInkThatStays() {
        val pens = listOf(PdfInkTool.PEN, PdfInkTool.GEL_PEN, PdfInkTool.FOUNTAIN_PEN, PdfInkTool.CALLIGRAPHY_PEN, PdfInkTool.BRUSH)
        val whole = line(pressure = 0.6f)
        for (tool in pens) {
            val pieces = erase(tool, whole, null, pt(0.3f, 0.5f, 0))
            // Away from the round tip itself, but well inside any taper.
            for ((piece, x) in listOf(pieces[0] to 0.265f, pieces[1] to 0.335f)) {
                assertEquals(thickness(tool, whole, x), thickness(tool, piece, x), 0.35f, "$tool at $x")
            }
        }
    }

    @Test
    fun oldFountainAndPencilStrokesKeepTheirLook() {
        val old = line()
        val piece = erase(PdfInkTool.FOUNTAIN_PEN, old, null, pt(0.3f, 0.5f, 0))[1]
        fun width(points: List<PdfPagePoint>, x: Float): Float {
            val (left, right) = SharedPdfInkRenderer.calculateFountainPenEdges(points, 10f, 1000f, 1000f / aspect)
            return left.indices.minBy { abs(left[it].x - x) }.let { (left[it] - right[it]).getDistance() }
        }
        assertEquals(width(old, 330f), width(piece, 330f), 0.5f)

        fun speed(points: List<PdfPagePoint>) =
            points.zipWithNext { a, b -> pdfVisualDistance(a, b, aspect) }.sum() / (points.last().timestamp - points.first().timestamp)
        // Slow start, fast end: each half on its own would get another darkness.
        val uneven = List(60) { PdfPagePoint(0.1f + it * 0.005f, 0.4f, 1_000L + if (it < 30) it * 20L else 600L + (it - 30) * 3L) }
        val halves = erase(PdfInkTool.PENCIL, uneven, null, pt(0.25f, 0.4f / aspect, 0))
        assertEquals(2, halves.size)
        halves.forEach { assertEquals(speed(uneven), speed(it), speed(uneven) * 0.02f) }
    }

    @Test
    fun cutPiecesLookTheSameAfterSavingAndLoading() {
        val piece = erase(PdfInkTool.BRUSH, line(pressure = 0.333f), null, pt(0.3f, 0.5f, 0))[1]
        val saved = SharedPdfLegacyInkCodec.encode(
            listOf(SharedPdfLegacyInkAnnotation(id = "a", pageIndex = 0, colorArgb = -1, strokeWidth = 0.008f, points = piece)),
        )
        val loaded = SharedPdfLegacyInkCodec.decode(saved) { "x" }.annotations.single().points
        assertEquals(contours(PdfInkTool.BRUSH, piece.map { it.withPdfInkSavedPrecision() }), contours(PdfInkTool.BRUSH, loaded))
        assertEquals(piece[0].x, loaded[0].x)
        assertEquals(piece[0], piece[1])
        assertEquals(loaded[0], loaded[1])
    }

    @Test
    fun boundsRuleOutOnlyStrokesThatCannotBeTouched() {
        val sweep = SharedPdfEraserSweep(null, pt(0.3f, 0.5f, 0), 0.02f, aspect)
        assertTrue(sweep.mayTouch(pdfInkPointsBounds(line())!!, 0.008f))
        assertFalse(sweep.mayTouch(PdfPageBounds(0.33f, 0f, 1f, 1f), 0.008f))
        assertFalse(sweep.mayTouch(PdfPageBounds(0f, 0.53f * aspect, 1f, 1f), 0.008f))
    }

    @Test
    fun modesDecideWhichToolsAreErased() {
        assertTrue(SharedPdfEraserMode.PART.erases(PdfInkTool.PEN))
        assertFalse(SharedPdfEraserMode.HIGHLIGHTER.erases(PdfInkTool.PEN))
        assertTrue(SharedPdfEraserMode.HIGHLIGHTER.erases(PdfInkTool.HIGHLIGHTER_ROUND))
        assertEquals(SharedPdfEraserMode.PART, SharedPdfEraserMode.fromName("something newer"))
    }

    private fun contours(tool: PdfInkTool, points: List<PdfPagePoint>): List<List<Float>> {
        val out = mutableListOf<List<Float>>()
        sharedPdfPenContours(tool, points, SharedPdfPagePointReader, 0.008f, 1f / aspect) { c ->
            for (i in 0 until c.contourCount) out += (c.start(i) * 2 until c.end(i) * 2).map { c.xy[it] }
        }
        return out
    }

    /** Height of the ink over position [x], in 1/2048 page widths. */
    private fun thickness(tool: PdfInkTool, points: List<PdfPagePoint>, x: Float): Float {
        val at = x * SHARED_PDF_PEN_UNITS_PER_PAGE
        val crossings = contours(tool, points).flatMap { polygon ->
            (0 until polygon.size / 2).mapNotNull { i ->
                val j = (i + 1) % (polygon.size / 2)
                val x0 = polygon[i * 2]
                val x1 = polygon[j * 2]
                if ((x0 <= at) == (x1 <= at)) null
                else polygon[i * 2 + 1] + (polygon[j * 2 + 1] - polygon[i * 2 + 1]) * (at - x0) / (x1 - x0)
            }
        }
        return if (crossings.isEmpty()) 0f else crossings.max() - crossings.min()
    }
}
