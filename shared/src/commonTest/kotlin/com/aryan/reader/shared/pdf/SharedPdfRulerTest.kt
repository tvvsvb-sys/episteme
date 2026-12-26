package com.aryan.reader.shared.pdf

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SharedPdfRulerTest {

    private val aspect = 0.5f
    private val level = SharedPdfRuler(centerX = 0.5f, centerY = 0.5f, angleDegrees = 0f, width = 0.1f)

    /** Signed on-screen distance from the ruler's centre line, in page widths. */
    private fun offset(ruler: SharedPdfRuler, point: PdfPagePoint): Float {
        val radians = ruler.angleDegrees * PI.toFloat() / 180f
        val dx = point.x - ruler.centerX
        val dy = (point.y - ruler.centerY) / aspect
        return -dx * sin(radians) + dy * cos(radians)
    }

    @Test
    fun nearPointLandsOnTheNearestEdge() {
        // Edges sit 0.05 page widths either side of the centre: 0.025 in y here.
        val above = snapToSharedPdfRuler(PdfPagePoint(0.3f, 0.47f, 7L), level, aspect)
        assertEquals(0.475f, above!!.point.y, 1e-5f)
        assertEquals(0.3f, above.point.x, 1e-5f)
        assertEquals(7L, above.point.timestamp)
        assertEquals(SharedPdfRulerEdge.ABOVE, above.edge)
        val below = snapToSharedPdfRuler(PdfPagePoint(0.3f, 0.53f), level, aspect)
        assertEquals(0.525f, below!!.point.y, 1e-5f)
        assertNull(snapToSharedPdfRuler(PdfPagePoint(0.3f, 0.2f), level, aspect))
    }

    @Test
    fun angledEdgeIsStraightOnScreen() {
        val ruler = level.copy(angleDegrees = 45f)
        for (step in 0..10) {
            val along = step / 10f * 0.3f
            val wobble = 0.004f * (step % 3)
            // Follows the lower-left edge, 0.05 page widths from the centre line.
            val point = PdfPagePoint(0.4f + along - 0.035f - wobble, 0.5f + (along - 0.1f + 0.035f) * aspect)
            val snapped = snapToSharedPdfRuler(point, ruler, aspect)
            assertNotNull(snapped)
            assertEquals(0.05f, offset(ruler, snapped.point), 1e-4f)
        }
    }

    @Test
    fun lockedEdgeStopsAStrokeJumpingAcrossTheRuler() {
        val first = snapToSharedPdfRuler(PdfPagePoint(0.3f, 0.474f), level, aspect)!!
        // Drifts past the centre line, under the ruler's body.
        val drifted = PdfPagePoint(0.4f, 0.51f)
        assertEquals(first.point.y, snapToSharedPdfRuler(drifted, level, aspect, first.edge)!!.point.y, 1e-5f)
        // Leaving the ruler on the far side releases it.
        assertNull(snapToSharedPdfRuler(PdfPagePoint(0.4f, 0.6f), level, aspect, first.edge))
    }

    @Test
    fun snappedPointSlidesAlongTheEdgeToStayOnThePage() {
        val ruler = SharedPdfRuler(0.05f, 0.5f, 60f, 0.1f)
        val snapped = snapToSharedPdfRuler(PdfPagePoint(0f, 0.5f), ruler, aspect, SharedPdfRulerEdge.BELOW)
        assertNotNull(snapped)
        assertTrue(snapped.point.x in 0f..1f && snapped.point.y in 0f..1f)
        assertEquals(0.05f, abs(offset(ruler, snapped.point)), 1e-4f)
    }
}
