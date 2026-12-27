package com.aryan.reader.pdf.writing

import androidx.compose.ui.geometry.Offset
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ThreeFingerTapTest {
    private val tap = ThreeFingerTap()
    private fun send(time: Long, vararg pressed: Boolean, moved: Float = 0f) =
        tap.onEvent(pressed.mapIndexed { i, p -> TapTouch(i.toLong(), Offset(i * 100f + moved, 0f), p) }, time, slop = 16f)

    @Test
    fun `three fingers that touch and lift undo once`() {
        assertFalse(send(0, true))
        assertFalse(send(20, true, true, true))
        assertFalse(send(120, true, false, true))
        assertTrue(send(140, false, false, false))
        assertFalse(send(160, false))
    }

    @Test
    fun `two or four fingers do nothing`() {
        send(0, true, true)
        assertFalse(send(100, false, false))
        send(200, true, true, true, true)
        assertFalse(send(300, false, false, false, false))
    }

    @Test
    fun `resting or moving fingers do nothing`() {
        send(0, true, true, true)
        assertFalse(send(900, false, false, false))
        send(1000, true, true, true)
        send(1050, true, true, true, moved = 40f)
        assertFalse(send(1100, false, false, false, moved = 40f))
    }
}
