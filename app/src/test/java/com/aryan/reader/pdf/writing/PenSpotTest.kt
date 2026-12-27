package com.aryan.reader.pdf.writing

import androidx.compose.ui.geometry.Offset
import com.aryan.reader.pdf.view.zoomPillParts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PenSpotTest {
    private val phone = TraySpace(411f, 891f, top = 60f, bottom = 40f)

    @Test
    fun `the button goes to the nearest edge and stays on the screen`() {
        assertEquals(TrayEdge.LEFT, penSpotAt(Offset(20f, 400f), phone).side)
        assertEquals(TrayEdge.RIGHT, penSpotAt(Offset(400f, 400f), phone).side)
        assertEquals(TrayEdge.TOP, penSpotAt(Offset(200f, 70f), phone).side)
        assertEquals(TrayEdge.BOTTOM, penSpotAt(Offset(200f, 880f), phone).side)
        for (x in -50..460 step 30) for (y in -50..940 step 30) {
            val bounds = penButtonBounds(phone, TrayEdge.BOTTOM, penSpotAt(Offset(x.toFloat(), y.toFloat()), phone))
            assertTrue(bounds.left >= 0f && bounds.right <= 411f && bounds.top >= 60f && bounds.bottom <= 851f)
        }
    }

    @Test
    fun `its place is remembered`() {
        val spot = PenSpot(TrayEdge.RIGHT, 0.25f)
        assertEquals(spot, PenSpot.fromId(spot.toId()))
        listOf(null, "", "RIGHT", "MIDDLE:0.5", "LEFT:x").forEach { assertNull(PenSpot.fromId(it)) }
    }

    @Test
    fun `the pill shows no zoom while locked and nothing the top bar has`() {
        assertFalse(zoomPillParts(isLocked = true, percent = 250, isFullScreen = false, hasTopBar = false).percent)
        assertTrue(zoomPillParts(isLocked = true, percent = 250, isFullScreen = false, hasTopBar = true).isEmpty)
        val full = zoomPillParts(isLocked = true, percent = 100, isFullScreen = true, hasTopBar = false)
        assertTrue(full.lock && full.leave && !full.percent)
        assertTrue(zoomPillParts(isLocked = false, percent = 100, isFullScreen = false, hasTopBar = false).isEmpty)
    }
}
