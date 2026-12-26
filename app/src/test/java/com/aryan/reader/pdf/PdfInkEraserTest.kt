package com.aryan.reader.pdf

import androidx.compose.ui.graphics.Color
import com.aryan.reader.pdf.data.AnnotationSerializer
import com.aryan.reader.pdf.data.PdfAnnotation
import com.aryan.reader.shared.pdf.SharedPdfEraserMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class PdfInkEraserTest {

    private fun line(id: String, y: Float, type: InkType = InkType.PEN, page: Int = 0) = PdfAnnotation(
        type = AnnotationType.INK, inkType = type, pageIndex = page,
        points = List(41) { PdfPoint((10 + it * 2) / 100f, y, 1_000L + it * 8) },
        color = Color.Black, strokeWidth = 0.008f, id = id,
    )

    private val under = line("under", 0.5f, InkType.HIGHLIGHTER)
    private val pen = line("pen", 0.5f)
    private val over = line("over", 0.5f, InkType.PENCIL)
    private val far = line("far", 0.8f)
    private val page = mapOf(0 to listOf(under, pen, over, far))
    private val eraser = PdfInkEraser()

    private fun Map<Int, List<PdfAnnotation>>.rub(
        x: Float, y: Float = 0.5f, page: Int = 0, mode: SharedPdfEraserMode = SharedPdfEraserMode.PART,
    ) = eraser.erase(this, page, PdfPoint(x, y), radius = 0.02f, pageAspectRatio = 1f, mode = mode)

    @Test
    fun `part of a stroke leaves two new strokes in its place and undo is one step`() {
        eraser.start()
        // Several samples, each cutting pieces of pieces.
        val erased = page.rub(0.40f).rub(0.42f).rub(0.44f).rub(0.70f, 0.3f).rub(0.70f, 0.5f)
        val erasure = requireNotNull(eraser.finish(erased))

        assertEquals(listOf(under, pen, over), erasure.removed.getValue(0))
        assertEquals(3 * 3 + 1, erased.getValue(0).size)
        assertSame(far, erased.getValue(0).last())
        assertEquals(List(3) { InkType.HIGHLIGHTER } + List(3) { InkType.PEN } + List(3) { InkType.PENCIL }, erased.getValue(0).dropLast(1).map { it.inkType })
        assertEquals(erased.getValue(0).dropLast(1), erasure.pieces.getValue(0))
        val ids = erased.getValue(0).map { it.id }
        assertEquals("every piece is a new annotation", ids.size, ids.toSet().size)
        assertTrue(ids.none { it in setOf("under", "pen", "over") })

        assertEquals(page, erasure.undo(erased))
        assertEquals(erased, erasure.redo(erasure.undo(erased)))
        assertFalseErasing()
    }

    private fun assertFalseErasing() = assertNull(eraser.finish(page))

    @Test
    fun `undo keeps strokes that arrived in the meantime`() {
        eraser.start()
        val erased = page.rub(0.4f)
        val erasure = requireNotNull(eraser.finish(erased))
        val synced = line("synced", 0.2f)
        assertEquals(page.getValue(0) + synced, erasure.undo(mapOf(0 to erased.getValue(0) + synced)).getValue(0))
    }

    @Test
    fun `sync sees the removed strokes as deleted and the pieces as new`() {
        eraser.start()
        val erased = page.rub(0.4f)
        val erasure = requireNotNull(eraser.finish(erased))
        assertEquals(erasure.removed.getValue(0), removedPdfAnnotations(page, erased))
        assertEquals(erasure.pieces.getValue(0), removedPdfAnnotations(erased, erasure.undo(erased)))
        val reloaded = AnnotationSerializer.fromJson(AnnotationSerializer.toJson(erased))
        assertEquals(erased.getValue(0).map { it.id }, reloaded.getValue(0).map { it.id })
        assertEquals(erased.getValue(0).map { it.points }, reloaded.getValue(0).map { it.points })
    }

    @Test
    fun `whole stroke mode removes everything it touches`() {
        eraser.start()
        val erased = page.rub(0.4f, mode = SharedPdfEraserMode.STROKE)
        assertEquals(listOf(far), erased.getValue(0))
        assertTrue(requireNotNull(eraser.finish(erased)).pieces.isEmpty())
    }

    @Test
    fun `tape comes off as a whole`() {
        eraser.start()
        assertEquals(listOf(far), mapOf(0 to listOf(line("tape-1", 0.5f), far)).rub(0.4f).getValue(0))
    }

    @Test
    fun `highlighter mode never touches ink`() {
        eraser.start()
        val erased = page.rub(0.4f, mode = SharedPdfEraserMode.HIGHLIGHTER).getValue(0)
        assertEquals(listOf(InkType.HIGHLIGHTER, InkType.HIGHLIGHTER, InkType.PEN, InkType.PENCIL, InkType.PEN), erased.map { it.inkType })
        assertSame(pen, erased[2])
    }

    @Test
    fun `a miss changes nothing at all`() {
        eraser.start()
        assertSame(page, page.rub(0.4f, 0.65f))
        assertNull(eraser.finish(page))
    }

    @Test
    fun `moving to the next page does not draw a line across it`() {
        val two = mapOf(0 to listOf(pen), 1 to listOf(line("next", 0.5f, page = 1)))
        eraser.start()
        val erased = two.rub(0.2f, 0.99f).rub(0.6f, 0.01f, page = 1)
        assertSame(two, erased)
    }

    @Test
    fun `a resting hand that erased is undone completely`() {
        eraser.start()
        val erased = page.rub(0.4f).rub(0.6f)
        assertEquals(page, eraser.cancel(erased))
        assertNull(eraser.finish(page))
    }

    @Test
    fun `the step follows its page when pages are inserted before it`() {
        eraser.start()
        val erasure = requireNotNull(eraser.finish(page.rub(0.4f)))
        fun moved(all: Map<Int, List<PdfAnnotation>>) =
            all.map { (index, list) -> index + 1 to list.map { it.copy(pageIndex = index + 1) } }.toMap()
        val remapped = requireNotNull(erasure.remapped(mapOf(0 to 1), ::moved))
        assertNotNull(remapped.removed[1])
        assertEquals(moved(page), remapped.undo(moved(erasure.redo(page))))
    }
}
