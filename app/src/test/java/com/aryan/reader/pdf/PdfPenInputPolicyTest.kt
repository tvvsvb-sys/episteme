package com.aryan.reader.pdf

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PdfPenInputPolicyTest {

    private val policy = PdfPenInputPolicy()

    private fun touch(id: Long, pressed: Boolean = true) =
        PdfInputPointer(id, PdfInputPointerKind.TOUCH, pressed)

    private fun pen(id: Long, pressed: Boolean = true) =
        PdfInputPointer(id, PdfInputPointerKind.PEN, pressed)

    private fun send(
        uptimeMillis: Long,
        vararg pointers: PdfInputPointer,
        isInkMode: Boolean = true,
    ): PdfTouchTakeover = policy.onPointerEvent(pointers.toList(), uptimeMillis, isInkMode)

    private fun mayTouchDraw(id: Long, isStylusOnlyMode: Boolean = false) =
        policy.mayStartStroke(id, PdfInputPointerKind.TOUCH, isStylusOnlyMode)

    private fun mayPenDraw(id: Long) =
        policy.mayStartStroke(id, PdfInputPointerKind.PEN, isStylusOnlyMode = false)

    @Test
    fun `a finger draws while no pen has been seen`() {
        send(0L, touch(1))

        assertTrue(mayTouchDraw(1))
        assertFalse(policy.isTouchRejected(1))
        assertFalse(policy.fingersNavigate(isStylusOnlyMode = false))
    }

    @Test
    fun `stylus only setting keeps fingers from drawing`() {
        send(0L, touch(1))

        assertFalse(mayTouchDraw(1, isStylusOnlyMode = true))
        assertTrue(policy.fingersNavigate(isStylusOnlyMode = true))
    }

    @Test
    fun `a second finger ends finger drawing without rejecting the gesture`() {
        send(0L, touch(1))
        policy.onStrokeStarted(1, PdfInputPointerKind.TOUCH)
        assertTrue(policy.mayContinueTouchStroke(1))

        assertEquals(PdfTouchTakeover.NONE, send(10L, touch(1), touch(2)))

        assertFalse(policy.mayContinueTouchStroke(1))
        assertTrue(policy.ownsStroke(1))
        assertFalse(mayTouchDraw(2))
        assertFalse(policy.isTouchRejected(1))
        assertFalse(policy.isTouchRejected(2))
    }

    @Test
    fun `a palm landing during a pen stroke is rejected and leaves the stroke alone`() {
        send(0L, pen(1))
        policy.onStrokeStarted(1, PdfInputPointerKind.PEN)

        assertEquals(PdfTouchTakeover.NONE, send(10L, pen(1), touch(2)))
        assertTrue(policy.isTouchRejected(2))
        assertEquals(PdfTouchTakeover.NONE, send(20L, pen(1), touch(2, pressed = false)))

        assertTrue(policy.ownsStroke(1))
    }

    @Test
    fun `a pen landing after the palm takes over and discards the palm ink`() {
        send(0L, touch(1))
        policy.onStrokeStarted(1, PdfInputPointerKind.TOUCH)

        assertEquals(PdfTouchTakeover.STROKE, send(50L, touch(1), pen(2)))

        assertFalse(policy.ownsStroke(1))
        assertFalse(policy.mayContinueTouchStroke(1))
        assertTrue(policy.isTouchRejected(1))
        assertTrue(mayPenDraw(2))
        policy.onStrokeStarted(2, PdfInputPointerKind.PEN)
        assertEquals("Reported only once", PdfTouchTakeover.NONE, send(60L, touch(1), pen(2)))
        assertTrue(policy.ownsStroke(2))
    }

    @Test
    fun `a pen event that does not carry the palm still rejects it`() {
        // Two-page view: the palm is on the other page, or the platform reports the pen alone.
        send(0L, touch(1))

        assertEquals(PdfTouchTakeover.GESTURE, send(10L, pen(2)))
        assertEquals(PdfTouchTakeover.NONE, send(20L, pen(2)))

        assertTrue(policy.isTouchRejected(1))
    }

    @Test
    fun `an abandoned stroke cannot release the stroke that replaced it`() {
        send(0L, touch(1))
        policy.onStrokeStarted(1, PdfInputPointerKind.TOUCH)
        send(10L, touch(1), pen(2))
        policy.onStrokeStarted(2, PdfInputPointerKind.PEN)

        policy.onStrokeFinished(1)

        assertTrue(policy.ownsStroke(2))
    }

    @Test
    fun `touches are rejected for the grace period after the pen was last near`() {
        send(0L, pen(1))
        send(100L, pen(1, pressed = false))

        send(100L + PDF_PEN_TOUCH_REJECTION_GRACE_MS, touch(2))
        assertTrue(policy.isTouchRejected(2))
        send(100L + PDF_PEN_TOUCH_REJECTION_GRACE_MS, touch(2, pressed = false))

        send(101L + PDF_PEN_TOUCH_REJECTION_GRACE_MS, touch(3))
        assertFalse(policy.isTouchRejected(3))
    }

    @Test
    fun `a rejected palm stays rejected until it lifts`() {
        send(0L, pen(1))
        send(10L, pen(1), touch(2))
        send(20L, pen(1, pressed = false), touch(2))

        send(60_000L, touch(2))
        assertTrue(policy.isTouchRejected(2))

        send(60_010L, touch(2, pressed = false))
        assertTrue("The lift itself must not become a tap", policy.isTouchRejected(2))

        send(60_020L, touch(3))
        assertFalse(policy.isTouchRejected(3))
    }

    @Test
    fun `a hovering pen rejects touches in ink mode`() {
        send(0L, pen(1, pressed = false))
        send(20L, touch(2))

        assertTrue(policy.isTouchRejected(2))
    }

    @Test
    fun `a pen about to write while reading rejects the palm too`() {
        send(0L, pen(1, pressed = false), isInkMode = false)
        send(20L, touch(2), isInkMode = false)

        assertTrue(policy.isTouchRejected(2))
        assertFalse("Hovering is not writing yet", policy.fingersNavigate(isStylusOnlyMode = false))
    }

    @Test
    fun `a pen that wrote while reading counts as a pen user`() {
        send(0L, pen(1), isInkMode = false)

        assertTrue(policy.fingersNavigate(isStylusOnlyMode = false))
    }

    @Test
    fun `while reading the pen writes with the last drawing tool`() {
        fun readingTool(selected: InkType) =
            pdfPenInkTool(isEditMode = false, selectedTool = selected, lastPenTool = InkType.PENCIL)

        assertEquals(InkType.HIGHLIGHTER, readingTool(InkType.HIGHLIGHTER))
        assertEquals(InkType.FOUNTAIN_PEN, readingTool(InkType.FOUNTAIN_PEN))
        for (notDrawing in listOf(InkType.TEXT, InkType.SELECT, InkType.ERASER)) {
            assertEquals(InkType.PENCIL, readingTool(notDrawing))
        }
    }

    @Test
    fun `while annotating the pen uses the selected tool`() {
        for (tool in InkType.entries) {
            assertEquals(tool, pdfPenInkTool(isEditMode = true, selectedTool = tool, lastPenTool = InkType.PEN))
        }
    }

    @Test
    fun `finger writing the reader chose stays on after the pen was used`() {
        policy.isFingerWritingChosen = true
        send(0L, pen(1, pressed = false))
        send(10_000L, touch(2))

        assertTrue(mayTouchDraw(2))
        assertFalse(policy.fingersNavigate(isStylusOnlyMode = false))
    }

    @Test
    fun `once a pen was seen fingers navigate instead of drawing`() {
        send(0L, pen(1, pressed = false))
        send(10_000L, touch(2))

        assertFalse(policy.isTouchRejected(2))
        assertFalse(mayTouchDraw(2))
        assertTrue(policy.fingersNavigate(isStylusOnlyMode = false))
    }

    @Test
    fun `losing the pointer stream frees touches but not the pen that owns a stroke`() {
        send(0L, pen(1), touch(2))
        policy.onStrokeStarted(1, PdfInputPointerKind.PEN)

        policy.onPointersLost()

        assertFalse(policy.isTouchRejected(2))
        assertTrue(policy.ownsStroke(1))
        send(10_000L, touch(3))
        assertFalse(policy.isTouchRejected(3))
    }

    @Test
    fun `a touch only event does not lift the pen`() {
        send(0L, pen(1))

        send(10L, touch(2))

        assertTrue(policy.isPenPressed(1))
        assertTrue(policy.isTouchRejected(2))
    }

    @Test
    fun `a pen reported under a new id replaces the old one`() {
        // Compose can renumber the pen when touch and pen events alternate between devices.
        send(0L, pen(1))
        send(10L, pen(3))
        assertFalse(policy.isPenPressed(1))
        assertTrue(policy.isPenPressed(3))

        send(20L, pen(4, pressed = false))
        assertFalse(policy.isPenPressed(3))
        send(10_000L, touch(5))
        assertFalse(policy.isTouchRejected(5))
    }

    @Test
    fun `grace period is short`() {
        assertEquals(500L, PDF_PEN_TOUCH_REJECTION_GRACE_MS)
    }
}
