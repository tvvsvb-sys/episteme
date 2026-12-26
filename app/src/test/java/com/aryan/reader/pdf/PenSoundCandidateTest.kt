package com.aryan.reader.pdf

import com.aryan.reader.pdf.sound.PaperRecording
import com.aryan.reader.pdf.sound.PenSoundSynth
import com.aryan.reader.pdf.sound.PenSoundTool
import com.aryan.reader.pdf.sound.PenSoundVariant
import com.aryan.reader.pdf.sound.PenStrokeTracker
import com.aryan.reader.pdf.sound.penTimbre
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Random
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.sqrt

/** The versions offered for choosing by ear must all be safe to ship, whichever is picked. */
class PenSoundCandidateTest {

    private val sampleRate = 48_000
    private val candidates = PenSoundTool.entries.flatMap { tool ->
        listOf(PenSoundVariant.A, PenSoundVariant.B, PenSoundVariant.C).map { tool to it }
    }

    private fun PenSoundSynth.play(
        tool: PenSoundTool,
        speed: Float,
        frames: Int,
        volume: Float = 1f,
        heading: Float = 0f
    ): FloatArray = FloatArray(frames).also { render(it, frames, tool, speed, volume, heading) }

    private fun synth(variant: PenSoundVariant) = PenSoundSynth(sampleRate, variant = variant)

    private fun rms(x: FloatArray) = sqrt(x.sumOf { it.toDouble() * it } / x.size)

    private fun db(ratio: Double) = 20 * log10(ratio)

    private fun peak(x: FloatArray) = x.maxOf { abs(it) }

    private fun maxStep(x: FloatArray) = (1 until x.size).maxOf { abs(x[it] - x[it - 1]) }

    @Test
    fun `candidates stay in range and keep headroom`() {
        candidates.forEach { (tool, variant) ->
            val synth = synth(variant)
            assertTrue("$tool $variant", peak(synth.play(tool, 1500f, 2 * sampleRate)) < 0.8f)
            synth.tap(tool)
            val extreme = synth.play(tool, 1e6f, sampleRate, volume = 50f, heading = Float.NaN)
            assertTrue("$tool $variant", extreme.all { it.isFinite() && it in -1f..1f })
        }
    }

    @Test
    fun `candidates start and stop without a click and end in exact silence`() {
        candidates.forEach { (tool, variant) ->
            val synth = synth(variant)
            val start = synth.play(tool, 1200f, sampleRate / 10)
            val body = synth.play(tool, 1200f, 2 * sampleRate)
            val stop = synth.play(tool, 0f, sampleRate)
            assertTrue("$tool $variant", peak(start.copyOf(48)) < 0.01f)
            assertTrue("$tool $variant start", maxStep(start) <= maxStep(body) * 1.1f)
            assertTrue("$tool $variant stop", maxStep(floatArrayOf(body.last()) + stop) <= maxStep(body) * 1.1f)
            assertTrue("$tool $variant", synth.isSilent)
            assertEquals(0f, stop.last(), 0f)
        }
    }

    @Test
    fun `candidates get louder with speed and sit near the level of the pen`() {
        val pen = rms(synth(PenSoundVariant.ORIGINAL).play(PenSoundTool.PEN, 700f, 2 * sampleRate))
        candidates.forEach { (tool, variant) ->
            val synth = synth(variant)
            val levels = listOf(100f, 700f, 1400f).map { rms(synth.play(tool, it, 2 * sampleRate)) }
            levels.zipWithNext().forEach { (slow, fast) ->
                assertTrue("$tool $variant ${db(fast / slow)}", db(fast / slow) > 2.0)
            }
            assertEquals("$tool $variant", 0.0, db(levels[1] / pen), 5.0)
        }
    }

    @Test
    fun `a tip that favours one direction is louder that way`() {
        val down = synth(PenSoundVariant.C).play(PenSoundTool.ERASER, 900f, 2 * sampleRate, heading = 1f)
        val up = synth(PenSoundVariant.C).play(PenSoundTool.ERASER, 900f, 2 * sampleRate, heading = -1f)
        assertTrue(db(rms(down) / rms(up)) > 2.0)

        val pen = synth(PenSoundVariant.ORIGINAL)
        val same = synth(PenSoundVariant.ORIGINAL)
        assertArrayEquals(
            pen.play(PenSoundTool.PEN, 900f, sampleRate, heading = 1f),
            same.play(PenSoundTool.PEN, 900f, sampleRate, heading = -1f),
            0f
        )
    }

    @Test
    fun `heading follows a back and forth rub`() {
        val tracker = PenStrokeTracker(density = 1f)
        tracker.start(PenSoundTool.ERASER, 0L)
        for (t in 0L..200L step 4) tracker.move(t.toFloat(), 0f, t, t * 1_000_000L)
        assertTrue(tracker.heading > 0.6f)
        for (t in 204L..400L step 4) tracker.move((400 - t).toFloat(), 0f, t, t * 1_000_000L)
        assertTrue(tracker.heading < -0.6f)
    }

    /** Two seconds of uneven noise standing in for a real excerpt. */
    private fun recording(): PaperRecording {
        val random = Random(1)
        return PaperRecording(
            FloatArray(2 * 44_100) { (0.2f + 0.1f * (it / 4_000 % 3)) * (random.nextFloat() - 0.5f) },
            44_100
        )
    }

    private fun recordedSynth(recording: PaperRecording) =
        PenSoundSynth(sampleRate, 7, { recording }) { penTimbre(it, PenSoundVariant.A) }

    @Test
    fun `a recording is played at a steady level without clicks and ends in silence`() {
        val synth = recordedSynth(recording())
        val body = synth.play(PenSoundTool.PENCIL, 900f, 4 * sampleRate)
        val levels = (2_400 until body.size - 4_800 step 4_800).map { rms(body.copyOfRange(it, it + 4_800)) }
        assertTrue(db(levels.max() / levels.min()) < 6.0)
        assertTrue(peak(body) < 0.8f)
        val stop = synth.play(PenSoundTool.PENCIL, 0f, sampleRate)
        assertTrue(maxStep(floatArrayOf(body.last()) + stop) <= maxStep(body) * 1.1f)
        assertTrue(synth.isSilent)
    }

    @Test
    fun `a recording never comes round as a loop`() {
        val out = recordedSynth(recording()).play(PenSoundTool.PENCIL, 900f, 5 * sampleRate)
        val from = sampleRate / 2
        val length = sampleRate / 4
        val energy = (0 until length).sumOf { out[from + it].toDouble() * out[from + it] }
        // White noise only matches itself exactly, so every lag has to be tried.
        for (lag in length until out.size - from - length) {
            var dot = 0.0
            for (i in 0 until length step 8) dot += out[from + i] * out[from + lag + i]
            assertTrue("repeats after $lag", abs(dot * 8) < energy * 0.5)
        }
    }

    @Test
    fun `a recording too short to vary is refused`() {
        assertThrows(IllegalArgumentException::class.java) { PaperRecording(FloatArray(5_000), 44_100) }
        assertFalse(recording().starts.isEmpty())
    }
}
