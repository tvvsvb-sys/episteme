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

import kotlin.math.pow

/** The most the pen is raised against a low media volume (32 dB); more would reach full scale and distort. */
internal const val MAX_STEADY_GAIN = 40f

/**
 * What to multiply the pen by so that a media volume of [mediaDb] decibels (0 at the top, negative
 * below) leaves it as loud as at the top. A real pen does not follow the volume keys either.
 */
internal fun steadyPenGain(mediaDb: Float): Float =
    if (mediaDb.isFinite()) 10f.pow(-mediaDb / 20f).coerceIn(1f, MAX_STEADY_GAIN) else 1f

/** Android's usual speaker curve in decibels, for devices that cannot be asked. [share] is 0..1 of the top volume. */
internal fun usualMediaDb(share: Float): Float {
    val points = floatArrayOf(0.01f, -58f, 0.2f, -40f, 0.6f, -17f, 1f, 0f)
    val at = share.coerceIn(points[0], 1f)
    var i = 0
    while (i < points.size - 4 && at > points[i + 2]) i += 2
    return points[i + 1] + (points[i + 3] - points[i + 1]) * (at - points[i]) / (points[i + 2] - points[i])
}

/** Multiplies [block] by a gain that glides to its target, so a volume key press does not click. */
internal class SteadyGain(sampleRate: Int) {
    private val step = 1f / (0.005f * sampleRate)
    private var gain = 0f

    fun apply(block: FloatArray, target: Float) {
        if (gain == 0f) gain = target
        for (i in block.indices) {
            gain += (target - gain) * step
            block[i] = (block[i] * gain).coerceIn(-1f, 1f)
        }
    }
}
