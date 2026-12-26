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

import kotlin.math.sqrt

/** Smaller movements are saved up rather than measured: digitiser jitter, not writing. */
private const val MIN_MOVE_DP = 0.35f

/** Stands in for the time between two samples that carry the same whole millisecond. */
private const val DEFAULT_INTERVAL_MS = 8L

/** Without a sample for this long the pen is resting. */
private const val REST_TIMEOUT_NANOS = 45_000_000L

/** A page-edge split ends and restarts the stroke in the same input event. */
private const val SPLIT_WINDOW_NANOS = 8_000_000L

/**
 * Turns pointer samples into the one speed value the audio thread needs.
 *
 * Written by the UI thread and read by the audio thread through volatile
 * fields, so neither ever waits for the other and nothing is allocated.
 * `nowNanos` is always [System.nanoTime] at the time of the call; event times
 * only measure speed, because a coalesced batch arrives all at once.
 */
class PenStrokeTracker(density: Float) {
    private val pxPerDp = if (density.isFinite() && density > 0f) density else 1f

    @Volatile
    var tool: PenSoundTool = PenSoundTool.BALLPOINT
        private set

    /** Rises by one with each new stroke. */
    @Volatile
    var strokeCount: Int = 0
        private set

    @Volatile
    private var active = false

    @Volatile
    private var speedDp = 0f

    @Volatile
    private var lastMotionNanos = 0L

    // UI thread only.
    private var endedNanos = 0L
    private var canContinue = false
    private var hasSample = false
    private var lastX = 0f
    private var lastY = 0f
    private var lastMillis = 0L

    /**
     * A new stroke. A call that directly follows [end], or that arrives while
     * the pen is still moving, continues the same stroke (page edge, barrel
     * button eraser) and only updates the tool.
     */
    fun start(tool: PenSoundTool, nowNanos: Long) {
        val continues = if (active) {
            hasSample && nowNanos - lastMotionNanos < REST_TIMEOUT_NANOS
        } else {
            canContinue && nowNanos - endedNanos < SPLIT_WINDOW_NANOS
        }
        this.tool = tool
        if (!continues) {
            speedDp = 0f
            hasSample = false
            lastMotionNanos = nowNanos
            @Suppress("NonAtomicVolatileUpdate") // Only the UI thread writes it.
            strokeCount++
        }
        active = true
    }

    /** One pointer sample, in screen pixels, with its event time. */
    fun move(xPx: Float, yPx: Float, eventTimeMillis: Long, nowNanos: Long) {
        if (!active || !xPx.isFinite() || !yPx.isFinite()) return
        if (hasSample && eventTimeMillis >= lastMillis) {
            val dx = xPx - lastX
            val dy = yPx - lastY
            val distance = sqrt(dx * dx + dy * dy) / pxPerDp
            if (distance < MIN_MOVE_DP) return
            val elapsed = (eventTimeMillis - lastMillis).takeIf { it > 0L } ?: DEFAULT_INTERVAL_MS
            // Left unsmoothed: the synthesiser glides towards every new value anyway.
            speedDp = distance * 1000f / elapsed
        }
        hasSample = true
        lastMillis = eventTimeMillis
        lastX = xPx
        lastY = yPx
        lastMotionNanos = nowNanos
    }

    fun end(nowNanos: Long) {
        if (!active) return
        active = false
        endedNanos = nowNanos
        canContinue = hasSample
    }

    /** Like [end], but whatever comes next is a new stroke. */
    @Suppress("UNUSED_PARAMETER")
    fun cancel(nowNanos: Long) {
        active = false
        canContinue = false
    }

    /** Current speed in dp per second; zero when lifted or resting. Safe from any thread. */
    fun speedAt(nowNanos: Long): Float =
        if (active && nowNanos - lastMotionNanos < REST_TIMEOUT_NANOS) speedDp else 0f
}
