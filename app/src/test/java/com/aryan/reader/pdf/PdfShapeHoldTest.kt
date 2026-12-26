package com.aryan.reader.pdf

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import com.aryan.reader.pdf.data.PdfAnnotation
import com.aryan.reader.shared.pdf.SHARED_PDF_SHAPE_HOLD_MILLIS
import com.aryan.reader.shared.pdf.SharedPdfPenHold
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

class PdfShapeHoldTest {

    private val rested = SharedPdfPenHold(0f, 0f, 0L)

    private fun PdfDrawingState.drawRoughCircle(type: InkType = InkType.PEN, pressure: Float = 0.4f) {
        for (i in 0..90) {
            val a = i * 2 * PI / 90
            val r = 0.15 + 0.005 * sin(3 * a)
            val point = PdfPoint((0.5 + r * cos(a)).toFloat(), (0.5 + r * sin(a)).toFloat(), 1_000L + i * 6, pressure = pressure)
            if (i == 0) onDrawStart(2, point, type, Color.Black, 0.008f) else onDraw(point)
        }
    }

    private fun PdfAnnotation.radii() = points.map { kotlin.math.hypot(it.x - 0.5f, it.y - 0.5f) }

    @Test
    fun `resting turns the stroke into an exact shape and undo first gives back the drawing`() {
        val state = PdfDrawingState()
        state.drawRoughCircle()
        val drawn = requireNotNull(state.currentAnnotation).points.toList()

        val shape = requireNotNull(state.snapToShape(rested, 1f))
        state.settleShape(shape, 0.5f)
        // Lifted before it settled: the saved shape is still the exact one.
        val finished = requireNotNull(state.onDrawEnd())
        assertTrue(finished.radii().let { it.max() - it.min() } < 1e-3f)
        assertEquals(1, finished.points.map { it.pressure }.distinct().size)

        val history = pdfInkHistoryFor(finished, state.handDrawnStroke)
        val added = history[0] as HistoryAction.Add
        val changed = history[1] as HistoryAction.Transform
        assertEquals(drawn, added.annotation.points)
        assertEquals("one stroke for sync, not two", finished.id, added.annotation.id)
        assertEquals(listOf(added.annotation), restorePdfAnnotationsById(listOf(finished), changed.before))
        assertEquals(listOf(finished), restorePdfAnnotationsById(listOf(added.annotation), changed.after))
    }

    @Test
    fun `a stroke without a rest is one ordinary step`() {
        val state = PdfDrawingState()
        state.drawRoughCircle()
        val finished = requireNotNull(state.onDrawEnd())
        assertNull(state.handDrawnStroke)
        assertEquals(listOf(HistoryAction.Add(2, finished)), pdfInkHistoryFor(finished, state.handDrawnStroke))
    }

    @Test
    fun `moving on resizes from where the pen took hold`() {
        val state = PdfDrawingState()
        state.drawRoughCircle()
        val shape = requireNotNull(state.snapToShape(rested, 1f))
        state.settleShape(shape, 1f)
        val before = requireNotNull(state.currentAnnotation)
        state.resizeShape(PdfPoint(0.65f, 0.5f))
        assertEquals("taking hold moves nothing", before.points, requireNotNull(state.currentAnnotation).points)
        state.resizeShape(PdfPoint(0.8f, 0.5f))
        assertEquals(before.radii().average() * 2, requireNotNull(state.onDrawEnd()).radii().average(), 0.01)
    }

    @Test
    fun `ink stops growing once it is a shape and a cancel removes it`() {
        val state = PdfDrawingState()
        state.drawRoughCircle()
        assertNotNull(state.snapToShape(rested, 1f))
        val points = requireNotNull(state.currentAnnotation).points
        state.onDraw(PdfPoint(0.9f, 0.9f, 9_000L, pressure = 0.4f))
        assertEquals(points, requireNotNull(state.currentAnnotation).points)
        state.onDrawCancel()
        assertNull(state.onDrawEnd())
        assertNull(state.heldShape)
    }

    @Test
    fun `highlighters only become lines`() {
        val state = PdfDrawingState()
        state.drawRoughCircle(InkType.HIGHLIGHTER)
        assertNull(state.snapToShape(rested, 1f))
        state.onDrawCancel()
        state.onDrawStart(0, PdfPoint(0.1f, 0.2f, 1L), InkType.HIGHLIGHTER, Color.Yellow, 0.035f)
        repeat(40) { state.onDraw(PdfPoint(0.1f + it * 0.01f, 0.2f + (it % 3) * 0.001f, 10L + it * 8)) }
        assertNotNull(state.snapToShape(rested, 1f))
        assertEquals(1, requireNotNull(state.onDrawEnd()).points.map { it.y }.distinct().size)
    }

    @Test
    fun `the wait ends after the hold time and restarts when the pen moves on`() {
        val hold = PdfShapeHold(Offset(100f, 100f), 1_000L, density = 2f)
        assertEquals(SHARED_PDF_SHAPE_HOLD_MILLIS - 100L, hold.millisToRest(1_100L))
        // 4 dp of trembling keeps the rest, and events alone show how long it lasted.
        hold.onEvent(1_449L, Offset(108f, 100f))
        assertNotEquals(0L, hold.millisToRest(1_449L))
        hold.onEvent(1_450L, Offset(108f, 100f))
        assertEquals(0L, hold.millisToRest(1_450L))

        hold.onEvent(1_460L, Offset(120f, 100f))
        assertEquals(SHARED_PDF_SHAPE_HOLD_MILLIS, hold.millisToRest(1_460L))
        // Answered once, a rest that is no shape does not ask again until the pen moves on.
        hold.onEvent(2_000L, null)
        assertEquals(0L, hold.millisToRest(2_000L))
    }

    @Test
    fun `a busy main thread is not a resting pen`() {
        val hold = PdfShapeHold(Offset(100f, 100f), 1_000L, density = 2f)
        // Nothing arrived for a second: samples may still be queued, so wait for them first.
        assertTrue(requireNotNull(hold.millisToRest(2_000L)) > 0L)
    }

    @Test
    fun `a trembling pen does not resize the shape`() {
        val hold = PdfShapeHold(Offset(100f, 100f), 1_000L, density = 2f)
        assertFalse(hold.resizesShape(Offset(108f, 100f)))
        assertTrue(hold.resizesShape(Offset(112f, 100f)))
        assertTrue("from then on it follows closely", hold.resizesShape(Offset(101f, 100f)))
    }
}
