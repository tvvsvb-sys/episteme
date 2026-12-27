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
package com.aryan.reader.pdf.writing

import androidx.compose.ui.geometry.Offset

internal class TapTouch(val id: Long, val position: Offset, val isPressed: Boolean)

private const val MAX_TAP_MILLIS = 350L

/** Recognises three fingers that touch and lift together without moving: the way to undo without a button. */
internal class ThreeFingerTap {
    private val starts = mutableMapOf<Long, Offset>()
    private var startMillis = 0L
    private var isPossible = true

    /** Takes every touch event of the page. True once, when the last finger of such a tap lifts. */
    fun onEvent(touches: List<TapTouch>, timeMillis: Long, slop: Float): Boolean {
        for (touch in touches) {
            if (!touch.isPressed) continue
            if (starts.isEmpty()) {
                startMillis = timeMillis
                isPossible = true
            }
            val start = starts.getOrPut(touch.id) { touch.position }
            if ((touch.position - start).getDistance() > slop) isPossible = false
        }
        if (starts.isEmpty() || touches.any { it.isPressed }) return false
        val isTap = isPossible && starts.size == 3 && timeMillis - startMillis <= MAX_TAP_MILLIS
        starts.clear()
        return isTap
    }
}
