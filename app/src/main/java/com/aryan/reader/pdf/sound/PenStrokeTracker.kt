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

/** Speed below this is hand tremor or digitiser jitter, not writing. */
private const val REST_SPEED_DP = 8f

/** Speed at which the sound stops getting louder; a brisk stroke on a tablet. */
private const val FULL_SPEED_DP = 1500f

private const val SPEED_SMOOTHING_MS = 18f

/** Samples closer than this are merged: event times are whole milliseconds. */
private const val MIN_SPEED_INTERVAL_MS = 4L

/** Longer than the gap between two delivered event batches, short enough to hear as "stopped". */
private const val REST_TIMEOUT_NANOS = 60_000_000L

/** A page-edge split ends and restarts the stroke in the same input event. */
private const val SPLIT_WINDOW_NANOS = 8_000_000L

private fun speedFraction(speedDp: Float): Float =
    if (speedDp > REST_SPEED_DP) {
        ((speedDp - REST_SPEED_DP) / (FULL_SPEED_DP - REST_SPEED_DP)).coerceAtMost(1f)
    } else {
        0f
    }

/** Amplitude 0..1 for a stroke speed in dp per second. */
fun penSoundLoudness(speedDp: Float): Float {
    val fraction = speedFraction(speedDp)
    return sqrt(fraction) * (0.3f + 0.7f * sqrt(fraction))
}

/** Tone 0 (dull) .. 1 (bright) for a stroke speed in dp per second. */
fun penSoundBrightness(speedDp: Float): Float = sqrt(speedFraction(speedDp))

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
    var tool: PenSoundTool = PenSoundTool.PEN
        private set

    /** Rises by one each time the nib lands. */
    @Volatile
    var tapCount: Int = 0
        private set

    @Volatile
    private var active = false

    @Volatile
    private var speedDp = 0f

    /** Smoothed direction of travel: -1 is up and left, 1 is down and right. Safe from any thread. */
    @Volatile
    var heading = 0f
        private set

    @Volatile
    private var lastMotionNanos = 0L

    // UI thread only.
    private var endedNanos = 0L
    private var canContinue = false
    private var hasSample = false
    private var lastX = 0f
    private var lastY = 0f
    private var pendingDistance = 0f
    private var pendingAdvance = 0f
    private var measuredFromMillis = 0L

    /**
     * The nib landed. A call that directly follows [end], or that arrives while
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
            heading = 0f
            hasSample = false
            pendingDistance = 0f
            pendingAdvance = 0f
            lastMotionNanos = nowNanos
            @Suppress("NonAtomicVolatileUpdate") // Only the UI thread writes it.
            tapCount++
        }
        active = true
    }

    /** One pointer sample, in screen pixels, with its event time. */
    fun move(xPx: Float, yPx: Float, eventTimeMillis: Long, nowNanos: Long) {
        if (!active || !xPx.isFinite() || !yPx.isFinite()) return
        if (!hasSample || eventTimeMillis < measuredFromMillis) {
            hasSample = true
            pendingDistance = 0f
            pendingAdvance = 0f
            measuredFromMillis = eventTimeMillis
        } else {
            val dx = xPx - lastX
            val dy = yPx - lastY
            pendingDistance += sqrt(dx * dx + dy * dy) / pxPerDp
            pendingAdvance += (0.8f * dx + 0.6f * dy) / pxPerDp
            val elapsed = eventTimeMillis - measuredFromMillis
            if (elapsed >= MIN_SPEED_INTERVAL_MS) {
                val measured = pendingDistance * 1000f / elapsed
                val weight = elapsed / (elapsed + SPEED_SMOOTHING_MS)
                speedDp += (measured - speedDp) * weight
                if (pendingDistance > 0f) heading += (pendingAdvance / pendingDistance - heading) * weight
                pendingDistance = 0f
                pendingAdvance = 0f
                measuredFromMillis = eventTimeMillis
            }
        }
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
