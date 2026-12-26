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

/** Audio-thread side: polls a [PenStrokeTracker] and renders what it finds. No Android types. */
class PenSoundRenderer(
    private val tracker: PenStrokeTracker,
    sampleRate: Int,
    private val synth: PenSoundSynth = PenSoundSynth(sampleRate)
) {
    private var heardTaps = tracker.tapCount

    val isSilent: Boolean get() = synth.isSilent

    /** True when the nib landed since the last [render]. */
    val hasNewTap: Boolean get() = tracker.tapCount != heardTaps

    /** Forgets landings that happened while nothing could be heard. */
    fun skipTaps() {
        heardTaps = tracker.tapCount
    }

    fun render(out: FloatArray, frames: Int, nowNanos: Long, volume: Float) {
        // Muted: let the current sound die, but let nothing new in under its fade.
        val audible = volume > 0f
        val taps = tracker.tapCount
        val tool = tracker.tool
        if (taps != heardTaps) {
            heardTaps = taps
            if (audible) synth.tap(tool)
        }
        if (audible) {
            synth.render(out, frames, tool, tracker.speedAt(nowNanos), volume, tracker.heading)
        } else {
            synth.render(out, frames, tool, 0f, 0f)
        }
    }
}
