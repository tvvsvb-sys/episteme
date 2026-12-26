package com.aryan.reader.inkbenchmark

import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/** Filtered positions. Trailing filters keep their last sample raw, so ink always reaches the pen tip. */
class Filtered(val x: DoubleArray, val y: DoubleArray)

class Candidate(val family: String, val label: String, val run: (t: DoubleArray, x: DoubleArray, y: DoubleArray) -> Filtered)

/** Published methods, written here from their descriptions; no third-party code. */
object InkFilters {
    fun none() = Candidate("none", "none") { _, x, y -> Filtered(x.copyOf(), y.copyOf()) }

    /** Average of the last [n] samples. */
    fun movingAverage(n: Int) = Candidate("moving average", "moving average n=$n") { _, x, y ->
        fun f(v: DoubleArray) = DoubleArray(v.size) { i -> val a = max(0, i - n + 1); (a..i).sumOf { v[it] } / (i - a + 1) }
        Filtered(f(x), f(y)).rawTip(x, y)
    }

    /** One Euro filter (Casiez, Roussel, Vogel 2012), with one speed for both axes. */
    fun oneEuro(minCutoff: Double, beta: Double, dCutoff: Double) =
        Candidate("One Euro", "One Euro fc=%.2f b=%.4f d=%.0f".format(minCutoff, beta, dCutoff)) { t, x, y ->
            val fx = x.copyOf(); val fy = y.copyOf()
            var dx = 0.0; var dy = 0.0
            fun alpha(fc: Double, dt: Double) = (2 * PI * fc * dt).let { it / (it + 1) }
            for (i in 1 until x.size) {
                val dt = max(1.0, t[i] - t[i - 1]) / 1000
                val ad = alpha(dCutoff, dt)
                dx += ad * ((x[i] - x[i - 1]) / dt - dx)
                dy += ad * ((y[i] - y[i - 1]) / dt - dy)
                val a = alpha(minCutoff + beta * hypot(dx, dy), dt)
                fx[i] = fx[i - 1] + a * (x[i] - fx[i - 1])
                fy[i] = fy[i - 1] + a * (y[i] - fy[i - 1])
            }
            Filtered(fx, fy).rawTip(x, y)
        }

    /** A mass pulled by the pen through a damped spring, the idea behind stroke modellers. */
    fun spring(omega: Double, zeta: Double) = Candidate("spring", "spring w=%.0f z=%.2f".format(omega, zeta)) { t, x, y ->
        val fx = x.copyOf(); val fy = y.copyOf()
        var vx = 0.0; var vy = 0.0; var px = x[0]; var py = y[0]
        for (i in 1 until x.size) {
            val dt = max(1.0, t[i] - t[i - 1]) / 1000
            val steps = (dt * omega * 4).toInt() + 1
            val h = dt / steps
            for (k in 1..steps) {
                val tx = x[i - 1] + (x[i] - x[i - 1]) * k / steps
                val ty = y[i - 1] + (y[i] - y[i - 1]) * k / steps
                vx += h * (omega * omega * (tx - px) - 2 * zeta * omega * vx)
                vy += h * (omega * omega * (ty - py) - 2 * zeta * omega * vy)
                px += h * vx; py += h * vy
            }
            fx[i] = px; fy[i] = py
        }
        Filtered(fx, fy).rawTip(x, y)
    }

    /** Constant-velocity Kalman filter; only the ratio of process to measurement noise matters. */
    fun kalman(q: Double) = Candidate("Kalman", "Kalman q=%.3g".format(q)) { t, x, y ->
        fun f(z: DoubleArray): DoubleArray {
            val out = z.copyOf()
            var pos = z[0]; var vel = 0.0
            var a = 1.0; var b = 0.0; var c = 1.0
            for (i in 1 until z.size) {
                val dt = max(1.0, t[i] - t[i - 1])
                pos += vel * dt
                a += dt * (2 * b + dt * c) + q * dt * dt * dt / 3
                b += dt * c + q * dt * dt / 2
                c += q * dt
                val s = a + 0.1
                val k0 = a / s; val k1 = b / s
                val r = z[i] - pos
                pos += k0 * r; vel += k1 * r
                c -= k1 * b; b *= 1 - k0; a *= 1 - k0
                out[i] = pos
            }
            return out
        }
        Filtered(f(x), f(y)).rawTip(x, y)
    }

    /**
     * Local least-squares fit around each sample (Savitzky-Golay for uneven times). The window
     * shrinks to nothing at both ends, so a point settles as the next [half] samples arrive.
     */
    fun centred(half: Int, widthMs: Double, degree: Int) =
        Candidate("centred fit", "centred deg=$degree k=$half w=%.0fms".format(widthMs)) { t, x, y ->
            val fx = x.copyOf(); val fy = y.copyOf()
            for (i in x.indices) {
                val h = min(half, min(i, x.lastIndex - i))
                if (h < degree) continue
                val s = DoubleArray(5); val bx = DoubleArray(3); val by = DoubleArray(3)
                for (k in i - h..i + h) {
                    val d = (t[k] - t[i]) / widthMs
                    var w = exp(-0.5 * d * d)
                    for (m in 0..4) { s[m] += w; if (m < 3) { bx[m] += w * x[k]; by[m] += w * y[k] }; w *= d }
                }
                val c0: Double; val c1: Double; val c2: Double
                if (degree == 1) { c0 = s[2]; c1 = -s[1]; c2 = 0.0 } else {
                    c0 = s[2] * s[4] - s[3] * s[3]; c1 = s[2] * s[3] - s[1] * s[4]; c2 = s[1] * s[3] - s[2] * s[2]
                }
                val det = s[0] * c0 + s[1] * c1 + s[2] * c2
                if (det > 1e-9) {
                    fx[i] = (c0 * bx[0] + c1 * bx[1] + c2 * bx[2]) / det
                    fy[i] = (c0 * by[0] + c1 * by[1] + c2 * by[2]) / det
                }
            }
            Filtered(fx, fy)
        }

    /**
     * Centred average whose window grows only while the ink inside stays within [tol] px of a
     * straight line: wide on slow or straight ink, narrow on curves and corners.
     */
    fun adaptive(maxHalf: Int, tol: Double) = Candidate("corner-aware window", "corner-aware k=$maxHalf tol=%.2f".format(tol)) { _, x, y ->
        val fx = x.copyOf(); val fy = y.copyOf()
        for (i in x.indices) {
            var sx = x[i]; var sy = y[i]
            for (h in 1..min(maxHalf, min(i, x.lastIndex - i))) {
                sx += x[i - h] + x[i + h]; sy += y[i - h] + y[i + h]
                val mx = sx / (2 * h + 1); val my = sy / (2 * h + 1)
                // How far the window's mean sits from its chord: the bend the average would cut off.
                if (hypot((x[i - h] + x[i + h]) / 2 - mx, (y[i - h] + y[i + h]) / 2 - my) > tol) break
                fx[i] = mx; fy[i] = my
            }
        }
        Filtered(fx, fy)
    }

    private fun Filtered.rawTip(rx: DoubleArray, ry: DoubleArray): Filtered {
        if (rx.size > 1) { x[x.lastIndex] = rx.last(); y[y.lastIndex] = ry.last() }
        return this
    }
}

/** Ways to join the filtered samples into a dense polyline (about 0.5 px steps). */
enum class Curve { LINES, QUADRATIC_MIDPOINT, CATMULL_ROM, CUBIC_LIMITED, CUBIC_LEAST_SQUARES }

object InkCurves {
    fun flatten(curve: Curve, x: DoubleArray, y: DoubleArray): Pair<DoubleArray, DoubleArray> {
        val ox = ArrayList<Double>(); val oy = ArrayList<Double>()
        val n = x.size
        ox += x[0]; oy += y[0]
        fun bezier(x0: Double, y0: Double, x1: Double, y1: Double, x2: Double, y2: Double, x3: Double, y3: Double) {
            val m = (hypot(x3 - x0, y3 - y0) * 2).toInt() + 1
            for (k in 1..m) {
                val u = k.toDouble() / m; val v = 1 - u
                ox += v * v * v * x0 + 3 * v * v * u * x1 + 3 * v * u * u * x2 + u * u * u * x3
                oy += v * v * v * y0 + 3 * v * v * u * y1 + 3 * v * u * u * y2 + u * u * u * y3
            }
        }
        when (curve) {
            Curve.LINES -> for (i in 1 until n) bezier(x[i - 1], y[i - 1], x[i - 1], y[i - 1], x[i], y[i], x[i], y[i])
            Curve.QUADRATIC_MIDPOINT -> {
                var px = x[0]; var py = y[0]
                for (i in 1 until n) {
                    val ex = if (i == n - 1) x[i] else (x[i] + x[i + 1]) / 2
                    val ey = if (i == n - 1) y[i] else (y[i] + y[i + 1]) / 2
                    bezier(px, py, px + (x[i] - px) * 2 / 3, py + (y[i] - py) * 2 / 3, ex + (x[i] - ex) * 2 / 3, ey + (y[i] - ey) * 2 / 3, ex, ey)
                    px = ex; py = ey
                }
            }
            Curve.CATMULL_ROM, Curve.CUBIC_LIMITED -> {
                val tx = DoubleArray(n); val ty = DoubleArray(n)
                for (i in 0 until n) {
                    val a = max(0, i - 1); val b = min(n - 1, i + 1)
                    if (curve == Curve.CATMULL_ROM || b - a < 2) {
                        tx[i] = (x[b] - x[a]) / max(1, b - a); ty[i] = (y[b] - y[a]) / max(1, b - a)
                        continue
                    }
                    // The rule of buildPdfInkCubicSegments: bisector direction, shorter chord, zero at reversals.
                    val ix = x[i] - x[a]; val iy = y[i] - y[a]; val jx = x[b] - x[i]; val jy = y[b] - y[i]
                    val il = hypot(ix, iy); val jl = hypot(jx, jy)
                    if (il < 1e-4 || jl < 1e-4 || ix * jx + iy * jy <= 0) continue
                    val dx = ix / il + jx / jl; val dy = iy / il + jy / jl; val dl = hypot(dx, dy)
                    tx[i] = dx / dl * min(il, jl); ty[i] = dy / dl * min(il, jl)
                }
                for (i in 1 until n) bezier(
                    x[i - 1], y[i - 1], x[i - 1] + tx[i - 1] / 3, y[i - 1] + ty[i - 1] / 3, x[i] - tx[i] / 3, y[i] - ty[i] / 3, x[i], y[i],
                )
            }
            Curve.CUBIC_LEAST_SQUARES -> fit(x, y, 0, n - 1, 0.45, ::bezier)
        }
        return ox.toDoubleArray() to oy.toDoubleArray()
    }

    /** Recursive least-squares cubics in the manner of Schneider (1990). Needs the whole stroke. */
    private fun fit(x: DoubleArray, y: DoubleArray, a: Int, b: Int, tol: Double, emit: (Double, Double, Double, Double, Double, Double, Double, Double) -> Unit) {
        val line = doubleArrayOf(x[a] * 2 / 3 + x[b] / 3, y[a] * 2 / 3 + y[b] / 3, x[a] / 3 + x[b] * 2 / 3, y[a] / 3 + y[b] * 2 / 3)
        if (b - a < 2) return emit(x[a], y[a], line[0], line[1], line[2], line[3], x[b], y[b])
        val u = DoubleArray(b - a + 1)
        for (i in 1..b - a) u[i] = u[i - 1] + hypot(x[a + i] - x[a + i - 1], y[a + i] - y[a + i - 1])
        val total = max(1e-9, u.last())
        for (i in u.indices) u[i] /= total
        var c11 = 1e-9; var c12 = 0.0; var c22 = 1e-9
        val r = DoubleArray(4)
        for (i in u.indices) {
            val v = 1 - u[i]; val b0 = v * v * v; val b1 = 3 * v * v * u[i]; val b2 = 3 * v * u[i] * u[i]; val b3 = u[i] * u[i] * u[i]
            val qx = x[a + i] - b0 * x[a] - b3 * x[b]; val qy = y[a + i] - b0 * y[a] - b3 * y[b]
            c11 += b1 * b1; c12 += b1 * b2; c22 += b2 * b2
            r[0] += b1 * qx; r[1] += b1 * qy; r[2] += b2 * qx; r[3] += b2 * qy
        }
        val det = c11 * c22 - c12 * c12
        val c = if (det < 1e-7) line else DoubleArray(4) { k -> if (k < 2) (c22 * r[k] - c12 * r[k + 2]) / det else (c11 * r[k] - c12 * r[k - 2]) / det }
        var worst = 0.0; var at = (a + b) / 2
        for (i in u.indices) {
            val v = 1 - u[i]
            fun p(s: Double, c1: Double, c2: Double, e: Double) = v * v * v * s + 3 * v * v * u[i] * c1 + 3 * v * u[i] * u[i] * c2 + u[i] * u[i] * u[i] * e
            val e = hypot(p(x[a], c[0], c[2], x[b]) - x[a + i], p(y[a], c[1], c[3], y[b]) - y[a + i])
            if (e > worst) { worst = e; at = a + i }
        }
        if (worst <= tol) return emit(x[a], y[a], c[0], c[1], c[2], c[3], x[b], y[b])
        val m = at.coerceIn(a + 1, b - 1)
        fit(x, y, a, m, tol, emit)
        fit(x, y, m, b, tol, emit)
    }
}
