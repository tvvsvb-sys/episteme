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

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sqrt

private const val SLICE_SECONDS = 0.02f
private const val GRAIN_SECONDS = 0.08f
private const val VOICES = 4

/**
 * A short recording of continuous rubbing, indexed so that quiet (slow) and
 * loud (fast) moments can be picked by speed. Build it off the UI thread.
 */
class PaperRecording(internal val samples: FloatArray, internal val sampleRate: Int) {
    internal val grainFrames = (GRAIN_SECONDS * sampleRate).toInt()
    private val sliceFrames = (SLICE_SECONDS * sampleRate).toInt()

    /** Start of every usable grain, from the quietest to the loudest. */
    internal val starts: IntArray

    /** Brings each grain most of the way to a common level of one; loudness is the synth's job. */
    internal val gains: FloatArray

    init {
        val count = (samples.size - grainFrames - 2) / sliceFrames
        require(count >= 2 * VOICES) { "Recording too short: ${samples.size} frames" }
        val levels = FloatArray(count) { slice ->
            var energy = 0f
            for (i in slice * sliceFrames until slice * sliceFrames + grainFrames) energy += samples[i] * samples[i]
            sqrt(energy / grainFrames).coerceAtLeast(1e-6f)
        }
        val order = levels.indices.sortedBy { levels[it] }
        val middle = levels[order[count / 2]]
        starts = IntArray(count) { order[it] * sliceFrames }
        gains = FloatArray(count) {
            val relative = levels[order[it]] / middle
            relative.pow(-0.7f).coerceIn(0.4f, 2f) / middle
        }
    }
}

/**
 * Endless rubbing from a [PaperRecording]: overlapping grains, each starting at
 * a random place that suits the speed, so no stretch is ever heard as a loop.
 */
internal class RecordingGrains(
    private val recording: PaperRecording,
    outputRate: Float,
    private val chance: NoiseSource
) {
    private val step = recording.sampleRate / outputRate
    private val length = (GRAIN_SECONDS * outputRate).toInt() / VOICES * VOICES
    private val hop = length / VOICES

    // Squared windows of four overlapping grains add up to one.
    private val window = FloatArray(length) {
        (0.5f - 0.5f * cos(2f * PI.toFloat() * it / length)) / sqrt(1.5f)
    }
    private val start = IntArray(VOICES)
    private val gain = FloatArray(VOICES)
    private val recent = IntArray(VOICES * 2) { -1 }
    private var recentAt = 0
    private var clock = 0
    private var primed = false

    /** The next sample at roughly unit level; [brightness] 0..1 picks slow or fast passages. */
    fun next(brightness: Float): Float {
        if (!primed) {
            primed = true
            for (voice in 0 until VOICES) choose(voice, brightness)
        }
        var sum = 0f
        for (voice in 0 until VOICES) {
            var age = clock - voice * hop
            if (age < 0) age += length
            if (age == 0) choose(voice, brightness)
            val position = age * step
            val whole = position.toInt()
            val at = start[voice] + whole
            val a = recording.samples[at]
            val b = recording.samples[at + 1]
            sum += (a + (b - a) * (position - whole)) * window[age] * gain[voice]
        }
        clock++
        if (clock == length) clock = 0
        return sum
    }

    private fun choose(voice: Int, brightness: Float) {
        val count = recording.starts.size
        var pick = 0
        // A few tries are enough to avoid the grains that are still sounding.
        for (attempt in 0 until 6) {
            val centre = 0.25f + 0.5f * brightness
            pick = ((centre + 0.25f * chance.next()) * (count - 1)).toInt().coerceIn(0, count - 1)
            if (isFresh(pick)) break
        }
        recent[recentAt] = pick
        recentAt = (recentAt + 1) % recent.size
        start[voice] = recording.starts[pick]
        gain[voice] = recording.gains[pick]
    }

    private fun isFresh(pick: Int): Boolean {
        for (old in recent) {
            if (old >= 0 && abs(recording.starts[old] - recording.starts[pick]) < recording.grainFrames / 2) return false
        }
        return true
    }
}
