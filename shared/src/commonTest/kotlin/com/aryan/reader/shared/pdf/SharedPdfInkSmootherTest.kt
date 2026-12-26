package com.aryan.reader.shared.pdf

import kotlin.math.abs
import kotlin.math.hypot
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SharedPdfInkSmootherTest {

    private class Sample(val x: Float, val y: Float, val t: Long, val p: Float)

    private fun smooth(samples: List<Sample>): List<Sample> {
        val smoother = SharedPdfInkSmoother()
        val out = mutableListOf<Sample>()
        for (s in samples) {
            smoother.add(s.x, s.y, s.t, s.p)
            out += s
            for (age in 0 until smoother.revisedCount) {
                out[out.lastIndex - age] = Sample(smoother.x(age), smoother.y(age), out[out.lastIndex - age].t, smoother.pressure(age))
            }
        }
        return out
    }

    @Test
    fun `jitter on a slow line is at least halved`() {
        val random = Random(3)
        val raw = List(300) { i -> Sample(0.1f + i * 0.0005f, 0.5f + (random.nextFloat() - 0.5f) * 0.0006f, i * 4L, 0.5f + (random.nextFloat() - 0.5f) * 0.04f) }
        val out = smooth(raw)
        fun roughness(s: List<Sample>, v: (Sample) -> Float) = (1 until s.lastIndex).map { abs(v(s[it + 1]) - v(s[it])) }.average()
        assertTrue(roughness(out) { it.y } < roughness(raw) { it.y } * 0.5)
        assertTrue(roughness(out) { it.p } < roughness(raw) { it.p } * 0.5)
    }

    @Test
    fun `ink always reaches the pen tip`() {
        val smoother = SharedPdfInkSmoother()
        val random = Random(5)
        repeat(50) { i ->
            val x = 0.2f + i * 0.003f + random.nextFloat() * 0.001f
            smoother.add(x, 0.4f, i * 5L, 0.3f)
            assertEquals(x, smoother.x(0), 0.00001f)
            assertEquals(0.4f, smoother.y(0), 0.00001f)
        }
    }

    @Test
    fun `a sharp corner keeps its point`() {
        // The pen slows into a corner, as a hand does.
        val steps = (0..20).map { (1f - (1f - it / 20f) * (1f - it / 20f)) * 0.05f }
        val into = steps.mapIndexed { i, d -> Sample(0.3f + d, 0.3f, i * 4L, 0.5f) }
        val away = steps.reversed().drop(1).mapIndexed { i, d -> Sample(0.35f, 0.3f + (0.05f - d), (21 + i) * 4L, 0.5f) }
        val nearest = smooth(into + away).minOf { hypot(it.x - 0.35f, it.y - 0.3f) }
        assertTrue(nearest < 0.0006f, "corner cut by $nearest page widths")
    }

    @Test
    fun `settled points never move again and nothing changes at pen up`() {
        val random = Random(9)
        val raw = List(40) { i -> Sample(random.nextFloat(), random.nextFloat(), i * 4L, random.nextFloat()) }
        val whole = smooth(raw)
        val partial = smooth(raw.take(30))
        for (i in 0 until 30 - SHARED_PDF_INK_SMOOTHING_HALF_WINDOW) {
            assertEquals(whole[i].x, partial[i].x)
            assertEquals(whole[i].p, partial[i].p)
        }
    }

    @Test
    fun `samples sharing one timestamp pass through unchanged`() {
        val out = smooth(List(20) { Sample(it * 0.01f, 0.5f, 100L, 0.4f) })
        out.forEachIndexed { i, s -> assertEquals(i * 0.01f, s.x, 0.00001f) }
    }

    @Test
    fun `a new stroke does not remember the last one`() {
        val smoother = SharedPdfInkSmoother()
        repeat(20) { smoother.add(0.9f, 0.9f, it * 4L, 1f) }
        smoother.reset()
        smoother.add(0.1f, 0.2f, 500L, 0.3f)
        assertEquals(1, smoother.revisedCount)
        assertEquals(0.1f, smoother.x(0), 0.00001f)
    }

    @Test
    fun `sensitivity orders the response and never invents pressure`() {
        for (raw in listOf(0.1f, 0.3f, 0.6f)) {
            val light = sharedPdfPressureResponse(raw, SharedPdfPressureSensitivity.LIGHT)
            val normal = sharedPdfPressureResponse(raw, SharedPdfPressureSensitivity.NORMAL)
            val firm = sharedPdfPressureResponse(raw, SharedPdfPressureSensitivity.FIRM)
            assertTrue(light > normal && normal > firm)
        }
        for (s in SharedPdfPressureSensitivity.entries) {
            assertEquals(0f, sharedPdfPressureResponse(0f, s))
            assertEquals(1f, sharedPdfPressureResponse(1.4f, s))
            assertEquals(PDF_INK_UNKNOWN, sharedPdfPressureResponse(PDF_INK_UNKNOWN, s))
        }
        assertEquals(SharedPdfPressureSensitivity.NORMAL, SharedPdfPressureSensitivity.fromName("nonsense"))
    }
}
