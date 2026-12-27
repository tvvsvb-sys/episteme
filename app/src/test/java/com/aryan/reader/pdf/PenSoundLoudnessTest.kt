/*
 * Episteme Reader - A native Android document reader.
 * Copyright (C) 2026 Episteme
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as
 * published by the Free Software Foundation, either version 3 of the
 * License, or (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU Affero General Public License for more details.
 *
 * You should have received a copy of the GNU Affero General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 *
 * mail: epistemereader@gmail.com
 */
package com.aryan.reader.pdf.sound

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.pow

class PenSoundLoudnessTest {
    private fun afterMedia(db: Float) = steadyPenGain(db) * 10f.pow(db / 20f)

    @Test
    fun `the pen is as loud at every media volume down to 32 dB below the top`() {
        for (db in 0..32) assertEquals("-$db dB", 1f, afterMedia(-db.toFloat()), 0.01f)
        assertEquals(MAX_STEADY_GAIN, steadyPenGain(-58f), 0f)
        assertEquals(1f, steadyPenGain(Float.NEGATIVE_INFINITY), 0f)
    }

    @Test
    fun `the usual curve rises from silence to the top`() {
        assertEquals(0f, usualMediaDb(1f), 0.001f)
        assertEquals(-17f, usualMediaDb(0.6f), 0.001f)
        assertEquals(-40f, usualMediaDb(0.2f), 0.001f)
        val curve = (1..100).map { usualMediaDb(it / 100f) }
        assertTrue(curve.zipWithNext().all { (a, b) -> b > a })
    }

    @Test
    fun `every pen stays clear of distortion at the highest gain`() {
        val out = FloatArray(48_000)
        PenSoundTool.entries.forEach { tool ->
            PenSoundSynth(48_000).render(out, out.size, tool, 2_000f, DESIGN_VOLUME, 1.5f)
            val peak = out.maxOf { abs(it) } * MAX_STEADY_GAIN
            println("$tool peak at the highest gain: $peak")
            assertTrue("$tool $peak", peak < 1f)
        }
    }

    @Test
    fun `the gain glides`() {
        val gain = SteadyGain(48_000)
        val block = FloatArray(4_800) { 0.01f }
        gain.apply(block, 2f)
        assertEquals(0.02f, block[0], 0.0001f)
        block.fill(0.01f)
        gain.apply(block, 10f)
        assertTrue(block[0] < 0.021f)
        assertEquals(0.1f, block.last(), 0.001f)
    }
}
