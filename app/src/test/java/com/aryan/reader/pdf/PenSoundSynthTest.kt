package com.aryan.reader.pdf

import com.aryan.reader.pdf.sound.PenSoundRenderer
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
import kotlin.math.sin
import kotlin.math.sqrt

/** Numeric checks on the synthesised pen sounds. They bound the signal; they cannot judge it by ear. */
class PenSoundSynthTest {

    private val sampleRate = 48_000
    private val seconds = sampleRate

    private fun PenSoundSynth.play(
        tool: PenSoundTool,
        speed: Float,
        frames: Int,
        volume: Float = 1f,
        block: Int = 192
    ): FloatArray {
        val out = FloatArray(frames)
        val buffer = FloatArray(block)
        var done = 0
        while (done < frames) {
            val count = minOf(block, frames - done)
            render(buffer, count, tool, speed, volume)
            buffer.copyInto(out, done, 0, count)
            done += count
        }
        return out
    }

    private fun steady(tool: PenSoundTool, speed: Float, frames: Int = 2 * seconds): FloatArray {
        val synth = PenSoundSynth(sampleRate)
        synth.play(tool, speed, seconds / 2)
        return synth.play(tool, speed, frames)
    }

    private fun rms(x: FloatArray) = sqrt(x.sumOf { it.toDouble() * it } / x.size)

    private fun db(ratio: Double) = 20 * log10(ratio)

    private fun peak(x: FloatArray) = x.maxOf { abs(it) }

    private fun maxStep(x: FloatArray): Float {
        var step = 0f
        for (i in 1 until x.size) step = maxOf(step, abs(x[i] - x[i - 1]))
        return step
    }

    /** Power in log-spaced probe bands from 200 Hz to 14 kHz, averaged over 1024-sample frames. */
    private fun bandPowers(x: FloatArray): List<Pair<Double, Double>> {
        val size = 1024
        val frames = x.size / size
        return (0 until 24).map { band ->
            val hz = 200.0 * Math.pow(70.0, band / 23.0)
            val coefficient = 2 * cos(2 * PI * hz / sampleRate)
            var total = 0.0
            for (frame in 0 until frames) {
                var s1 = 0.0
                var s2 = 0.0
                for (i in 0 until size) {
                    val window = 0.5 - 0.5 * cos(2 * PI * i / size)
                    val s0 = x[frame * size + i] * window + coefficient * s1 - s2
                    s2 = s1
                    s1 = s0
                }
                total += s1 * s1 + s2 * s2 - coefficient * s1 * s2
            }
            // Bands are log spaced, so weight by frequency to compare energy per octave.
            hz to total / frames * hz
        }
    }

    /** Centre of the spectrum in octaves above 200 Hz. */
    private fun centroidOctaves(x: FloatArray): Double {
        val bands = bandPowers(x)
        val total = bands.sumOf { it.second }
        return bands.sumOf { ln(it.first / 200.0) / ln(2.0) * it.second } / total
    }

    /** Variation of the 2 ms level: near zero for plain hiss, large for a grainy scratch. */
    private fun roughness(x: FloatArray): Double {
        val levels = x.toList().chunked(96).map { rms(it.toFloatArray()) }
        val mean = levels.average()
        return sqrt(levels.sumOf { (it - mean) * (it - mean) } / levels.size) / mean
    }

    @Test
    fun `output stays in range for every tool even at absurd speed and volume`() {
        PenSoundTool.entries.forEach { tool ->
            val synth = PenSoundSynth(sampleRate)
            repeat(20) {
                synth.tap(tool)
                val out = synth.play(tool, speed = 1e6f, frames = 4800, volume = 50f)
                assertTrue("$tool", out.all { it.isFinite() && it in -1f..1f })
            }
        }
    }

    @Test
    fun `normal output keeps headroom instead of leaning on the limiter`() {
        PenSoundTool.entries.forEach { tool ->
            val out = steady(tool, 1500f)
            assertTrue("$tool peak ${peak(out)}", peak(out) < 0.8f)
        }
    }

    @Test
    fun `a pen at rest is exactly silent`() {
        PenSoundTool.entries.forEach { tool ->
            val synth = PenSoundSynth(sampleRate)
            assertEquals(0f, peak(synth.play(tool, 0f, seconds)), 0f)
            assertTrue(synth.isSilent)
        }
    }

    @Test
    fun `sound dies away to exact silence soon after the pen stops`() {
        PenSoundTool.entries.forEach { tool ->
            val synth = PenSoundSynth(sampleRate)
            synth.tap(tool)
            val moving = synth.play(tool, 900f, seconds)
            assertFalse(synth.isSilent)
            synth.play(tool, 0f, sampleRate / 10)
            val tail = synth.play(tool, 0f, sampleRate / 10)
            assertTrue("$tool", rms(tail) < rms(moving) / 50)
            synth.play(tool, 0f, seconds / 2)
            assertTrue("$tool", synth.isSilent)
            assertEquals(0f, peak(synth.play(tool, 0f, 480)), 0f)
        }
    }

    @Test
    fun `starting and stopping never steps harder than the sound itself`() {
        PenSoundTool.entries.forEach { tool ->
            val synth = PenSoundSynth(sampleRate)
            val start = synth.play(tool, 1200f, sampleRate / 10)
            val body = synth.play(tool, 1200f, 2 * seconds)
            val stop = synth.play(tool, 0f, seconds)

            val first = start.copyOf(48)
            assertTrue("$tool first ms ${peak(first)}", peak(first) < 0.01f)
            assertTrue("$tool start", maxStep(start) <= maxStep(body) * 1.1f)
            assertTrue("$tool stop", maxStep(floatArrayOf(body.last()) + stop) <= maxStep(body) * 1.1f)
            val lastSound = stop.indexOfLast { it != 0f }
            assertTrue("$tool tail ${stop[lastSound]}", abs(stop[lastSound]) < 1e-3f)
        }
    }

    @Test
    fun `a volume change and a tool change are ramped`() {
        val synth = PenSoundSynth(sampleRate)
        val body = synth.play(PenSoundTool.PENCIL, 1200f, seconds)
        val limit = maxStep(body) * 1.1f
        val muted = synth.play(PenSoundTool.PENCIL, 1200f, seconds, volume = 0f)
        assertTrue(maxStep(floatArrayOf(body.last()) + muted) <= limit)
        assertTrue(synth.isSilent)

        val again = synth.play(PenSoundTool.PENCIL, 1200f, seconds)
        val eraser = synth.play(PenSoundTool.ERASER, 1200f, seconds)
        val eraserLimit = maxStep(steady(PenSoundTool.ERASER, 1200f)) * 1.1f
        assertTrue(maxStep(floatArrayOf(again.last()) + eraser) <= maxOf(limit, eraserLimit))
    }

    @Test
    fun `faster strokes are louder and brighter for every tool`() {
        PenSoundTool.entries.forEach { tool ->
            val outputs = listOf(100f, 400f, 1200f).map { steady(tool, it) }
            outputs.zipWithNext().forEach { (slow, fast) ->
                assertTrue("$tool level", db(rms(fast) / rms(slow)) > 2.0)
                assertTrue("$tool tone", centroidOctaves(fast) > centroidOctaves(slow))
            }
        }
    }

    @Test
    fun `every pair of tools differs clearly in tone or grain`() {
        val outputs = PenSoundTool.entries.associateWith { steady(it, 700f) }
        val tone = outputs.mapValues { centroidOctaves(it.value) }
        val grain = outputs.mapValues { roughness(it.value) }
        PenSoundTool.entries.forEach { a ->
            PenSoundTool.entries.filter { it > a }.forEach { b ->
                val toneGap = abs(tone.getValue(a) - tone.getValue(b))
                val grainGap = abs(ln(grain.getValue(a) / grain.getValue(b)))
                assertTrue("$a vs $b tone $toneGap grain $grainGap", toneGap > 0.35 || grainGap > 0.4)
            }
        }
        assertTrue("pencil is grainier than pen", grain.getValue(PenSoundTool.PENCIL) > 1.5 * grain.getValue(PenSoundTool.PEN))
        assertEquals("pen is the quietest", PenSoundTool.PEN, outputs.minBy { rms(it.value) }.key)
    }

    @Test
    fun `the landing tap is short and fainter than a stroke`() {
        PenSoundTool.entries.forEach { tool ->
            val synth = PenSoundSynth(sampleRate)
            synth.tap(tool)
            val tap = synth.play(tool, 0f, sampleRate / 10)
            assertTrue("$tool audible", peak(tap) > 0.01f)
            assertTrue("$tool first sample", abs(tap.first()) < 0.01f)
            assertTrue("$tool faint", peak(tap) < peak(steady(tool, 1200f)))
            assertTrue("$tool short", rms(tap.copyOfRange(3840, 4800)) < rms(tap.copyOf(960)) / 30)
        }
    }

    @Test
    fun `texture does not repeat`() {
        PenSoundTool.entries.forEach { tool ->
            val out = steady(tool, 700f, 4 * seconds)
            val window = out.copyOf(sampleRate / 4)
            val energy = window.sumOf { it.toDouble() * it }
            // Any loop up to 3.5 s long would line up with the opening quarter second.
            for (lag in window.size until out.size - window.size step 7) {
                var dot = 0.0
                for (i in window.indices step 4) dot += window[i] * out[lag + i]
                assertTrue("$tool repeats at $lag", abs(dot * 4) < energy * 0.6)
            }
        }
    }

    @Test
    fun `block size does not change the sound`() {
        val small = PenSoundSynth(sampleRate).play(PenSoundTool.PENCIL, 700f, 9600, block = 96)
        val large = PenSoundSynth(sampleRate).play(PenSoundTool.PENCIL, 700f, 9600, block = 960)
        assertArrayEquals(small, large, 0f)
    }

    @Test
    fun `level holds across device sample rates`() {
        val at48 = rms(steady(PenSoundTool.PEN, 700f))
        val other = PenSoundSynth(44_100)
        other.play(PenSoundTool.PEN, 700f, 22_050)
        assertEquals(0.0, db(rms(other.play(PenSoundTool.PEN, 700f, 88_200)) / at48), 1.0)
    }

    @Test
    fun `renderer turns a stroke into a tap then friction then silence`() {
        val tracker = PenStrokeTracker(density = 1f)
        val renderer = PenSoundRenderer(tracker, sampleRate)
        val buffer = FloatArray(192)
        fun renderFrom(ms: Int, untilMs: Int, moving: Boolean): FloatArray {
            val out = ArrayList<Float>()
            for (t in ms until untilMs step 4) {
                val now = t * 1_000_000L
                if (moving) tracker.move(t * 1f, 0f, t.toLong(), now)
                renderer.render(buffer, buffer.size, now, volume = 1f)
                out.addAll(buffer.asList())
            }
            return out.toFloatArray()
        }

        assertEquals(0f, peak(renderFrom(0, 40, moving = false)), 0f)
        // A dot can start and end between two audio blocks and must still tap.
        tracker.start(PenSoundTool.PENCIL, 40_000_000L)
        tracker.end(40_000_000L)
        assertTrue(peak(renderFrom(40, 80, moving = false)) > 0.01f)

        tracker.start(PenSoundTool.PENCIL, 400_000_000L)
        assertTrue(rms(renderFrom(400, 800, moving = true)) > 0.02)
        tracker.end(800_000_000L)
        renderFrom(800, 1400, moving = false)
        assertTrue(renderer.isSilent)
    }

    @Test
    fun `a stroke that lands after muting adds nothing to the dying tail`() {
        fun tail(landAgain: Boolean): FloatArray {
            val tracker = PenStrokeTracker(density = 1f)
            val renderer = PenSoundRenderer(tracker, sampleRate)
            val buffer = FloatArray(192)
            tracker.start(PenSoundTool.PENCIL, 0L)
            for (t in 0..200 step 4) {
                tracker.move(t * 1f, 0f, t.toLong(), t * 1_000_000L)
                renderer.render(buffer, buffer.size, t * 1_000_000L, volume = 1f)
            }
            tracker.cancel(200_000_000L)
            val out = ArrayList<Float>()
            for (t in 204..400 step 4) {
                if (landAgain && t == 204) tracker.start(PenSoundTool.PENCIL, t * 1_000_000L)
                tracker.move(t * 1f, 0f, t.toLong(), t * 1_000_000L)
                renderer.render(buffer, buffer.size, t * 1_000_000L, volume = 0f)
                out.addAll(buffer.asList())
            }
            assertFalse(renderer.hasNewTap)
            return out.toFloatArray()
        }
        assertArrayEquals(tail(landAgain = false), tail(landAgain = true), 0f)
    }
}
