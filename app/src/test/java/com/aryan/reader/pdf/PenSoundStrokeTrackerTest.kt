package com.aryan.reader.pdf

import com.aryan.reader.pdf.sound.PenSoundTool
import com.aryan.reader.pdf.sound.PenStrokeTracker
import com.aryan.reader.pdf.sound.penSoundBrightness
import com.aryan.reader.pdf.sound.penSoundLoudness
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
        assertEquals(PenSoundTool.PEN, InkType.PEN.penSoundTool())
        assertEquals(PenSoundTool.PENCIL, InkType.PENCIL.penSoundTool())
        assertEquals(PenSoundTool.FOUNTAIN_PEN, InkType.FOUNTAIN_PEN.penSoundTool())
        assertEquals(PenSoundTool.HIGHLIGHTER, InkType.HIGHLIGHTER.penSoundTool())
        assertEquals(PenSoundTool.HIGHLIGHTER, InkType.HIGHLIGHTER_ROUND.penSoundTool())
        assertEquals(PenSoundTool.ERASER, InkType.ERASER.penSoundTool())
        assertNull(InkType.TEXT.penSoundTool())
        assertNull(InkType.SELECT.penSoundTool())
    }

    @Test
    fun `loudness and brightness rise with speed from silence and stay within one`() {
        assertEquals(0f, penSoundLoudness(0f), 0f)
        assertEquals(0f, penSoundBrightness(0f), 0f)
        val speeds = listOf(20f, 100f, 300f, 700f, 1200f)
        speeds.zipWithNext().forEach { (slow, fast) ->
            assertTrue(penSoundLoudness(fast) > penSoundLoudness(slow))
            assertTrue(penSoundBrightness(fast) > penSoundBrightness(slow))
        }
        assertEquals(1f, penSoundLoudness(1e9f), 0f)
        assertEquals(1f, penSoundBrightness(1e9f), 0f)
        assertEquals(0f, penSoundLoudness(Float.NaN), 0f)
        assertEquals(0f, penSoundBrightness(Float.NaN), 0f)
    }

    @Test
    fun `speed is reported in dp so it does not depend on screen density`() {
        val tracker = PenStrokeTracker(density = 2f)
        tracker.start(PenSoundTool.PEN, 0L)
        tracker.drawLine(pxPerSecond = 1000f, fromMs = 0, toMs = 200)

        assertEquals(500f, tracker.speedAt(200 * msToNanos), 10f)
    }

    @Test
    fun `a batch of coalesced samples gives the same speed as separate events`() {
        val batched = PenStrokeTracker(density = 1f)
        batched.start(PenSoundTool.PEN, 0L)
        for (t in 0L..200L step 4) {
            val arrival = (t + 15) / 16 * 16
            batched.move(0.5f * t, 0f, t, arrival * msToNanos)
        }
        assertEquals(500f, batched.speedAt(208 * msToNanos), 10f)
    }

    @Test
    fun `a pen that stops sending samples falls silent while still down`() {
        val tracker = PenStrokeTracker(density = 1f)
        tracker.start(PenSoundTool.PEN, 0L)
        tracker.drawLine(800f, 0, 100)

        assertTrue(tracker.speedAt(120 * msToNanos) > 0f)
        assertEquals(0f, tracker.speedAt(200 * msToNanos), 0f)
    }

    @Test
    fun `end and cancel silence the stroke at once and may repeat`() {
        listOf(PenStrokeTracker::end, PenStrokeTracker::cancel).forEach { finish ->
            val tracker = PenStrokeTracker(density = 1f)
            finish(tracker, 0L)
            tracker.start(PenSoundTool.PEN, 0L)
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
        tracker.start(PenSoundTool.PEN, 0L)
        tracker.move(0f, 0f, 10, 10 * msToNanos)
        tracker.move(Float.NaN, 5f, 14, 14 * msToNanos)
        tracker.move(Float.POSITIVE_INFINITY, 5f, 18, 18 * msToNanos)
        tracker.move(50f, 0f, 10, 18 * msToNanos)
        tracker.move(90f, 0f, 2, 18 * msToNanos)
        val speed = tracker.speedAt(18 * msToNanos)
        assertTrue("speed=$speed", speed.isFinite() && speed >= 0f)
    }

    @Test
    fun `each new stroke taps once`() {
        val tracker = PenStrokeTracker(density = 1f)
        tracker.start(PenSoundTool.PEN, 0L)
        tracker.end(50 * msToNanos)
        tracker.start(PenSoundTool.PEN, 150 * msToNanos)
        assertEquals(2, tracker.tapCount)
    }

    @Test
    fun `a stroke split at a page edge neither taps again nor drops out`() {
        val tracker = PenStrokeTracker(density = 1f)
        tracker.start(PenSoundTool.PEN, 0L)
        tracker.drawLine(800f, 0, 100)
        val before = tracker.speedAt(100 * msToNanos)
        tracker.end(100 * msToNanos)
        tracker.start(PenSoundTool.PEN, 100 * msToNanos)

        assertEquals(1, tracker.tapCount)
        assertEquals(before, tracker.speedAt(100 * msToNanos), 0f)
    }

    @Test
    fun `switching to the eraser mid stroke changes the sound without a tap`() {
        val tracker = PenStrokeTracker(density = 1f)
        tracker.start(PenSoundTool.PEN, 0L)
        tracker.drawLine(800f, 0, 100)
        tracker.start(PenSoundTool.ERASER, 100 * msToNanos)

        assertEquals(PenSoundTool.ERASER, tracker.tool)
        assertEquals(1, tracker.tapCount)
        assertTrue(tracker.speedAt(100 * msToNanos) > 0f)
    }

    @Test
    fun `a stroke whose end was never reported does not swallow the next tap`() {
        val tracker = PenStrokeTracker(density = 1f)
        tracker.start(PenSoundTool.PEN, 0L)
        tracker.drawLine(800f, 0, 100)
        tracker.start(PenSoundTool.PEN, 900 * msToNanos)
        assertEquals(2, tracker.tapCount)
        assertEquals(0f, tracker.speedAt(900 * msToNanos), 0f)
    }
}
