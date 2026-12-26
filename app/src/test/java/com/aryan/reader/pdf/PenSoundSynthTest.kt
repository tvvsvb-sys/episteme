package com.aryan.reader.pdf

import com.aryan.reader.pdf.sound.PenSoundEffect
import com.aryan.reader.pdf.sound.PenSoundRenderer
import com.aryan.reader.pdf.sound.PenSoundRequests
import com.aryan.reader.pdf.sound.PenSoundSynth
import com.aryan.reader.pdf.sound.PenSoundTool
import com.aryan.reader.pdf.sound.PenStrokeTracker
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sqrt

/** Numeric checks on the synthesised pen sounds. They bound the signal; they cannot judge it by ear. */
class PenSoundSynthTest {

    private val sampleRate = 48_000
    private val msToNanos = 1_000_000L

    private fun PenSoundSynth.play(
        tool: PenSoundTool,
        speed: Float,
        frames: Int,
        volume: Float = 1f,
        roughness: Float = 1f
    ): FloatArray = FloatArray(frames).also { render(it, frames, tool, speed, volume, roughness) }

    private fun steady(tool: PenSoundTool, speed: Float, rate: Int = sampleRate): FloatArray {
        val synth = PenSoundSynth(rate)
        synth.play(tool, speed, rate / 2)
        return synth.play(tool, speed, 2 * rate)
    }

    private fun rms(x: FloatArray) = sqrt(x.sumOf { it.toDouble() * it } / x.size)

    private fun db(ratio: Double) = 20 * log10(ratio)

    private fun peak(x: FloatArray) = x.maxOf { abs(it) }

    private fun maxStep(x: FloatArray) = (1 until x.size).maxOf { abs(x[it] - x[it - 1]) }

    /** Frequency of the strongest of 40 log-spaced bands from 200 Hz to 8 kHz, by averaged power density. */
    private fun peakHz(x: FloatArray, rate: Int = sampleRate): Double {
        val size = 1024
        return (0 until 40).map { 200.0 * 40.0.pow(it / 39.0) }.maxBy { hz ->
            val coefficient = 2 * cos(2 * PI * hz / rate)
            (0 until x.size / size).sumOf { frame ->
                var s1 = 0.0
                var s2 = 0.0
                for (i in 0 until size) {
                    val window = 0.5 - 0.5 * cos(2 * PI * i / size)
                    val s0 = x[frame * size + i] * window + coefficient * s1 - s2
                    s2 = s1
                    s1 = s0
                }
                s1 * s1 + s2 * s2 - coefficient * s1 * s2
            }
        }
    }

    @Test
    fun `output stays in range for every tool and effect at absurd settings`() {
        PenSoundTool.entries.forEach { tool ->
            val synth = PenSoundSynth(sampleRate)
            repeat(6) { synth.play(PenSoundEffect.entries[it % 3]) }
            val out = synth.play(tool, 1e9f, sampleRate, volume = 50f, roughness = 1e9f)
            assertTrue("$tool", out.all { it.isFinite() && it in -1f..1f })
            assertTrue("$tool leaves headroom", peak(out) < 0.8f)
        }
    }

    @Test
    fun `a pen at rest is exactly silent`() {
        val synth = PenSoundSynth(sampleRate)
        PenSoundTool.entries.forEach { assertEquals(0f, peak(synth.play(it, 0f, sampleRate)), 0f) }
        assertTrue(synth.isSilent)
    }

    @Test
    fun `starting and stopping never steps harder than the sound itself and ends in silence`() {
        PenSoundTool.entries.forEach { tool ->
            val synth = PenSoundSynth(sampleRate)
            val start = synth.play(tool, 1200f, sampleRate / 10)
            val body = synth.play(tool, 1200f, 2 * sampleRate)
            assertFalse(synth.isSilent)
            val stop = synth.play(tool, 0f, sampleRate)
            assertTrue("$tool first ms", peak(start.copyOf(48)) < 0.02f)
            assertTrue("$tool start", maxStep(start) <= maxStep(body) * 1.1f)
            assertTrue("$tool stop", maxStep(floatArrayOf(body.last()) + stop) <= maxStep(body) * 1.1f)
            synth.play(tool, 0f, 480)
            assertTrue("$tool", synth.isSilent)
        }
    }

    @Test
    fun `level and pitch follow the design's curves`() {
        // A real difference in speed is 0.65 of its decibels, plus the change in filter width.
        PenSoundTool.entries.forEach { tool ->
            val slow = steady(tool, 400f)
            val fast = steady(tool, 1600f)
            assertTrue("$tool level", db(rms(fast) / rms(slow)) in 7.0..11.5)
            // Pitch goes from 0.925 to 1.45 of the centre.
            assertEquals("$tool slow", 0.0, ln(peakHz(slow) / (tool.centreHz * 0.925)), 0.35)
            assertEquals("$tool fast", 0.0, ln(peakHz(fast) / (tool.centreHz * 1.45)), 0.35)
        }
        assertEquals(1.0, rms(steady(PenSoundTool.PENCIL, 1600f)) / rms(steady(PenSoundTool.PENCIL, 9e9f)), 0.01)
    }

    @Test
    fun `rough paper is louder`() {
        val smooth = PenSoundSynth(sampleRate).play(PenSoundTool.PENCIL, 800f, sampleRate)
        val rough = PenSoundSynth(sampleRate).play(PenSoundTool.PENCIL, 800f, sampleRate, roughness = 1.5f)
        assertEquals(1.5, rms(rough) / rms(smooth), 0.001)
    }

    @Test
    fun `sound does not depend on the device sample rate`() {
        PenSoundTool.entries.forEach { tool ->
            val at48 = steady(tool, 800f)
            listOf(44_100, 96_000).forEach { rate ->
                val other = steady(tool, 800f, rate)
                assertEquals("$tool $rate level", 0.0, db(rms(other) / rms(at48)), 1.0)
                assertEquals("$tool $rate pitch", 0.0, ln(peakHz(other, rate) / peakHz(at48)), 0.35)
            }
        }
    }

    @Test
    fun `block size barely changes the sound`() {
        fun inBlocks(block: Int): FloatArray {
            val synth = PenSoundSynth(sampleRate)
            return (0 until 9600 / block).flatMap { synth.play(PenSoundTool.PENCIL, 700f, block).asList() }.toFloatArray()
        }
        assertArrayEquals(inBlocks(96), inBlocks(960), 0f)
    }

    @Test
    fun `one-shots last as designed and start and end softly`() {
        PenSoundEffect.entries.forEach { effect ->
            val synth = PenSoundSynth(sampleRate)
            synth.play(effect)
            val out = synth.play(PenSoundTool.PENCIL, 0f, sampleRate)
            val last = out.indexOfLast { it != 0f }
            assertEquals("$effect", effect.seconds, last / sampleRate.toFloat(), 0.002f)
            assertTrue("$effect", peak(out) > 0.02f)
            assertTrue("$effect", peak(out.copyOf(24)) < 0.02f && abs(out[last]) < 0.001f)
            assertTrue("$effect", synth.isSilent)
        }
    }

    @Test
    fun `renderer plays strokes and one-shots and wakes for each`() {
        val tracker = PenStrokeTracker(density = 1f)
        val requests = PenSoundRequests()
        val renderer = PenSoundRenderer(tracker, requests, sampleRate)
        val buffer = FloatArray(192)
        fun run(fromMs: Int, toMs: Int, moving: Boolean, volume: Float = 1f): FloatArray {
            val out = ArrayList<Float>()
            for (t in fromMs until toMs step 4) {
                if (moving) tracker.move(t * 1f, 0f, t.toLong(), t * msToNanos)
                renderer.render(buffer, buffer.size, t * msToNanos, volume)
                out.addAll(buffer.asList())
            }
            return out.toFloatArray()
        }

        assertFalse(renderer.hasNew)
        assertEquals(0f, peak(run(0, 40, moving = false)), 0f)
        tracker.start(PenSoundTool.PENCIL, 40 * msToNanos)
        assertTrue(renderer.hasNew)
        assertTrue(rms(run(40, 400, moving = true)) > 0.01)
        assertFalse(renderer.hasNew)
        tracker.end(400 * msToNanos)
        run(400, 1000, moving = false)
        assertTrue(renderer.isSilent)

        requests.add(PenSoundEffect.PAGE_TURN)
        assertTrue(renderer.hasNew)
        assertTrue(peak(run(1000, 1400, moving = false)) > 0.01f)

        // Muted: nothing new is let in, and it does not come back later.
        run(1400, 1600, moving = false)
        requests.add(PenSoundEffect.TAPE_PEEL)
        tracker.start(PenSoundTool.PENCIL, 1600 * msToNanos)
        assertEquals(0f, peak(run(1600, 1800, moving = true, volume = 0f)), 0f)
        tracker.cancel(1800 * msToNanos)
        assertEquals(0f, peak(run(1800, 1900, moving = false)), 0f)
    }

    @Test
    fun `muting fades out quickly without a click`() {
        val synth = PenSoundSynth(sampleRate)
        val body = synth.play(PenSoundTool.PENCIL, 1200f, sampleRate)
        synth.play(PenSoundEffect.PAGE_TURN)
        val muted = synth.play(PenSoundTool.PENCIL, 1200f, sampleRate / 5, volume = 0f)
        assertTrue(maxStep(floatArrayOf(body.last()) + muted) <= maxStep(body) * 1.1f)
        assertTrue(synth.isSilent)
    }
}
