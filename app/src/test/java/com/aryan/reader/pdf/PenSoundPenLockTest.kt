package com.aryan.reader.pdf

import com.aryan.reader.pdf.sound.PenSoundRenderer
import com.aryan.reader.pdf.sound.PenSoundTool
import com.aryan.reader.pdf.sound.PenStrokeTracker
import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.math.cos
import kotlin.math.sin

/**
 * The pen sound was approved by ear, so it must not change by accident.
 *
 * The expected values were recorded from the approved version. Noise and filters
 * carry their state forward, so a change to any pen setting, or to the order in
 * which random numbers are drawn, moves nearly every later sample. If this fails
 * while tuning another tool, that tool's change has leaked into the pen.
 */
class PenSoundPenLockTest {

    @Test
    fun `the approved pen sound is unchanged`() {
        val actual = penCheckpoints()
        assertEquals(APPROVED.size, actual.size)
        APPROVED.forEachIndexed { i, expected ->
            // Room only for rounding differences between maths libraries (-100 dB).
            assertEquals("checkpoint $i", expected, actual[i], 1e-5f)
        }
    }

    /** One looping stroke, a lift, then a second stroke; every 1499th sample. */
    private fun penCheckpoints(): List<Float> {
        val tracker = PenStrokeTracker(density = 2f)
        val renderer = PenSoundRenderer(tracker, 48_000)
        val block = FloatArray(192)
        val points = ArrayList<Float>()
        var frame = 0
        for (ms in 0 until 1200 step 4) {
            val now = ms * 1_000_000L
            if (ms == 20 || ms == 700) tracker.start(PenSoundTool.PEN, now)
            if (ms == 600 || ms == 1100) tracker.end(now)
            val angle = ms * 0.02
            val radius = 40 + 0.05 * ms
            tracker.move((radius * cos(angle)).toFloat(), (radius * sin(angle)).toFloat(), ms.toLong(), now)
            renderer.render(block, block.size, now, volume = 1f)
            for (sample in block) {
                if (frame++ % 1499 == 1498) points.add(sample)
            }
        }
        return points
    }

    private companion object {
        val APPROVED = floatArrayOf(
            -0.00683142f, -0.011473569f, -0.01649644f, 0.028541667f, -0.020676015f, 0.0014147509f,
            0.0046065818f, -0.017382441f, 0.017636186f, 0.019284863f, -0.017174993f, 0.023710147f,
            -0.029401131f, -0.009339262f, -0.04748335f, -0.007475499f, 0.017818345f, -0.018516194f,
            -0.02530967f, 0.011422705f, 2.0537968E-4f, -3.9548548E-5f, -0.0043006223f, 0.030284906f,
            -0.050020758f, 0.03189857f, -0.036185294f, -0.0045160037f, 0.06761806f, 0.053353056f,
            0.01931653f, -0.05002671f, 0.04502214f, 0.05060401f, -0.0425308f, 0.014905355f,
            -0.002178827f, -3.472047E-4f
        )
    }
}
