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

import java.util.concurrent.atomic.AtomicIntegerArray

/** One-shot requests from the UI thread to the audio thread, without locks or allocation. */
class PenSoundRequests {
    private val counts = AtomicIntegerArray(PenSoundEffect.entries.size)

    fun add(effect: PenSoundEffect) {
        counts.incrementAndGet(effect.ordinal)
    }

    internal fun count(effect: PenSoundEffect): Int = counts.get(effect.ordinal)
}

/** Audio-thread side: polls the stroke and the one-shot requests and renders what it finds. No Android types. */
class PenSoundRenderer(
    private val tracker: PenStrokeTracker,
    private val requests: PenSoundRequests,
    sampleRate: Int,
    private val synth: PenSoundSynth = PenSoundSynth(sampleRate)
) {
    private val effects = PenSoundEffect.entries.toTypedArray()
    private val heardEffects = IntArray(effects.size) { requests.count(effects[it]) }
    private var heardStrokes = tracker.strokeCount

    val isSilent: Boolean get() = synth.isSilent

    /** True when a stroke or one-shot has started since the last [render] or [skipNew]. */
    val hasNew: Boolean
        get() {
            if (tracker.strokeCount != heardStrokes) return true
            for (i in effects.indices) if (requests.count(effects[i]) != heardEffects[i]) return true
            return false
        }

    /** Forgets what started while nothing could be heard. */
    fun skipNew() {
        heardStrokes = tracker.strokeCount
        for (i in effects.indices) heardEffects[i] = requests.count(effects[i])
    }

    fun render(out: FloatArray, frames: Int, nowNanos: Long, volume: Float, roughness: Float = 1f) {
        // Muted: let the current sound die, but let nothing new in under its fade.
        val audible = volume > 0f
        heardStrokes = tracker.strokeCount
        for (i in effects.indices) {
            val count = requests.count(effects[i])
            if (count != heardEffects[i]) {
                heardEffects[i] = count
                if (audible) synth.play(effects[i])
            }
        }
        val speed = if (audible) tracker.speedAt(nowNanos) else 0f
        synth.render(out, frames, tracker.tool, speed, volume, roughness)
    }
}
