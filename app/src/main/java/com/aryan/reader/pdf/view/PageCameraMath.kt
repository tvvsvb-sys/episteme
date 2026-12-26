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
package com.aryan.reader.pdf.view

import androidx.compose.runtime.Immutable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sign
import kotlin.math.sqrt

/*
 * The camera over one page or one two-page spread.
 *
 * Pages are laid out once, as large as the whole reader area allows. What the reader sees is that
 * layout scaled around the middle of the area and then moved. Leaving room for the bars, growing
 * to full screen and zooming are all the same transform, so none of them lays out or renders a page
 * again, and ink is mapped through one place.
 */

/** Scales around the middle of the area, then moves by [offset]. */
@Immutable
internal data class PageTransform(val scale: Float, val offset: Offset) {
    /** Where a point of the layout is on screen. */
    fun toScreen(point: Offset, area: Size): Offset {
        val middle = Offset(area.width / 2f, area.height / 2f)
        return (point - middle) * scale + middle + offset
    }

    fun toLayout(screen: Offset, area: Size): Offset {
        val middle = Offset(area.width / 2f, area.height / 2f)
        return (screen - middle - offset) / scale + middle
    }
}

/** What the bars take while the page is not in full screen, and the margin at the sides. */
@Immutable
internal data class PageInsets(val top: Float = 0f, val bottom: Float = 0f, val side: Float = 0f)

/** Zoom relative to the fitted page, and the pan that goes with it. */
@Immutable
internal data class PageZoom(val zoom: Float = 1f, val pan: Offset = Offset.Zero)

/**
 * [content] is the size of the laid out page or spread, centred in [area].
 * [fullness] goes from 0, between the bars, to 1, full screen.
 */
@Immutable
internal data class PageSpace(
    val area: Size,
    val content: Size,
    val insets: PageInsets,
    val fullness: Float = 0f,
) {
    /** The fitted page, before any zoom. */
    val fit: PageTransform
        get() {
            if (!isUsable) return PageTransform(1f, Offset.Zero)
            val now = insetsNow
            val room = Size(area.width - 2 * now.side, area.height - now.top - now.bottom)
            val rest = minOf(
                (area.width - 2 * insets.side) / content.width,
                (area.height - insets.top - insets.bottom) / content.height,
                1f,
            ).coerceAtLeast(MIN_FIT)
            val scale = rest + (1f - rest) * fullness
            return PageTransform(scale, Offset(0f, now.top + room.height / 2f - area.height / 2f))
        }

    private val isUsable get() = area.width > 0f && area.height > 0f && content.width > 0f && content.height > 0f
    private val insetsNow: PageInsets
        get() = (1f - fullness).let { PageInsets(insets.top * it, insets.bottom * it, insets.side * it) }

    fun transform(state: PageZoom): PageTransform =
        fit.let { PageTransform(it.scale * state.zoom, it.offset * state.zoom + state.pan) }

    /** The state that shows exactly [transform]. */
    fun stateFor(transform: PageTransform): PageZoom {
        val zoom = transform.scale / fit.scale
        return PageZoom(zoom, transform.offset - fit.offset * zoom)
    }

    /** How far the page may be moved at [zoom] without leaving a gap beside it. */
    fun panRange(zoom: Float): PanRange {
        if (!isUsable) return PanRange(0f..0f, 0f..0f)
        val now = insetsNow
        val base = fit
        val halfWidth = content.width * base.scale * zoom / 2f
        val halfHeight = content.height * base.scale * zoom / 2f
        return PanRange(
            x = axisRange(area.width, now.side, now.side, halfWidth, base.offset.x * zoom),
            y = axisRange(area.height, now.top, now.bottom, halfHeight, base.offset.y * zoom),
        )
    }

    private fun axisRange(length: Float, before: Float, after: Float, half: Float, base: Float): ClosedFloatingPointRange<Float> {
        val low = length / 2f - after - half
        val high = before - length / 2f + half
        // Smaller than its room, the page stays in the middle of it.
        if (low >= high) return ((low + high) / 2f - base).let { it..it }
        return (low - base)..(high - base)
    }

    /** Zooms so that what is under [focus] stays there, within the limits. */
    fun zoomedTo(state: PageZoom, zoom: Float, focus: Offset, glide: Offset = Offset.Zero): PageZoom {
        val limited = zoom.coerceIn(1f, MAX_PAGE_ZOOM).let { if (it < SNAP_TO_FIT) 1f else it }
        val moved = panKeeping(state, limited, focus) + glide
        return PageZoom(limited, panRange(limited).limit(moved))
    }

    /** The pan that keeps the point under [focus] in place while the zoom changes. */
    fun panKeeping(state: PageZoom, zoom: Float, focus: Offset): Offset {
        val fromMiddle = focus - Offset(area.width / 2f, area.height / 2f)
        return fromMiddle - (fromMiddle - state.pan) * (zoom / state.zoom)
    }

    /** A pinch or drag that began at [start] with the fingers around [from]. Gives way softly at the limits. */
    fun dragged(start: PageZoom, stretch: Float, from: Offset, to: Offset, giveWay: Float): PageZoom {
        val zoom = softZoom(start.zoom * stretch)
        val pan = panKeeping(start, zoom, from) + (to - from)
        return PageZoom(zoom, panRange(zoom.coerceAtLeast(1f)).soften(pan, giveWay))
    }

    companion object {
        private const val MIN_FIT = 0.2f
        const val MAX_PAGE_ZOOM = 5f

        /** Letting go below this returns to the fitted page. */
        private const val SNAP_TO_FIT = 1.04f

        fun softZoom(zoom: Float): Float = when {
            zoom < 1f -> 1f - (1f - zoom) * 0.3f
            zoom > MAX_PAGE_ZOOM -> MAX_PAGE_ZOOM + (zoom - MAX_PAGE_ZOOM) * 0.2f
            else -> zoom
        }
    }
}

internal data class PanRange(val x: ClosedFloatingPointRange<Float>, val y: ClosedFloatingPointRange<Float>) {
    fun limit(pan: Offset) = Offset(pan.x.coerceIn(x), pan.y.coerceIn(y))
    fun soften(pan: Offset, giveWay: Float) = Offset(soft(pan.x, x, giveWay), soft(pan.y, y, giveWay))

    /** Past the limit the page follows less and less, and never further than [giveWay]. */
    private fun soft(value: Float, range: ClosedFloatingPointRange<Float>, giveWay: Float): Float {
        val limited = value.coerceIn(range)
        val over = value - limited
        return limited + sign(over) * giveWay * (1f - 1f / (abs(over) / (2f * giveWay) + 1f))
    }
}

/** One critically damped spring: it reaches [target] without ever swinging past it from rest. */
internal class CalmSpring(var value: Float, private val stiffness: Float) {
    var target = value
        private set
    private var velocity = 0f

    fun aim(target: Float, velocity: Float = 0f) {
        this.target = target
        this.velocity = velocity
    }

    fun step(seconds: Float) {
        val w = sqrt(stiffness)
        val away = value - target
        val b = velocity + w * away
        val decay = exp(-w * seconds)
        value = target + (away + b * seconds) * decay
        velocity = (b - w * (away + b * seconds)) * decay
    }

    fun isNearTarget(distance: Float): Boolean = abs(value - target) < distance && abs(velocity) < distance * 30f
}
