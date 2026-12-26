package com.aryan.reader.shared.pdf

import kotlin.math.exp
import kotlin.math.round

/** Samples on each side of a point that take part in smoothing it. */
const val SHARED_PDF_INK_SMOOTHING_HALF_WINDOW = 4

private const val SMOOTHING_WIDTH_MS = 27.0

/**
 * Removes digitizer jitter from stylus samples while the stroke is being drawn.
 *
 * Each point is replaced by a quadratic fitted to the samples around it
 * (Savitzky-Golay for uneven sample times). The window is centred, so curves
 * and corners are not cut the way trailing filters cut them, and it shrinks to
 * nothing at the newest sample, so ink always reaches the pen tip. A point
 * settles once [SHARED_PDF_INK_SMOOTHING_HALF_WINDOW] later samples arrive.
 *
 * What is on screen when the pen lifts is exactly what gets saved: nothing is
 * recalculated afterwards. Work per sample is constant and allocation-free.
 *
 * The method and its two constants come from `scripts/ink-benchmark`.
 */
class SharedPdfInkSmoother {
    /** Curve applied to the smoothed pressure. Set it before a stroke starts. */
    var sensitivity: SharedPdfPressureSensitivity? = null

    private val half = SHARED_PDF_INK_SMOOTHING_HALF_WINDOW
    private val capacity = 2 * half + 1
    private val x = DoubleArray(capacity)
    private val y = DoubleArray(capacity)
    private val p = DoubleArray(capacity)
    private val t = LongArray(capacity)
    private var total = 0

    /** Points at the end of the stroke that the last [add] placed or moved. */
    var revisedCount = 0
        private set
    private val outX = FloatArray(half + 1)
    private val outY = FloatArray(half + 1)
    private val outP = FloatArray(half + 1)

    fun reset() {
        total = 0
        revisedCount = 0
    }

    fun add(sampleX: Float, sampleY: Float, timestamp: Long, pressure: Float) {
        val slot = total % capacity
        x[slot] = sampleX.toDouble()
        y[slot] = sampleY.toDouble()
        p[slot] = pressure.toDouble()
        t[slot] = timestamp
        total++
        revisedCount = minOf(total, half + 1)
        for (age in 0 until revisedCount) settle(age)
    }

    /** Smoothed values, [age] samples back from the newest (0 is the pen tip). */
    fun x(age: Int): Float = outX[age]
    fun y(age: Int): Float = outY[age]
    fun pressure(age: Int): Float = outP[age]

    private fun settle(age: Int) {
        val center = total - 1 - age
        val reach = minOf(age, center)
        val c = center % capacity
        var sx = x[c]
        var sy = y[c]
        var sp = p[c]
        if (reach >= 2) {
            var s0 = 0.0; var s1 = 0.0; var s2 = 0.0; var s3 = 0.0; var s4 = 0.0
            var x0 = 0.0; var x1 = 0.0; var x2 = 0.0
            var y0 = 0.0; var y1 = 0.0; var y2 = 0.0
            var p0 = 0.0; var p1 = 0.0; var p2 = 0.0
            for (i in center - reach..center + reach) {
                val k = i % capacity
                val d = (t[k] - t[c]) / SMOOTHING_WIDTH_MS
                val w = exp(-0.5 * d * d)
                val wd = w * d
                val wd2 = wd * d
                s0 += w; s1 += wd; s2 += wd2; s3 += wd2 * d; s4 += wd2 * d * d
                x0 += w * x[k]; x1 += wd * x[k]; x2 += wd2 * x[k]
                y0 += w * y[k]; y1 += wd * y[k]; y2 += wd2 * y[k]
                p0 += w * p[k]; p1 += wd * p[k]; p2 += wd2 * p[k]
            }
            val c0 = s2 * s4 - s3 * s3
            val c1 = s2 * s3 - s1 * s4
            val c2 = s1 * s3 - s2 * s2
            val det = s0 * c0 + s1 * c1 + s2 * c2
            // Samples stamped with one shared time cannot be fitted; leave them as they came.
            if (det > 1e-9) {
                sx = (c0 * x0 + c1 * x1 + c2 * x2) / det
                sy = (c0 * y0 + c1 * y1 + c2 * y2) / det
                sp = (c0 * p0 + c1 * p1 + c2 * p2) / det
            }
        }
        outX[age] = sx.coerceIn(0.0, 1.0).savedPrecision(100_000.0)
        outY[age] = sy.coerceIn(0.0, 1.0).savedPrecision(100_000.0)
        val weight = sensitivity?.let { sharedPdfPressureResponse(sp.toFloat().coerceAtLeast(0f), it).toDouble() } ?: sp
        outP[age] = weight.coerceIn(0.0, 1.0).savedPrecision(1_000.0)
    }

    /** The precision ink is saved with, so a reloaded stroke is identical to the live one. */
    private fun Double.savedPrecision(steps: Double): Float = (round(this * steps) / steps).toFloat()
}
