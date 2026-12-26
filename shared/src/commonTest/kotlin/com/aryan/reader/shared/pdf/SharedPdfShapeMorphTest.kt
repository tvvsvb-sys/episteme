package com.aryan.reader.shared.pdf

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SharedPdfShapeMorphTest {
    private val aspect = 0.7f

    /** A rough circle drawn the other way round and started at the bottom, unlike the exact one. */
    private val drawn = List(120) { i ->
        val a = PI / 2 - i * 2 * PI / 119
        val r = 0.12 + 0.004 * sin(3 * a)
        PdfPagePoint((0.5 + r * cos(a)).toFloat(), ((0.5 + r * sin(a)) * aspect).toFloat(), 1_000L + i * 6, 0.3f + 0.001f * i)
    }
    private val shape = recognizeSharedPdfShape(drawn, aspect)!!
    private val morph = SharedPdfShapeMorph(drawn, shape)

    private fun farthest(a: List<PdfPagePoint>, b: List<PdfPagePoint>) =
        a.maxOf { p -> b.zipWithNext { s, e ->
            distanceToSegment(ShapePoint(p.x, p.y / aspect), ShapePoint(s.x, s.y / aspect), ShapePoint(e.x, e.y / aspect))
        }.min() }

    @Test
    fun startsAsTheDrawingAndEndsAsTheExactShape() {
        assertEquals(SharedPdfShapeKind.CIRCLE, shape.kind)
        assertTrue(farthest(drawn, morph.at(shape, 0f)) < 0.0005f)
        assertEquals(shape.points, morph.at(shape, 1f))
        assertTrue(farthest(morph.at(shape, 0.999f), shape.points) < 0.0005f)
    }

    @Test
    fun noPointTakesADetourOnTheWay() {
        val before = morph.at(shape, 0f)
        val after = morph.at(shape, 0.999f)
        val longest = before.zip(after) { a, b -> pdfVisualDistance(a, b, aspect) }.max()
        // Turned or walked the wrong way round, points would cross the circle (0.24 wide).
        assertTrue(longest < 0.03f, "$longest")
    }

    @Test
    fun widthNeverJumps() {
        fun area(progress: Float): Double {
            var sum = 0.0
            sharedPdfPenContours(PdfInkTool.FOUNTAIN_PEN, morph.at(shape, progress), SharedPdfPagePointReader, 0.008f, 1f / aspect) { c ->
                for (k in 0 until c.contourCount) for (i in c.start(k) until c.end(k)) {
                    val j = if (i + 1 < c.end(k)) i + 1 else c.start(k)
                    sum += c.xy[i * 2].toDouble() * c.xy[j * 2 + 1] - c.xy[j * 2].toDouble() * c.xy[i * 2 + 1]
                }
            }
            return kotlin.math.abs(sum)
        }
        // Up to the last frame, which also closes the tapered joint.
        val steps = (0..9).map { area(it / 10f) }
        steps.zipWithNext { a, b -> assertTrue(kotlin.math.abs(a - b) / a < 0.08, "$steps") }
    }

    @Test
    fun aClosedShapeHasNoThinSpotAtItsJoint() {
        assertEquals(shape.points[0], shape.points[1])
        assertTrue(shape.points.drop(1).dropLast(1).zipWithNext().all { (a, b) -> a.x != b.x || a.y != b.y })
    }
}
