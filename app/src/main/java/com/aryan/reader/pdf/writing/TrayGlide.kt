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
import androidx.compose.runtime.derivedStateOf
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
    val pose: TrayPose,
    /** The tool in hand. It stays in sight through every change. */
    val lead: TrayItem? = null,
    val leadPose: TrayPose = pose,
    /** How much of the other items shows. */
    val othersAlpha: Float = 1f,
) {
    fun poseOf(item: TrayItem): TrayPose = if (item == lead) leadPose else pose
    fun alphaOf(item: TrayItem): Float = if (item == lead) 1f else othersAlpha

    fun moved(by: Offset) =
        ShownTray(bounds.translate(by), centers.mapValues { it.value + by }, pose, lead, leadPose, othersAlpha)
}

/** [turn] is how far pens are turned, in degrees; [side] is 1 on the sides, where slots are square. */
internal data class TrayPose(val turn: Float, val side: Float)

private val TrayEdge.turn: Float
    get() = when (this) {
        TrayEdge.BOTTOM -> 0f
        TrayEdge.LEFT -> 90f
        TrayEdge.TOP -> 180f
        TrayEdge.RIGHT -> -90f
    }

internal fun TrayGeometry.shown(lead: TrayItem? = null) = ShownTray(
    bounds = bounds,
    centers = slots.mapValues { bounds.topLeft + it.value.center },
    pose = TrayPose(edge.turn, if (edge.isSide) 1f else 0f),
    lead = lead,
)

/** When the old order has faded out, and when the new one is fully there. */
private const val SWAP = 0.4f
private const val SETTLED = 0.9f

/**
 * Everything glides from where it is, so a change halfway through another one never jumps.
 *
 * On another edge the buttons stand in another order, and would pass over each other on their way.
 * So there only the tray and the tool in hand travel; the rest fades out in its old order and back
 * in in the new one.
 */
internal fun trayBetween(from: ShownTray, to: ShownTray, progress: Float): ShownTray {
    if (progress >= 1f) return to
    val bounds = lerp(from.bounds, to.bounds, progress)
    val leadPose = poseBetween(from.poseOf(to.lead ?: TrayItem.Grip), to.leadPose, progress)
    val keepsOrder = from.pose == to.pose && from.othersAlpha >= 1f
    val centers = to.centers.mapValues { (item, end) ->
        when {
            // A button that was not there before appears in its place in the moving tray.
            keepsOrder -> lerp(from.centers[item] ?: (from.bounds.center + (end - to.bounds.center)), end, progress)
            item == to.lead -> lerp(from.centers[item] ?: from.bounds.center, end, progress)
            progress < SWAP -> (from.centers[item] ?: from.bounds.center).within(from.bounds, bounds)
            else -> end.within(to.bounds, bounds)
        }
    }
    return when {
        keepsOrder -> ShownTray(bounds, centers, to.pose, to.lead, leadPose)
        progress < SWAP -> ShownTray(bounds, centers, from.pose, to.lead, leadPose, from.othersAlpha * (1f - progress / SWAP))
        else -> {
            val alpha = ((progress - SWAP) / (SETTLED - SWAP)).coerceIn(0f, 1f)
            ShownTray(bounds, centers, to.pose, to.lead, leadPose, alpha)
        }
    }
}

/** The same place in a tray that is changing its size. */
private fun Offset.within(old: Rect, new: Rect): Offset = Offset(
    new.left + (x - old.left) / old.width * new.width,
    new.top + (y - old.top) / old.height * new.height,
)

private fun poseBetween(from: TrayPose, to: TrayPose, progress: Float) = TrayPose(
    turn = from.turn + shortestTurn(to.turn - from.turn) * progress,
    side = lerp(from.side, to.side, progress),
)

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
    var lead: TrayItem? by mutableStateOf(null)
    var target by mutableStateOf(start)
        private set
    var drag by mutableStateOf(Offset.Zero)

    private val moment: ShownTray by derivedStateOf {
        trayBetween(from, target.shown(lead), progress.value).let { if (drag == Offset.Zero) it else it.moved(drag) }
    }

    /** Read it while placing or drawing, not while composing. */
    fun now(): ShownTray = moment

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
