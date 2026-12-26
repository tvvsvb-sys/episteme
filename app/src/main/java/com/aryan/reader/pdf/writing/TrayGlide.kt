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

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.util.lerp

/** The tray as it looks at one moment, in dp of the reader area. */
internal class ShownTray(
    val bounds: Rect,
    val centers: Map<TrayItem, Offset>,
    /** How far the pens are turned, in degrees. */
    val turn: Float,
    /** 1 on the sides, where slots are square. */
    val side: Float,
)

private val TrayEdge.turn: Float
    get() = when (this) {
        TrayEdge.BOTTOM -> 0f
        TrayEdge.LEFT -> 90f
        TrayEdge.TOP -> 180f
        TrayEdge.RIGHT -> -90f
    }

internal fun TrayGeometry.shown() = ShownTray(
    bounds = bounds,
    centers = slots.mapValues { bounds.topLeft + it.value.center },
    turn = edge.turn,
    side = if (edge.isSide) 1f else 0f,
)

/** Everything glides from where it is, so a change halfway through another one never jumps. */
internal fun trayBetween(from: ShownTray, to: ShownTray, progress: Float): ShownTray {
    if (progress >= 1f) return to
    val turn = from.turn + shortestTurn(to.turn - from.turn) * progress
    return ShownTray(
        bounds = lerp(from.bounds, to.bounds, progress),
        centers = to.centers.mapValues { (item, end) ->
            // A button that was not there before appears in its place in the moving tray.
            val start = from.centers[item] ?: (from.bounds.center + (end - to.bounds.center))
            lerp(start, end, progress)
        },
        turn = turn,
        side = lerp(from.side, to.side, progress),
    )
}

private fun shortestTurn(degrees: Float): Float = when {
    degrees > 180f -> degrees - 360f
    degrees < -180f -> degrees + 360f
    else -> degrees
}

/** Moves the tray between places, and follows the finger that drags it. */
@Stable
internal class TrayGlide(start: TrayGeometry) {
    private val progress = Animatable(1f)
    private var from by mutableStateOf(start.shown())
    var target by mutableStateOf(start)
        private set
    var drag by mutableStateOf(Offset.Zero)

    /** Read it while placing or drawing, not while composing. */
    fun now(): ShownTray {
        val shown = trayBetween(from, target.shown(), progress.value)
        if (drag == Offset.Zero) return shown
        return ShownTray(shown.bounds.translate(drag), shown.centers.mapValues { it.value + drag }, shown.turn, shown.side)
    }

    /** How much of the target's own details, such as its dividers, shows. */
    fun settled(): Float = progress.value.coerceIn(0f, 1f)

    suspend fun glideTo(geometry: TrayGeometry, spec: AnimationSpec<Float>) {
        if (geometry == target && drag == Offset.Zero) return
        from = now()
        target = geometry
        drag = Offset.Zero
        progress.snapTo(0f)
        progress.animateTo(1f, spec)
    }

    suspend fun jumpTo(geometry: TrayGeometry) {
        target = geometry
        drag = Offset.Zero
        progress.snapTo(1f)
    }
}
