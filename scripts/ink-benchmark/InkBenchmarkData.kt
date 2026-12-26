package com.aryan.reader.inkbenchmark

import java.util.Random
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToLong
import kotlin.math.sin
import kotlin.math.sqrt

/** Ground truth: a dense path (~0.25 px spacing) with the time and pressure at every vertex. */
class CleanStroke(
    val t: DoubleArray,
    val x: DoubleArray,
    val y: DoubleArray,
    val p: DoubleArray,
    val corners: List<Pair<Double, Double>>,
) {
    private fun at(values: DoubleArray, time: Double): Double {
        if (time <= t.first()) return values.first()
        if (time >= t.last()) return values.last()
        var lo = 0
        var hi = t.lastIndex
        while (hi - lo > 1) {
            val mid = (lo + hi) ushr 1
            if (t[mid] <= time) lo = mid else hi = mid
        }
        val f = (time - t[lo]) / max(1e-9, t[hi] - t[lo])
        return values[lo] + (values[hi] - values[lo]) * f
    }

    fun xAt(time: Double) = at(x, time)
    fun yAt(time: Double) = at(y, time)
    fun pAt(time: Double) = at(p, time)
}

/** What the app receives: event time in ms, position in screen px, raw pressure 0..1. */
class SampledStroke(
    val name: String,
    val t: DoubleArray,
    val x: DoubleArray,
    val y: DoubleArray,
    val p: DoubleArray,
    val pageWidthPx: Double,
    val clean: CleanStroke?,
)

private class Shape(val name: String, val speed: Double, val pressure: (Double) -> Double, val points: List<DoubleArray>)

/**
 * Synthetic S-Pen-like strokes. This is NOT recorded pen data: shapes, speeds, noise and
 * pressure are models chosen to be plausible, so results rank algorithms and do not
 * predict exact on-device numbers.
 */
object InkBenchmarkData {
    // Unit: x-height = 1. Points are via points; a doubled point is a sharp corner.
    private val tuneGlyphs = listOf(
        "e" to "0,.5 .5,.45 .75,.2 .45,0 .1,.25 .15,.75 .5,1 .95,.8",
        "l" to "0,1 .5,.2 .6,-.9 .35,-1 .25,-.3 .3,.7 .55,1 .9,.8",
        "n" to "0,.1 .12,.5 .1,1 .1,1 .15,.4 .5,0 .75,.35 .75,.8 1,1",
        "a" to "0.8,.15 .4,0 .05,.4 .2,.95 .6,.8 .8,.1 .8,.1 .8,.7 1.1,.95",
    )
    private val holdGlyphs = listOf(
        "g" to "0.8,.15 .4,0 .05,.4 .25,.9 .7,.7 .8,.1 .8,.1 .8,1.2 .5,1.9 .1,1.6 .5,1.1 1.2,.8",
        "s" to "0,1 .5,.1 .5,.1 .55,.5 .8,.8 .5,1.05 .1,.9",
        "k" to "0,1 .5,-.8 .3,-1 .15,0 .1,1 .1,1 .4,.35 .65,.2 .3,.55 .3,.55 .7,1 1,.9",
        "h" to "0,1 .5,-.7 .35,-1 .15,-.2 .1,1 .1,1 .3,.3 .6,.1 .7,.6 .9,1 1.1,.8",
    )

    private fun parse(spec: String) = spec.split(" ").map { s -> s.split(",").map { it.toDouble() }.toDoubleArray() }

    private fun writing(rng: Random): (Double) -> Double {
        val base = 0.28 + 0.14 * rng.nextDouble()
        val a = 0.08 + 0.05 * rng.nextDouble()
        val f = 1.5 + 2 * rng.nextDouble()
        val ph = rng.nextDouble() * 6.28
        return { u -> base + a * sin(ph + f * 2 * PI * u) }
    }

    private fun loops(turns: Int, r: Double): List<DoubleArray> = (0..turns * 8).map { i ->
        val a = i * PI / 4
        doubleArrayOf(i * r * 0.11 + r * cos(a) * 0.7, r * sin(a))
    }

    private fun shapes(rng: Random, holdout: Boolean): List<Shape> {
        val out = mutableListOf<Shape>()
        val ramp = { u: Double -> 0.06 + 0.88 * u }
        val updown = { u: Double -> 0.10 + 0.8 * sin(PI * u).pow(1.5) }
        for ((name, spec) in if (holdout) holdGlyphs else tuneGlyphs) {
            val size = 26 + 24 * rng.nextDouble()
            out += Shape("small $name", 420 + 260 * rng.nextDouble(), writing(rng), parse(spec).scaled(size))
        }
        val lr = 55 + 60 * rng.nextDouble()
        out += Shape("fast loops", 1900 + 1300 * rng.nextDouble(), writing(rng), loops(3, lr))
        val z = 60 + 60 * rng.nextDouble()
        out += Shape(
            "corners", 700 + 400 * rng.nextDouble(), writing(rng),
            parse(
                if (holdout) "0,0 0,0 .5,1 .5,1 1,0 1,0 1.1,1.1 1.1,1.1 2,.9"
                else "0,0 0,0 1,0 1,0 .1,1 .1,1 1.1,1 1.1,1 1.3,.1",
            ).scaled(z),
        )
        out += Shape("dot", 60.0, { 0.4 }, parse("0,0 .5,.4 1,.2").scaled(2.5))
        out += Shape("slow line", 60 + 60 * rng.nextDouble(), writing(rng), parse("0,0 .5,.06 1,0").scaled(200 + 60 * rng.nextDouble()))
        out += Shape("slow curve", 90 + 60 * rng.nextDouble(), writing(rng), parse("0,0 .25,.3 .5,.35 .8,.1 1,.0").scaled(180.0))
        out += Shape(
            "long wave", 900 + 500 * rng.nextDouble(), writing(rng),
            (0..14).map { doubleArrayOf(it * 90.0, 45 * sin(it * 0.9 + rng.nextDouble() * .3)) },
        )
        out += Shape("ramp", 350 + 200 * rng.nextDouble(), if (holdout) updown else ramp, parse("0,0 .3,.05 .7,-.04 1,.02").scaled(420.0))
        return out
    }

    private fun List<DoubleArray>.scaled(s: Double) = map { doubleArrayOf(it[0] * s, it[1] * s) }

    private fun clean(shape: Shape, rng: Random): CleanStroke {
        val angle = (rng.nextDouble() - .5) * 0.5
        val ca = cos(angle)
        val sa = sin(angle)
        val pts = shape.points.map { doubleArrayOf(400 + it[0] * ca - it[1] * sa, 400 + it[0] * sa + it[1] * ca) }
        // Catmull-Rom through runs of distinct points; a doubled point ends a run.
        val runs = mutableListOf(mutableListOf<DoubleArray>())
        val corners = mutableListOf<Pair<Double, Double>>()
        pts.forEachIndexed { i, q ->
            if (i > 0 && hypot(q[0] - pts[i - 1][0], q[1] - pts[i - 1][1]) < 1e-9) {
                if (runs.last().size > 1) {
                    corners += q[0] to q[1]
                    runs += mutableListOf(q)
                }
            } else {
                runs.last() += q
            }
        }
        val xs = ArrayList<Double>()
        val ys = ArrayList<Double>()
        val cornerAt = ArrayList<Double>()
        var len = 0.0
        val ss = ArrayList<Double>()
        fun add(x: Double, y: Double) {
            if (xs.isNotEmpty()) {
                val d = hypot(x - xs.last(), y - ys.last())
                if (d < 1e-6) return
                len += d
            }
            xs += x; ys += y; ss += len
        }
        runs.forEachIndexed { ri, r ->
            for (i in 0 until r.lastIndex) {
                val p0 = r[max(0, i - 1)]
                val p1 = r[i]
                val p2 = r[i + 1]
                val p3 = r[min(r.lastIndex, i + 2)]
                val n = max(4, (hypot(p2[0] - p1[0], p2[1] - p1[1]) * 5).toInt())
                for (k in 0..n) {
                    val u = k.toDouble() / n
                    fun c(a: Double, b: Double, c: Double, d: Double) =
                        .5 * (2 * b + (c - a) * u + (2 * a - 5 * b + 4 * c - d) * u * u + (3 * b - a - 3 * c + d) * u * u * u)
                    add(c(p0[0], p1[0], p2[0], p3[0]), c(p0[1], p1[1], p2[1], p3[1]))
                }
            }
            if (ri < runs.lastIndex) cornerAt += len
        }
        val n = xs.size
        // Two-thirds power law speed, a dip at corners, and soft pen-down / pen-up.
        val v = DoubleArray(n)
        val size = max(20.0, len / 6)
        for (i in 0 until n) {
            val a = max(0, i - 12)
            val b = min(n - 1, i + 12)
            val a1 = kotlin.math.atan2(ys[i] - ys[a], xs[i] - xs[a])
            val a2 = kotlin.math.atan2(ys[b] - ys[i], xs[b] - xs[i])
            var da = abs(a2 - a1)
            if (da > PI) da = 2 * PI - da
            val curvature = da / max(1e-3, (ss[b] - ss[a]) / 2)
            var s = shape.speed * (1 + curvature * size * 0.35).pow(-1.0 / 3)
            for (c in cornerAt) s *= 1 - 0.88 * exp(-((ss[i] - c) / 9).pow(2))
            s *= 0.25 + 0.75 * min(1.0, min(ss[i], len - ss[i]) / 14)
            v[i] = max(15.0, s)
        }
        val t = DoubleArray(n)
        for (i in 1 until n) t[i] = t[i - 1] + (ss[i] - ss[i - 1]) / ((v[i] + v[i - 1]) / 2) * 1000
        val p = DoubleArray(n) { i ->
            val on = min(1.0, (t[i] + 6) / 28)
            val off = min(1.0, (t.last() - t[i] + 6) / 34)
            shape.pressure(ss[i] / max(1.0, len)) * on * off
        }
        return CleanStroke(t, xs.toDoubleArray(), ys.toDoubleArray(), p, corners)
    }

    private fun sample(name: String, c: CleanStroke, rng: Random): SampledStroke {
        val rate = 120 + 120 * rng.nextDouble()
        val sigma = 0.12 + 0.28 * rng.nextDouble()
        val drift = 0.15 + 0.30 * rng.nextDouble()
        val pSigma = 0.006 + 0.012 * rng.nextDouble()
        val t = ArrayList<Double>(); val x = ArrayList<Double>(); val y = ArrayList<Double>(); val p = ArrayList<Double>()
        var ox = 0.0
        var oy = 0.0
        var lastX = 0.0
        var lastY = 0.0
        var time = 0.0
        while (time <= c.t.last()) {
            val tx = c.xAt(time)
            val ty = c.yAt(time)
            // Digitizer wobble is correlated over a few px of travel, on top of white noise.
            val k = exp(-hypot(tx - lastX, ty - lastY) / 7)
            val g = sqrt(1 - k * k) * drift
            ox = ox * k + rng.nextGaussian() * g
            oy = oy * k + rng.nextGaussian() * g
            lastX = tx; lastY = ty
            val mx = quant(tx + ox + rng.nextGaussian() * sigma, 0.125)
            val my = quant(ty + oy + rng.nextGaussian() * sigma, 0.125)
            val mp = quant((c.pAt(time) * (1 + rng.nextGaussian() * 0.012) + rng.nextGaussian() * pSigma).coerceIn(0.0, 1.0), 1 / 4096.0)
            // The app drops samples within 0.75 px of the last kept one, so the filter sees that too.
            if (t.isEmpty() || hypot(mx - x.last(), my - y.last()) > 0.75) {
                t += time.roundToLong().toDouble(); x += mx; y += my; p += mp
            }
            time += 1000 / rate * (1 + 0.08 * rng.nextGaussian().coerceIn(-2.0, 2.0))
        }
        return SampledStroke(name, t.toDoubleArray(), x.toDoubleArray(), y.toDoubleArray(), p.toDoubleArray(), 1600.0, c)
    }

    private fun quant(v: Double, q: Double) = Math.round(v / q) * q

    /** Fixed seeds: the hold-out set uses other glyphs, other seeds and another ramp. */
    fun build(holdout: Boolean): List<SampledStroke> {
        val seeds = if (holdout) 77001L..77006L else 101L..106L
        return seeds.flatMap { seed ->
            val rng = Random(seed)
            shapes(rng, holdout).map { sample("${it.name} #$seed", clean(it, rng), rng) }
        }
    }
}
