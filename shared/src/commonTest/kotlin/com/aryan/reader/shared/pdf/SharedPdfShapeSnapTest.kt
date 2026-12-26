package com.aryan.reader.shared.pdf

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Draw-and-hold shapes. Strokes are built in "page widths" (what the eye sees)
 * and converted to normalized coords for an A4-like page, so a test that calls
 * something a circle means a circle on screen.
 */
class SharedPdfShapeSnapTest {

    private val aspect = 0.707f

    /** (x, y) in page widths -> normalized page coords. */
    private fun pt(x: Double, y: Double, index: Int = 0) =
        PdfPagePoint(x.toFloat(), (y * aspect).toFloat(), 1_000L + index * 8L)

    private val PdfPagePoint.visualY get() = y / aspect

    private fun stroke(vararg vertices: Pair<Double, Double>, noise: Double = 0.0): List<PdfPagePoint> {
        val random = Random(1)
        val raw = vertices.toList().zipWithNext().flatMap { (a, b) ->
            (0 until 24).map { step ->
                val t = step / 24.0
                (a.first + (b.first - a.first) * t) to (a.second + (b.second - a.second) * t)
            }
        } + vertices.last()
        return raw.mapIndexed { index, (x, y) ->
            pt(x + random.nextDouble(-1.0, 1.0) * noise, y + random.nextDouble(-1.0, 1.0) * noise, index)
        }
    }

    private fun arc(
        radiusX: Double,
        radiusY: Double = radiusX,
        startDegrees: Double = -90.0,
        sweepDegrees: Double = 360.0,
        tiltDegrees: Double = 0.0,
        wobble: Double = 0.0,
    ): List<PdfPagePoint> = (0..90).map { step ->
        val angle = (startDegrees + sweepDegrees * step / 90.0) * PI / 180
        val grow = 1 + wobble * sin(2 * angle + 0.4) + wobble * cos(3 * angle)
        val x = radiusX * grow * cos(angle)
        val y = radiusY * grow * sin(angle)
        val tilt = tiltDegrees * PI / 180
        pt(0.5 + x * cos(tilt) - y * sin(tilt), 0.6 + x * sin(tilt) + y * cos(tilt), step)
    }

    private fun ring(corners: Int, startDegrees: Double, step: Int = 1) = Array(corners + 1) { index ->
        val angle = (startDegrees + 360.0 * index * step / corners) * PI / 180
        (0.5 + 0.18 * cos(angle)) to (0.6 + 0.18 * sin(angle))
    }

    private fun snap(points: List<PdfPagePoint>) = recognizeSharedPdfShape(points, aspect)

    private fun assertCircle(shape: SharedPdfSnappedShape?, radius: Float) {
        assertEquals(SharedPdfShapeKind.CIRCLE, shape?.kind)
        val points = shape!!.points
        val radii = points.map { hypot(it.x - shape.anchor.x, it.visualY - shape.anchor.visualY) }
        assertTrue(radii.max() - radii.min() < 0.002f, "not round on screen: ${radii.min()}..${radii.max()}")
        assertEquals(radius, radii.average().toFloat(), radius * 0.08f)
        assertEquals(points.first().copy(timestamp = 0L), points.last().copy(timestamp = 0L))
    }

    @Test
    fun roughLoopBecomesATrueCircleOnScreen() {
        assertCircle(snap(arc(0.15, wobble = 0.04)), 0.15f)
        assertCircle(snap(arc(0.15, 0.165)), 0.157f)
    }

    @Test
    fun loopThatStopsShortOrOverlapsIsStillACircle() {
        assertCircle(snap(arc(0.15, sweepDegrees = 318.0, wobble = 0.02)), 0.15f)
        assertCircle(snap(arc(0.15, sweepDegrees = 420.0, wobble = 0.02)), 0.15f)
    }

    @Test
    fun stretchedLoopBecomesALevelEllipse() {
        val shape = snap(arc(0.2, 0.1, tiltDegrees = 5.0, wobble = 0.02))
        assertEquals(SharedPdfShapeKind.ELLIPSE, shape?.kind)
        val left = shape!!.points.minBy { it.x }
        val right = shape.points.maxBy { it.x }
        assertEquals(left.y, right.y, 0.001f)
        assertEquals(0.4f, right.x - left.x, 0.03f)
    }

    @Test
    fun lineSnapsStraightAndLevel() {
        val level = snap(stroke(0.2 to 0.5, 0.7 to 0.53, noise = 0.004))
        assertEquals(SharedPdfShapeKind.LINE, level?.kind)
        assertEquals(1, level!!.points.map { it.y }.distinct().size)
        val upright = snap(stroke(0.5 to 0.3, 0.52 to 0.8, noise = 0.004))
        assertEquals(1, upright!!.points.map { it.x }.distinct().size)
        val slanted = snap(stroke(0.2 to 0.5, 0.6 to 0.8, noise = 0.004))
        assertEquals(0.3f, slanted!!.points.last().visualY - slanted.points.first().visualY, 0.02f)
    }

    @Test
    fun arrowGetsALevelShaftAndAnEvenHead() {
        val shape = snap(
            stroke(0.2 to 0.5, 0.6 to 0.51, 0.53 to 0.46, 0.6 to 0.51, 0.53 to 0.56, noise = 0.002)
        )
        assertEquals(SharedPdfShapeKind.ARROW, shape?.kind)
        val (start, tip, barb, tipAgain, otherBarb) = shape!!.outline
        assertEquals(start.y, tip.y)
        assertEquals(tip, tipAgain)
        assertEquals(tip.y - barb.y, otherBarb.y - tip.y, 1e-5f)
    }

    @Test
    fun fourSidedShapes() {
        val rectangle = snap(stroke(0.2 to 0.4, 0.6 to 0.41, 0.61 to 0.6, 0.21 to 0.59, 0.2 to 0.41, noise = 0.004))
        assertEquals(SharedPdfShapeKind.RECTANGLE, rectangle?.kind)
        assertEquals(2, rectangle!!.outline.map { it.x }.distinct().size)
        assertEquals(2, rectangle.outline.map { it.y }.distinct().size)

        val square = snap(stroke(*ring(4, 48.0), noise = 0.004))
        assertEquals(SharedPdfShapeKind.SQUARE, square?.kind)
        val width = square!!.outline.maxOf { it.x } - square.outline.minOf { it.x }
        val height = square.outline.maxOf { it.visualY } - square.outline.minOf { it.visualY }
        assertEquals(width, height, 1e-4f)

        val diamond = snap(stroke(0.5 to 0.4, 0.62 to 0.6, 0.5 to 0.8, 0.38 to 0.6, 0.5 to 0.4, noise = 0.004))
        assertEquals(SharedPdfShapeKind.DIAMOND, diamond?.kind)
        val corners = diamond!!.outline
        assertTrue(corners[0].x == corners[2].x && corners[1].y == corners[3].y || corners[0].y == corners[2].y && corners[1].x == corners[3].x)
    }

    @Test
    fun rectangleStartedMidSideWithAnOverlapStillSnaps() {
        val shape = snap(
            stroke(0.4 to 0.4, 0.6 to 0.4, 0.6 to 0.6, 0.2 to 0.6, 0.2 to 0.4, 0.45 to 0.405, noise = 0.003)
        )
        assertEquals(SharedPdfShapeKind.RECTANGLE, shape?.kind)
    }

    @Test
    fun triangleKeepsItsCornersAndLevelsItsBase() {
        val shape = snap(stroke(0.45 to 0.3, 0.7 to 0.6, 0.2 to 0.58, 0.45 to 0.3, noise = 0.004))
        assertEquals(SharedPdfShapeKind.TRIANGLE, shape?.kind)
        assertEquals(2, shape!!.outline.map { it.y }.distinct().size)
    }

    @Test
    fun pentagonHexagonAndStar() {
        val pentagon = snap(stroke(*ring(5, -87.0), noise = 0.003))
        assertEquals(SharedPdfShapeKind.PENTAGON, pentagon?.kind)
        // Point up, base level.
        val base = pentagon!!.outline.distinct().sortedBy { it.y }.takeLast(2)
        assertEquals(base[0].y, base[1].y, 1e-5f)
        val hexagon = snap(stroke(*ring(6, 3.0), noise = 0.003))
        assertEquals(SharedPdfShapeKind.HEXAGON, hexagon?.kind)
        // The usual one-stroke star, whose lines cross, becomes a plain outline.
        val star = snap(stroke(*ring(5, -90.0, step = 2), noise = 0.003))
        assertEquals(SharedPdfShapeKind.STAR, star?.kind)
        assertEquals(11, star!!.outline.size)
    }

    @Test
    fun strokesThatAreNotShapesAreLeftAloneEvenWhenHeld() {
        assertNull(snap(arc(0.015)), "letter-sized o")
        assertNull(snap(stroke(0.3 to 0.3, 0.45 to 0.3, 0.35 to 0.6)), "7")
        assertNull(snap(stroke(0.3 to 0.4, 0.4 to 0.3, 0.4 to 0.6)), "1 with a flag")
        assertNull(snap(arc(0.1, startDegrees = 40.0, sweepDegrees = 230.0)), "c")
        assertNull(snap(stroke(0.2 to 0.3, 0.3 to 0.5, 0.4 to 0.3, 0.5 to 0.5, 0.6 to 0.3)), "w")
        assertNull(snap((0..90).map { pt(0.5 + 0.06 * sin(it * PI / 22.5), 0.6 + 0.12 * cos(it * PI / 45), it) }), "8")
        assertNull(snap(emptyList()))
        assertNull(snap(listOf(pt(0.5, 0.5))))
        assertNull(snap(List(5) { pt(0.5, 0.5, it) }))
    }

    @Test
    fun handwritingIsNeverConvertedWithoutTheHold() {
        val letters = listOf(
            arc(0.1), // o / 0
            stroke(0.3 to 0.3, 0.3 to 0.6), // l / 1
            stroke(0.3 to 0.3, 0.45 to 0.3, 0.35 to 0.6), // 7
        )
        letters.forEach { points ->
            val lifted = points.last().timestamp
            val hold = SharedPdfPenHold(100f, 100f, lifted)
            assertNull(snapSharedPdfHeldShape(points, hold, lifted, aspect))
            assertNull(snapSharedPdfHeldShape(points, hold, lifted + SHARED_PDF_SHAPE_HOLD_MILLIS - 1, aspect))
        }
        val held = SharedPdfPenHold(100f, 100f, 2_000L)
        assertNotNull(snapSharedPdfHeldShape(letters[0], held, 2_000L + SHARED_PDF_SHAPE_HOLD_MILLIS, aspect))
    }

    @Test
    fun holdToleratesJitterAndRestartsWhenMovementResumes() {
        val density = 2f
        val allowed = SHARED_PDF_PEN_HOLD_JITTER_DP * density
        val start = SharedPdfPenHold(100f, 100f, 1_000L)
        val jittered = start.moved(100f + allowed * 0.9f, 100f, 1_300L, density)
        assertEquals(start, jittered)
        assertEquals(SHARED_PDF_SHAPE_HOLD_MILLIS - 300L, jittered.remainingMillis(1_300L))
        assertFalse(jittered.isHeld(1_000L + SHARED_PDF_SHAPE_HOLD_MILLIS - 1))
        assertTrue(jittered.isHeld(1_000L + SHARED_PDF_SHAPE_HOLD_MILLIS))

        val resumed = jittered.moved(100f + allowed * 1.5f, 100f, 1_400L, density)
        assertFalse(resumed.isHeld(1_000L + SHARED_PDF_SHAPE_HOLD_MILLIS))
        assertTrue(resumed.isHeld(1_400L + SHARED_PDF_SHAPE_HOLD_MILLIS))

        // Slow drift adds up: it is measured from where the hold began.
        val drifted = (1..5).fold(start) { hold, step ->
            hold.moved(100f + allowed * 0.4f * step, 100f, 1_000L + step, density)
        }
        assertTrue(drifted.sinceMillis > start.sinceMillis)
    }

    @Test
    fun resizingACircleKeepsItsCenterAndRoundness() {
        val shape = snap(arc(0.1))!!
        val grab = pt(0.6, 0.6)
        val bigger = shape.resized(grab, pt(0.7, 0.6))
        assertCircle(bigger, 0.2f)
        assertEquals(shape.anchor, bigger.anchor)
        assertEquals(shape.outline, shape.resized(grab, grab).outline)
        // Dragging far past the page stops at the edge without squashing.
        val huge = shape.resized(grab, pt(1.0, 1.4))
        assertCircle(huge, 0.5f)
        assertTrue(huge.points.all { it.x in 0f..1f && it.y in 0f..1f })
    }

    @Test
    fun resizingALineSwingsItAroundItsStart() {
        val shape = snap(stroke(0.2 to 0.5, 0.6 to 0.5))!!
        val end = shape.points.last()
        val swung = shape.resized(end, pt(0.2, 0.9))
        assertEquals(shape.anchor, swung.anchor)
        assertEquals(0.2f, swung.points.last().x, 1e-3f)
        assertEquals(0.9f, swung.points.last().visualY, 1e-3f)
        // Close to level settles on level, as it does on the first snap.
        val nearlyLevel = shape.resized(end, pt(0.7, 0.52))
        assertEquals(nearlyLevel.points.first().y, nearlyLevel.points.last().y, 1e-5f)
    }

    @Test
    fun snappedStrokeHasAnEvenWidthAndSharpCorners() {
        val circle = snap(arc(0.15))!!.points
        val square = snap(stroke(*ring(4, 45.0)))!!.points
        for (points in listOf(circle, square, snap(stroke(0.2 to 0.4, 0.6 to 0.7))!!.points)) {
            val (left, right) = SharedPdfInkRenderer.calculateFountainPenEdges(points, 10f, 1000f, 1000f / aspect)
            val widths = left.zip(right) { a, b -> (a - b).getDistance() }
            assertTrue(widths.min() > 9.5f && widths.max() < 10.5f, "${widths.min()}..${widths.max()}")
        }
        val edges = (square.minOf { it.x } * 1000f - 1f)..(square.maxOf { it.x } * 1000f + 1f)
        val curve = buildPdfInkCubicSegments(square, 1000f, 1000f / aspect)
        assertTrue(curve.all { it.control1.x in edges && it.control2.x in edges })
    }

    @Test
    fun snappedShapeNearThePageEdgeStaysOnThePageUndistorted() {
        val nearEdge = arc(0.1).map { it.copy(x = it.x - 0.402f) }.map { it.copy(x = it.x.coerceAtLeast(0f)) }
        val shape = snap(nearEdge)
        assertCircle(shape, 0.1f)
        assertTrue(shape!!.points.all { it.x in 0f..1f })
    }

    @Test
    fun oneUndoGivesBackTheHandDrawnStroke() {
        val drawn = SharedPdfAnnotation(
            id = "stroke", pageIndex = 0, kind = PdfAnnotationKind.INK, points = arc(0.15, wobble = 0.04),
            colorArgb = 0xFF000000.toInt(), strokeWidth = 0.008f,
        )
        val snapped = drawn.copy(points = snap(drawn.points)!!.points)
        val committed = SharedPdfReaderState()
            .reduce(SharedPdfReaderAction.AnnotationAdded(drawn))
            .reduce(SharedPdfReaderAction.SelectionTransformCommitted(listOf(drawn), listOf(snapped)))
        assertEquals(listOf(snapped), committed.annotations)
        val undone = committed.reduce(SharedPdfReaderAction.UndoAnnotationEdit)
        assertEquals(listOf(drawn), undone.annotations)
        assertEquals(listOf(snapped), undone.reduce(SharedPdfReaderAction.RedoAnnotationEdit).annotations)
    }

    /** Guards the tuned numbers on strokes that were not used to choose them. */
    @Test
    fun staysReliableOnGeneratedStrokes() {
        val samples = SharedPdfShapeSamples(seed = 77)
        val shapes = samples.shapes(perKind = 60).score { it.play() }
        assertTrue(shapes.right >= shapes.total * 0.93, shapes.toString())
        assertTrue(shapes.wrong <= shapes.total * 0.01, shapes.toString())
        assertTrue(shapes.fitError < 0.025, shapes.toString())
        val written = samples.handwriting(1_000).score { it.play() }
        assertTrue(written.wrong <= 4, "handwriting snapped: $written")
        val held = samples.heldHandwriting(1_000).score { it.play() }
        assertTrue(held.wrong <= 5, "held handwriting snapped: $held")
    }
}
