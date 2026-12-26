package com.aryan.reader.pdf

import com.aryan.reader.pdf.sound.PenSoundTool
import com.aryan.reader.pdf.sound.PenStrokeTracker
import com.aryan.reader.pdf.sound.penSoundRoughness
import com.aryan.reader.pdf.sound.penSoundSpeed
import com.aryan.reader.pdf.sound.penSoundTool
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The UI-thread half of the pen sounds: pointer samples in, one speed value out. */
class PenSoundStrokeTrackerTest {

    private val msToNanos = 1_000_000L

    /** Draws a straight line at [pxPerSecond], one sample every 4 ms, ending at [toMs]. */
    private fun PenStrokeTracker.drawLine(pxPerSecond: Float, fromMs: Long, toMs: Long) {
        for (t in fromMs..toMs step 4) {
            move(pxPerSecond * (t - fromMs) / 1000f, 0f, t, t * msToNanos)
        }
    }

    @Test
    fun `every drawing tool has a sound and the non drawing tools have none`() {
        assertEquals(PenSoundTool.BALLPOINT, InkType.PEN.penSoundTool())
        assertEquals(PenSoundTool.PENCIL, InkType.PENCIL.penSoundTool())
        assertEquals(PenSoundTool.FOUNTAIN_PEN, InkType.FOUNTAIN_PEN.penSoundTool())
        assertEquals(PenSoundTool.FLAT_HIGHLIGHTER, InkType.HIGHLIGHTER.penSoundTool())
        assertEquals(PenSoundTool.ROUND_HIGHLIGHTER, InkType.HIGHLIGHTER_ROUND.penSoundTool())
        assertEquals(PenSoundTool.ERASER, InkType.ERASER.penSoundTool())
        assertNull(InkType.TEXT.penSoundTool())
        assertNull(InkType.SELECT.penSoundTool())
    }

    @Test
    fun `tools are found by design id and by the names of the pens being added`() {
        val byId = mapOf(
            "ball" to PenSoundTool.BALLPOINT, "gel" to PenSoundTool.GEL, "fountain" to PenSoundTool.FOUNTAIN_PEN,
            "calli" to PenSoundTool.CALLIGRAPHY, "brush" to PenSoundTool.BRUSH, "pencil" to PenSoundTool.PENCIL,
            "marker" to PenSoundTool.MARKER, "high" to PenSoundTool.FLAT_HIGHLIGHTER,
            "round" to PenSoundTool.ROUND_HIGHLIGHTER, "eraser" to PenSoundTool.ERASER,
            "GEL_PEN" to PenSoundTool.GEL, "CALLIGRAPHY_PEN" to PenSoundTool.CALLIGRAPHY,
            "BRUSH" to PenSoundTool.BRUSH, "MARKER" to PenSoundTool.MARKER
        )
        byId.forEach { (id, tool) -> assertEquals(id, tool, PenSoundTool.forId(id)) }
        assertNull(PenSoundTool.forId("lasso"))
    }

    @Test
    fun `rougher papers are louder and unknown ones are neutral`() {
        assertEquals(1.5f, penSoundRoughness("cold"), 0f)
        assertEquals(1.5f, penSoundRoughness("paper_cold_press_dark@1.2"), 0f)
        assertEquals(1.4f, penSoundRoughness("paper_kraft"), 0f)
        assertEquals(1f, penSoundRoughness("tooth"), 0f)
        assertEquals(1f, penSoundRoughness(null), 0f)
    }

    @Test
    fun `full speed is one point six dp per millisecond`() {
        assertEquals(0f, penSoundSpeed(0f), 0f)
        assertEquals(0.5f, penSoundSpeed(800f), 1e-6f)
        assertEquals(1f, penSoundSpeed(1e9f), 0f)
        assertEquals(0f, penSoundSpeed(Float.NaN), 0f)
    }

    @Test
    fun `movement too small to be writing is saved up`() {
        val tracker = PenStrokeTracker(density = 1f)
        tracker.start(PenSoundTool.BALLPOINT, 0L)
        tracker.move(0f, 0f, 0, 0L)
        tracker.move(0.2f, 0f, 4, 4 * msToNanos)
        assertEquals(0f, tracker.speedAt(4 * msToNanos), 0f)
        tracker.move(0.4f, 0f, 8, 8 * msToNanos)
        assertEquals(50f, tracker.speedAt(8 * msToNanos), 0.01f)
    }

    @Test
    fun `speed is reported in dp so it does not depend on screen density`() {
        val tracker = PenStrokeTracker(density = 2f)
        tracker.start(PenSoundTool.BALLPOINT, 0L)
        tracker.drawLine(pxPerSecond = 1000f, fromMs = 0, toMs = 200)

        assertEquals(500f, tracker.speedAt(200 * msToNanos), 10f)
    }

    @Test
    fun `a batch of coalesced samples gives the same speed as separate events`() {
        val batched = PenStrokeTracker(density = 1f)
        batched.start(PenSoundTool.BALLPOINT, 0L)
        for (t in 0L..200L step 4) {
            val arrival = (t + 15) / 16 * 16
            batched.move(0.5f * t, 0f, t, arrival * msToNanos)
        }
        assertEquals(500f, batched.speedAt(208 * msToNanos), 10f)
    }

    @Test
    fun `a pen that stops sending samples falls silent while still down`() {
        val tracker = PenStrokeTracker(density = 1f)
        tracker.start(PenSoundTool.BALLPOINT, 0L)
        tracker.drawLine(800f, 0, 100)

        assertTrue(tracker.speedAt(140 * msToNanos) > 0f)
        assertEquals(0f, tracker.speedAt(145 * msToNanos), 0f)
    }

    @Test
    fun `end and cancel silence the stroke at once and may repeat`() {
        listOf(PenStrokeTracker::end, PenStrokeTracker::cancel).forEach { finish ->
            val tracker = PenStrokeTracker(density = 1f)
            finish(tracker, 0L)
            tracker.start(PenSoundTool.BALLPOINT, 0L)
            tracker.drawLine(800f, 0, 100)
            finish(tracker, 100 * msToNanos)
            finish(tracker, 100 * msToNanos)
            assertEquals(0f, tracker.speedAt(100 * msToNanos), 0f)
            tracker.drawLine(800f, 104, 140)
            assertEquals(0f, tracker.speedAt(140 * msToNanos), 0f)
        }
    }

    @Test
    fun `bad samples do not produce a bad speed`() {
        val tracker = PenStrokeTracker(density = 0f)
        tracker.start(PenSoundTool.BALLPOINT, 0L)
        tracker.move(0f, 0f, 10, 10 * msToNanos)
        tracker.move(Float.NaN, 5f, 14, 14 * msToNanos)
        tracker.move(Float.POSITIVE_INFINITY, 5f, 18, 18 * msToNanos)
        tracker.move(50f, 0f, 10, 18 * msToNanos)
        tracker.move(90f, 0f, 2, 18 * msToNanos)
        val speed = tracker.speedAt(18 * msToNanos)
        assertTrue("speed=$speed", speed.isFinite() && speed >= 0f)
    }

    @Test
    fun `each new stroke is counted once`() {
        val tracker = PenStrokeTracker(density = 1f)
        tracker.start(PenSoundTool.BALLPOINT, 0L)
        tracker.end(50 * msToNanos)
        tracker.start(PenSoundTool.BALLPOINT, 150 * msToNanos)
        assertEquals(2, tracker.strokeCount)
    }

    @Test
    fun `a stroke split at a page edge counts as one and does not drop out`() {
        val tracker = PenStrokeTracker(density = 1f)
        tracker.start(PenSoundTool.BALLPOINT, 0L)
        tracker.drawLine(800f, 0, 100)
        val before = tracker.speedAt(100 * msToNanos)
        tracker.end(100 * msToNanos)
        tracker.start(PenSoundTool.BALLPOINT, 100 * msToNanos)

        assertEquals(1, tracker.strokeCount)
        assertEquals(before, tracker.speedAt(100 * msToNanos), 0f)
    }

    @Test
    fun `switching to the eraser mid stroke changes the sound within the stroke`() {
        val tracker = PenStrokeTracker(density = 1f)
        tracker.start(PenSoundTool.BALLPOINT, 0L)
        tracker.drawLine(800f, 0, 100)
        tracker.start(PenSoundTool.ERASER, 100 * msToNanos)

        assertEquals(PenSoundTool.ERASER, tracker.tool)
        assertEquals(1, tracker.strokeCount)
        assertTrue(tracker.speedAt(100 * msToNanos) > 0f)
    }

    @Test
    fun `a stroke whose end was never reported does not swallow the next one`() {
        val tracker = PenStrokeTracker(density = 1f)
        tracker.start(PenSoundTool.BALLPOINT, 0L)
        tracker.drawLine(800f, 0, 100)
        tracker.start(PenSoundTool.BALLPOINT, 900 * msToNanos)
        assertEquals(2, tracker.strokeCount)
        assertEquals(0f, tracker.speedAt(900 * msToNanos), 0f)
    }
}
