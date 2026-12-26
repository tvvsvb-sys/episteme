package com.aryan.reader.shared.pdf

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SharedPdfPenGeometryTest {

    private val aspect = 1.414f
    private val pens = listOf(
        PdfInkTool.PEN, PdfInkTool.GEL_PEN, PdfInkTool.FOUNTAIN_PEN, PdfInkTool.CALLIGRAPHY_PEN,
        PdfInkTool.BRUSH, PdfInkTool.PENCIL, PdfInkTool.MARKER,
    )

    /** Loops, reversals and sharp corners, going from light to firm. */
    private fun scribble(count: Int = 600, pressure: (Float) -> Float = { 0.1f + 0.8f * it }): List<PdfPagePoint> {
        val random = Random(7)
        return List(count) { i ->
            val a = i * 0.16f
            val corner = if ((i / 25) % 2 == 0) 0.012f * (i % 25) / 25f else 0.012f * (25 - i % 25) / 25f
            PdfPagePoint(
                x = 0.1f + (i % 300) * 0.002f + 0.02f * cos(a) + random.nextFloat() * 0.0002f,
                y = 0.2f + (i / 300) * 0.05f + 0.015f * sin(a) + corner,
                timestamp = 1_000L + i * 4,
                pressure = pressure(i / count.toFloat()),
            )
        }
    }

    private fun line(count: Int, pressure: (Float) -> Float) = List(count) { i ->
        PdfPagePoint(0.1f + i * 0.001f, 0.5f, i * 4L, pressure(i / (count - 1f)))
    }

    private fun contours(tool: PdfInkTool, points: List<PdfPagePoint>, width: Float = 0.008f): List<List<Float>> {
        val out = mutableListOf<List<Float>>()
        sharedPdfPenContours(tool, points, SharedPdfPagePointReader, width, aspect) { c ->
            for (i in 0 until c.contourCount) out += (c.start(i) * 2 until c.end(i) * 2).map { c.xy[it] }
        }
        return out
    }

    private fun area(polygon: List<Float>): Double {
        var sum = 0.0
        val n = polygon.size / 2
        for (i in 0 until n) {
            val j = (i + 1) % n
            sum += polygon[i * 2].toDouble() * polygon[j * 2 + 1] - polygon[j * 2].toDouble() * polygon[i * 2 + 1]
        }
        return sum / 2
    }

    /** Height of the ink above and below a horizontal line, at page unit [x]. */
    private fun thickness(shape: List<List<Float>>, x: Float): Float {
        var low = Float.MAX_VALUE
        var high = -Float.MAX_VALUE
        for (polygon in shape) for (i in 0 until polygon.size / 2) {
            val j = (i + 1) % (polygon.size / 2)
            val x0 = polygon[i * 2]
            val x1 = polygon[j * 2]
            if ((x0 <= x) == (x1 <= x)) continue
            val y = polygon[i * 2 + 1] + (polygon[j * 2 + 1] - polygon[i * 2 + 1]) * (x - x0) / (x1 - x0)
            low = minOf(low, y)
            high = maxOf(high, y)
        }
        return if (high < low) 0f else high - low
    }

    @Test
    fun `ink drawn point by point is identical to the finished stroke`() {
        val points = scribble()
        for (tool in pens) {
            val live = SharedPdfPenStroke(tool, 0.008f, hasPressure = true)
            val scratch = SharedPdfInkContours()
            val tail = SharedPdfInkContours()
            val finished = mutableListOf<List<Float>>()
            fun copy(c: SharedPdfInkContours, into: MutableList<List<Float>>) {
                for (i in 0 until c.contourCount) into += (c.start(i) * 2 until c.end(i) * 2).map { c.xy[it] }
            }
            var shown = 0
            while (shown < points.size) {
                shown = minOf(points.size, shown + 3)
                for (i in live.rewindToSettled() until shown) {
                    val p = points[i]
                    // Points near the pen are still moving when they are first shown.
                    val drift = if (i > shown - SHARED_PDF_INK_UNSETTLED_POINTS && shown < points.size) 0.0003f else 0f
                    live.addPoint((p.x + drift) * 2048f, p.y * 2048f * aspect, p.timestamp, p.pressure, p.tilt)
                }
                live.update(scratch, tail) { copy(it, finished) }
            }
            copy(tail, finished)
            assertEquals(contours(tool, points), finished, "$tool")
        }
    }

    @Test
    fun `work per new point does not grow with the stroke`() {
        val points = scribble(4_000) { 0.6f }
        for (tool in pens) {
            val live = SharedPdfPenStroke(tool, 0.008f, hasPressure = true)
            val scratch = SharedPdfInkContours()
            val tail = SharedPdfInkContours()
            var early = 0
            var late = 0
            for (shown in 1..points.size) {
                for (i in live.rewindToSettled() until shown) {
                    val p = points[i]
                    live.addPoint(p.x * 2048f, p.y * 2048f * aspect, p.timestamp, p.pressure, p.tilt)
                }
                live.update(scratch, tail) {}
                if (shown < 2_000) early = maxOf(early, tail.vertexCount) else late = maxOf(late, tail.vertexCount)
            }
            assertTrue(late <= early * 1.2f, "$tool redraws $late vertices late in a stroke, $early early on")
        }
    }

    @Test
    fun `every shape winds the same way so overlaps never cut holes`() {
        for (tool in pens - PdfInkTool.PENCIL) {
            val shapes = contours(tool, scribble())
            assertTrue(shapes.isNotEmpty())
            assertTrue(shapes.all { area(it) > -1e-2 }, "$tool has a reversed contour")
        }
    }

    @Test
    fun `a sudden pressure change never makes a visible step`() {
        val jump = line(200) { if (it < 0.5f) 0.05f else 1f }
        for (tool in listOf(PdfInkTool.PEN, PdfInkTool.FOUNTAIN_PEN, PdfInkTool.BRUSH)) {
            val shape = contours(tool, jump)
            var previous = thickness(shape, 260f)
            var x = 260f
            while (x < 560f) {
                x += 1f
                val now = thickness(shape, x)
                assertTrue(abs(now - previous) <= SharedPdfPenStroke.MAX_WIDTH_SLOPE * 1f + 0.2f, "$tool steps from $previous to $now at $x")
                previous = now
            }
        }
    }

    @Test
    fun `each pen answers to pressure in its own way`() {
        val ramp = line(400) { it }
        fun ratio(tool: PdfInkTool): Float {
            val shape = contours(tool, ramp)
            return thickness(shape, 0.45f * 2048) / thickness(shape, 0.15f * 2048)
        }
        assertEquals(1f, ratio(PdfInkTool.GEL_PEN), 0.01f)
        assertTrue(ratio(PdfInkTool.PEN) in 1.1f..1.6f)
        assertTrue(ratio(PdfInkTool.MARKER) in 1.0f..1.15f)
        assertTrue(ratio(PdfInkTool.FOUNTAIN_PEN) > 1.8f)
        assertTrue(ratio(PdfInkTool.BRUSH) > 3.5f)
    }

    @Test
    fun `calligraphy nib is broad one way and thin the other`() {
        fun width(angle: Double): Float {
            val points = List(200) { i ->
                PdfPagePoint((0.2 + i * 0.001 * cos(angle)).toFloat(), ((0.6 + i * 0.001 * sin(angle)) / aspect).toFloat(), i * 4L, 0.5f)
            }
            return (contours(PdfInkTool.CALLIGRAPHY_PEN, points).sumOf { area(it) } / (200 * 0.001 * 2048)).toFloat()
        }
        assertTrue(width(PI / 4) > 3 * width(-PI / 4))
    }

    @Test
    fun `pencil leaves more graphite with pressure and spreads when tilted`() {
        fun coverage(pressure: Float, tilt: Float = PDF_INK_UNKNOWN): Double =
            contours(PdfInkTool.PENCIL, line(400) { pressure }.map { it.copy(tilt = tilt) }).sumOf { area(it) }
        assertTrue(coverage(0.9f) > 2.2 * coverage(0.2f))

        fun spread(tilt: Float): Float {
            val ys = contours(PdfInkTool.PENCIL, line(400) { 0.6f }.map { it.copy(tilt = tilt) }).flatMap { p -> p.filterIndexed { i, _ -> i % 2 == 1 } }
            return ys.max() - ys.min()
        }
        assertTrue(spread(1.2f) > 1.8f * spread(0.3f))
    }

    @Test
    fun `brush and fountain strokes taper and ballpoint does not`() {
        val steady = line(400) { 0.6f }
        fun startShare(tool: PdfInkTool): Float {
            val shape = contours(tool, steady)
            return thickness(shape, 0.1f * 2048 + 1f) / thickness(shape, 0.3f * 2048)
        }
        assertTrue(startShare(PdfInkTool.BRUSH) < 0.45f)
        assertTrue(startShare(PdfInkTool.FOUNTAIN_PEN) < 0.75f)
        assertTrue(startShare(PdfInkTool.PEN) > 0.8f)
    }

    @Test
    fun `strokes without pressure keep their original renderer`() {
        for (tool in listOf(PdfInkTool.PEN, PdfInkTool.FOUNTAIN_PEN, PdfInkTool.PENCIL, PdfInkTool.HIGHLIGHTER, PdfInkTool.HIGHLIGHTER_ROUND)) {
            assertFalse(sharedPdfUsesPenGeometry(tool, strokeHasPressure = false), "$tool")
        }
        assertFalse(sharedPdfUsesPenGeometry(PdfInkTool.HIGHLIGHTER, strokeHasPressure = true))
    }

    @Test
    fun `a finger draws an even line with the new pens`() {
        val finger = line(400) { 0f }.map { it.copy(pressure = PDF_INK_UNKNOWN) }
        for (tool in listOf(PdfInkTool.GEL_PEN, PdfInkTool.BRUSH, PdfInkTool.MARKER)) {
            val shape = contours(tool, finger)
            val widths = (220..980 step 20).map { thickness(shape, it.toFloat()) }
            assertTrue(widths.max() - widths.min() < 0.15f, "$tool varies from ${widths.min()} to ${widths.max()}")
        }
    }

    @Test
    fun `dots and repeated points stay visible and finite`() {
        val dot = PdfPagePoint(0.5f, 0.5f, 10L, pressure = 0.02f)
        for (tool in pens) for (points in listOf(listOf(dot), listOf(dot, dot), listOf(dot, dot.copy(x = 0.5003f), dot), List(400) { dot })) {
            val shape = contours(tool, points)
            assertTrue(shape.flatten().all { it.isFinite() }, "$tool")
            if (tool != PdfInkTool.PENCIL || points.distinct().size == 1) assertTrue(shape.sumOf { area(it) } > 1.0, "$tool lost a dot")
        }
    }

    @Test
    fun `exported ink is the outline shown on screen`() {
        val points = scribble()
        for (tool in pens) {
            val export = SharedPdfInkAnnotationExport("a", 0, tool, points, 0xFF336699.toInt(), 0.008f, "")
            val content = export.pdfInkAppearance(600f, 600f * aspect, 0)
            val expected = contours(tool, points)
            assertEquals(expected.size, content.split("h\n").size - 1, "$tool")
            assertTrue(content.contains(" rg\n") && content.endsWith("f\nQ\n"))
            assertEquals(tool == PdfInkTool.MARKER, content.contains("/GS gs"), "$tool")

            val first = content.substringAfter(" rg\n").lineSequence().first().split(' ')
            assertEquals(expected[0][0] * 600f / 2048f, first[0].toFloat(), 0.01f)
            assertEquals(600f * aspect - expected[0][1] * 600f / 2048f, first[1].toFloat(), 0.01f)
        }
    }

    @Test
    fun `ink stays inside the annotation box every exporter reserves`() {
        // The exporters pad the point bounds by 1.5 stroke widths and PDF viewers clip to that.
        val width = 0.008f
        for (tool in pens) {
            val points = scribble(pressure = { 1f }).map { it.copy(tilt = 1.4f) }
            val pad = 1.5f * width * 2048
            val x = contours(tool, points, width).flatMap { p -> p.filterIndexed { i, _ -> i % 2 == 0 } }
            assertTrue(x.min() >= points.minOf { it.x } * 2048 - pad && x.max() <= points.maxOf { it.x } * 2048 + pad, "$tool")
        }
    }

    @Test
    fun `old fountain strokes export with the edges drawn on screen`() {
        val points = line(5) { 0f }.map { PdfPagePoint(it.x, it.y, it.timestamp) }
        val fountain = SharedPdfInkAnnotationExport("a", 0, PdfInkTool.FOUNTAIN_PEN, points, -16777216, 0.01f, "")
        assertTrue(fountain.pdfInkAppearance(600f, 800f, 0).endsWith("h\nf\nQ\n"))

        val pen = fountain.copy(tool = PdfInkTool.PEN).pdfInkAppearance(600f, 800f, 0)
        assertTrue(pen.endsWith("S\nQ\n") && pen.contains("6 w"))
    }

    @Test
    fun `a stroke looks the same after it is saved and loaded`() {
        val smoother = SharedPdfInkSmoother()
        val points = mutableListOf<PdfPagePoint>()
        for (raw in scribble()) {
            smoother.add(raw.x, raw.y, raw.timestamp, raw.pressure)
            points += raw
            for (age in 0 until smoother.revisedCount) {
                val i = points.lastIndex - age
                points[i] = points[i].copy(x = smoother.x(age), y = smoother.y(age), pressure = smoother.pressure(age))
            }
        }
        val saved = SharedPdfLegacyInkCodec.encode(listOf(SharedPdfLegacyInkAnnotation("a", 0, colorArgb = -1, strokeWidth = 0.008f, points = points)))
        val loaded = SharedPdfLegacyInkCodec.decode(saved) { "x" }.annotations.single().points
        assertEquals<List<PdfPagePoint>>(points, loaded)
        assertNull(loaded.firstOrNull { !it.hasPressure })
    }
}
