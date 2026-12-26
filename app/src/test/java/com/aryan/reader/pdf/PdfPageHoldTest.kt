package com.aryan.reader.pdf

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PdfPageHoldTest {

    private val policy = PdfPenInputPolicy().apply { isPageHeld = true }

    private fun touch(id: Long, x: Float, y: Float = 0f, pressed: Boolean = true) =
        PdfInputPointer(id, PdfInputPointerKind.TOUCH, pressed, x, y)

    private fun pen(id: Long, pressed: Boolean = true) =
        PdfInputPointer(id, PdfInputPointerKind.PEN, pressed)

    private fun send(uptimeMillis: Long, vararg pointers: PdfInputPointer): Int {
        policy.onPointerEvent(pointers.toList(), uptimeMillis, isInkMode = false)
        return policy.onHeldPageEvent(
            pointers = pointers.toList(),
            uptimeMillis = uptimeMillis,
            touchSlopPx = 10f,
            swipeDistancePx = 50f,
            doubleTapTimeoutMillis = 300L,
        )
    }

    @Test
    fun `pages are not held by default`() {
        assertFalse(PdfPenInputPolicy().isPageHeld)

        policy.isPageHeld = false
        send(0L, touch(1, 0f))
        assertEquals(0, send(10L, touch(1, 500f)))
        assertFalse(policy.isTouchBlocked(1))
    }

    @Test
    fun `a one finger drag never reaches the page`() {
        send(0L, touch(1, 0f))
        assertEquals(0, send(10L, touch(1, 200f)))
        assertTrue(policy.isTouchBlocked(1))

        assertEquals(0, send(20L, touch(1, 0f)))
        assertTrue("Going back does not turn it into a tap", policy.isTouchBlocked(1))
        send(30L, touch(1, 0f, pressed = false))
        assertTrue(policy.isTouchBlocked(1))
    }

    @Test
    fun `a single tap still works`() {
        send(0L, touch(1, 0f))
        send(10L, touch(1, 5f))
        send(20L, touch(1, 5f, pressed = false))

        assertFalse(policy.isTouchBlocked(1))
    }

    @Test
    fun `a second tap cannot start a double tap zoom`() {
        send(0L, touch(1, 0f))
        send(20L, touch(1, 0f, pressed = false))

        send(200L, touch(2, 0f))
        assertTrue(policy.isTouchBlocked(2))
        send(220L, touch(2, 0f, pressed = false))

        send(1_000L, touch(3, 0f))
        assertFalse(policy.isTouchBlocked(3))
    }

    @Test
    fun `a two finger horizontal swipe turns one page`() {
        send(0L, touch(1, 300f))
        send(5L, touch(1, 300f), touch(2, 400f))
        assertTrue("Two fingers never pinch or pan", policy.isTouchBlocked(1))

        assertEquals(0, send(10L, touch(1, 270f), touch(2, 370f)))
        assertEquals(1, send(20L, touch(1, 240f), touch(2, 340f)))
        assertEquals("One swipe turns one page", 0, send(30L, touch(1, 100f), touch(2, 200f)))
    }

    @Test
    fun `swiping right goes back`() {
        send(0L, touch(1, 0f), touch(2, 100f))

        assertEquals(-1, send(10L, touch(1, 80f), touch(2, 180f)))
    }

    @Test
    fun `pinching and vertical two finger drags do not turn the page`() {
        send(0L, touch(1, 100f), touch(2, 200f))
        assertEquals(0, send(10L, touch(1, 0f), touch(2, 201f)))
        send(20L, touch(1, 0f, pressed = false), touch(2, 201f, pressed = false))

        send(1_000L, touch(3, 0f, 0f), touch(4, 100f, 0f))
        assertEquals(0, send(1_010L, touch(3, 60f, 100f), touch(4, 160f, 100f)))
    }

    @Test
    fun `three fingers do not turn the page`() {
        send(0L, touch(1, 0f), touch(2, 100f), touch(3, 200f))

        assertEquals(0, send(10L, touch(1, 80f), touch(2, 180f), touch(3, 280f)))
        // Lifting one of them does not leave a two-finger swipe behind.
        assertEquals(0, send(20L, touch(1, 160f), touch(2, 260f), touch(3, 280f, pressed = false)))
        assertEquals(0, send(30L, touch(1, 240f), touch(2, 340f)))
    }

    @Test
    fun `the pen keeps two touches from turning the page and writes normally`() {
        send(0L, pen(9))
        assertTrue(policy.mayStartStroke(9, PdfInputPointerKind.PEN, isStylusOnlyMode = false))
        assertFalse(policy.isTouchBlocked(9))

        send(10L, pen(9), touch(1, 0f), touch(2, 100f))
        assertEquals(0, send(20L, pen(9), touch(1, 80f), touch(2, 180f)))
        assertTrue(policy.isTouchBlocked(1))
    }

    @Test
    fun `a pen that lands during a two finger swipe ends it`() {
        send(0L, touch(1, 0f), touch(2, 100f))
        send(10L, touch(1, 30f), touch(2, 130f), pen(9))

        assertEquals(0, send(20L, touch(1, 80f), touch(2, 180f)))
    }

    @Test
    fun `a drawing finger keeps drawing on a held page`() {
        send(0L, touch(1, 0f))
        policy.onStrokeStarted(1, PdfInputPointerKind.TOUCH)

        send(10L, touch(1, 200f))

        assertFalse(policy.isTouchBlocked(1))
        assertTrue(policy.mayContinueTouchStroke(1))
    }

    @Test
    fun `releasing the page mid gesture frees the next one`() {
        send(0L, touch(1, 0f))
        send(10L, touch(1, 100f))
        policy.isPageHeld = false
        send(20L, touch(1, 100f, pressed = false))

        send(30L, touch(2, 0f))
        assertFalse(policy.isTouchBlocked(2))
    }
}
