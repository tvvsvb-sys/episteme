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

import androidx.compose.ui.geometry.Offset
import kotlin.math.abs

/** A finger on the page that is neither the resting hand nor drawing. */
internal data class PageTouch(val id: Long, val position: Offset)

/** What the page does at the moment. Read again for every event. */
internal data class PageGestureRules(
    val isZoomLocked: Boolean,
    /** Full screen: a single finger moves nothing. */
    val isHeld: Boolean,
    /** A single finger may move a zoomed page. */
    val mayPanWithOneFinger: Boolean,
    val isZoomed: Boolean,
)

internal sealed interface PageGestureStep {
    /** The page follows from here on. */
    data class Begin(val at: Offset) : PageGestureStep
    data class Move(val stretch: Float, val from: Offset, val to: Offset) : PageGestureStep

    /** [velocity] is in pixels per millisecond. */
    data class End(val at: Offset, val velocity: Offset) : PageGestureStep

    /** The fingers went towards [direction]: 1 is right, -1 is left. */
    data class Swipe(val direction: Int) : PageGestureStep

    /** Somebody tries to pinch a locked page. */
    data object ZoomIsLocked : PageGestureStep
}

/**
 * Tells swipes, pinches and drags apart. Knows nothing about pages: it gets the fingers on the page
 * and says what they mean. Both fingers of an event are read together, because a swipe seen one
 * finger at a time looks like a pinch.
 */
internal class PageNavigator(private val density: Float, private val touchSlop: Float) {
    private enum class Mode { IDLE, ONE_DOWN, PAN, TWO_DOWN, PINCH, SWIPE, DONE }

    private var mode = Mode.IDLE
    private var ids = emptySet<Long>()
    private var startMiddle = Offset.Zero
    private var startSpan = 1f
    private var hasToldLocked = false

    private var lastMiddle = Offset.Zero
    private var lastMillis = 0L
    private var velocity = Offset.Zero

    /** The gesture belongs to the page as a whole; nothing below may react to these fingers. */
    val ownsFingers: Boolean get() = mode != Mode.IDLE && mode != Mode.ONE_DOWN

    /** Two fingers always win over what one of them began; one finger waits for the page. */
    fun onTouches(touches: List<PageTouch>, millis: Long, rules: PageGestureRules, isTaken: Boolean = false): List<PageGestureStep> {
        val steps = mutableListOf<PageGestureStep>()
        val now = touches.map { it.id }.toSet()
        if (now != ids) {
            // A finger more or less is a new gesture: measured from here, nothing can jump.
            if (mode == Mode.PAN || mode == Mode.PINCH) steps += finish(millis)
            begin(touches, millis)
            ids = now
        }
        if (touches.isEmpty()) return steps
        val middle = touches.middle
        when (mode) {
            Mode.ONE_DOWN -> if (isTaken || !rules.canPan) {
                if (isTaken) mode = Mode.DONE
            } else if ((middle - startMiddle).getDistance() > touchSlop) {
                steps += follow(Mode.PAN, middle, 1f, millis)
            }
            Mode.TWO_DOWN -> decide(middle, touches.span, millis, rules)?.let { steps += it }
            Mode.SWIPE -> decideSwipe(middle, touches.span)?.let { steps += it }
            Mode.PAN, Mode.PINCH -> {
                measureSpeed(middle, millis)
                val stretch = if (mode == Mode.PINCH) touches.span / startSpan else 1f
                steps += PageGestureStep.Move(stretch, startMiddle, middle)
            }
            Mode.IDLE, Mode.DONE -> Unit
        }
        return steps
    }

    /** The pen or a drawing finger took over: the page stays where it is. */
    fun cancel(): List<PageGestureStep> {
        val wasMoving = mode == Mode.PAN || mode == Mode.PINCH
        mode = Mode.IDLE
        ids = emptySet()
        return if (wasMoving) listOf(PageGestureStep.End(lastMiddle, Offset.Zero)) else emptyList()
    }

    private val PageGestureRules.canPan get() = mayPanWithOneFinger && isZoomed && !isZoomLocked && !isHeld

    private fun begin(touches: List<PageTouch>, millis: Long) {
        val wasTwoFingers = ids.size >= 2
        mode = when (touches.size) {
            0 -> Mode.IDLE
            // The finger that stays after a pinch is on its way up.
            1 -> if (wasTwoFingers || (ids.isEmpty().not() && mode == Mode.DONE)) Mode.DONE else Mode.ONE_DOWN
            2 -> if (ids.size > 2) Mode.DONE else Mode.TWO_DOWN
            else -> Mode.DONE
        }
        if (touches.isEmpty()) {
            hasToldLocked = false
            return
        }
        startMiddle = touches.middle
        startSpan = touches.span
        lastMiddle = startMiddle
        lastMillis = millis
        velocity = Offset.Zero
    }

    private fun decide(middle: Offset, span: Float, millis: Long, rules: PageGestureRules): List<PageGestureStep>? {
        val moved = middle - startMiddle
        val spread = abs(span - startSpan)
        val isSideways = abs(moved.x) > 12f * density && abs(moved.x) > abs(moved.y) * 1.5f && abs(moved.x) > spread
        if (rules.isZoomLocked) {
            if (isSideways) mode = Mode.SWIPE
            if (spread > 60f * density && spread > moved.getDistance() && !hasToldLocked) {
                hasToldLocked = true
                return listOf(PageGestureStep.ZoomIsLocked)
            }
            return null
        }
        if (spread > 12f * density && spread > moved.getDistance()) return follow(Mode.PINCH, middle, span, millis)
        if (rules.isZoomed) {
            return if (moved.getDistance() > 6f * density) follow(Mode.PINCH, middle, span, millis) else null
        }
        if (isSideways) mode = Mode.SWIPE
        return null
    }

    private fun decideSwipe(middle: Offset, span: Float): PageGestureStep? {
        val moved = middle.x - startMiddle.x
        if (abs(moved) < SWIPE_DISTANCE * density || abs(span - startSpan) > abs(moved)) return null
        mode = Mode.DONE
        return PageGestureStep.Swipe(if (moved > 0f) 1 else -1)
    }

    /** Starts from where the fingers are now, so the distance it took to decide causes no jump. */
    private fun follow(mode: Mode, middle: Offset, span: Float, millis: Long): List<PageGestureStep> {
        this.mode = mode
        startMiddle = middle
        startSpan = span
        lastMiddle = middle
        lastMillis = millis
        velocity = Offset.Zero
        return listOf(PageGestureStep.Begin(middle))
    }

    private fun measureSpeed(middle: Offset, millis: Long) {
        if (millis <= lastMillis) return
        velocity = velocity * 0.6f + (middle - lastMiddle) / (millis - lastMillis).toFloat() * 0.4f
        lastMiddle = middle
        lastMillis = millis
    }

    private fun finish(millis: Long): PageGestureStep {
        val isResting = millis - lastMillis > REST_MILLIS
        return PageGestureStep.End(lastMiddle, if (isResting) Offset.Zero else velocity)
    }

    private val List<PageTouch>.middle: Offset
        get() = fold(Offset.Zero) { sum, touch -> sum + touch.position } / size.toFloat()

    private val List<PageTouch>.span: Float
        get() = if (size < 2) 1f else (this[0].position - this[1].position).getDistance().coerceAtLeast(1f)

    private companion object {
        const val SWIPE_DISTANCE = 48f
        const val REST_MILLIS = 90L
    }
}
