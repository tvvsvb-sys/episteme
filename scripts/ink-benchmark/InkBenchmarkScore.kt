package com.aryan.reader.inkbenchmark

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Position score: 100 / (1 + cost), cost = sum(weight * measure / reference).
 * A reference is roughly the size at which the fault becomes noticeable on a 1600 px page.
 */
class PositionMetrics(
    val pathMean: Double, // mean distance ink -> clean path, px (ref 0.5, weight .25)
    val pathP95: Double, // 95th percentile of the same, px (ref 1.0, weight .15)
    val corner: Double, // ink's closest approach to each true corner, px (ref 1.0, weight .20)
    val wobble: Double, // RMS angle between ink and clean tangent over 3 px, degrees (ref 8, weight .25)
    val settle: Double, // mean sideways distance shown ink still moves after it first appears, px (ref 0.75, weight .15)
    val bodyLagMs: Double, // reported, not scored: along-path lag of settled ink, hidden by the raw tip
) {
    val score: Double
        get() = 100 / (1 + .25 * pathMean / .5 + .15 * pathP95 / 1.0 + .20 * corner / 1.0 + .25 * wobble / 8 + .15 * settle / .75)
}

object InkScore {
    fun position(set: List<SampledStroke>, c: Candidate, curve: Curve = Curve.CUBIC_LIMITED): PositionMetrics {
        val groups = HashMap<String, MutableList<DoubleArray>>()
        for (s in set) {
            val clean = s.clean ?: continue
            if (s.x.size < 2) continue
            val m = one(s, clean, c.run(s.t, s.x, s.y), curve)
            groups.getOrPut(s.name.substringBefore(" #").let { if (it.startsWith("small")) "small" else it }) { mutableListOf() } += m
        }
        // Each kind of stroke counts equally, however many samples it has.
        fun avg(i: Int) = groups.values.mapNotNull { g -> g.map { it[i] }.filter { !it.isNaN() }.takeIf { it.isNotEmpty() }?.average() }.average()
        return PositionMetrics(avg(0), avg(1), avg(2), avg(3), avg(4), avg(5))
    }

    private fun one(s: SampledStroke, clean: CleanStroke, f: Filtered, curve: Curve): DoubleArray {
        val (ix, iy) = InkCurves.flatten(curve, f.x, f.y)
        val dist = ArrayList<Double>()
        var near = 0
        var angleSum = 0.0
        var angleN = 0
        for (i in ix.indices) {
            var best = Double.MAX_VALUE
            var bi = near
            fun search(range: IntRange) {
                for (k in range) {
                    val dx = clean.x[k] - ix[i]
                    val dy = clean.y[k] - iy[i]
                    val d = dx * dx + dy * dy
                    if (d < best) { best = d; bi = k }
                }
            }
            search(max(0, near - 60)..min(clean.x.lastIndex, near + 120))
            // Lost its place at a sharp reversal, which said nothing about the ink itself.
            if (best > 9.0) search(clean.x.indices)
            near = bi
            dist += sqrt(best)
            if (i in 3 until ix.size - 3 && bi in 8 until clean.x.size - 8) {
                val a = atan2(iy[i + 3] - iy[i - 3], ix[i + 3] - ix[i - 3])
                val b = atan2(clean.y[bi + 7] - clean.y[bi - 7], clean.x[bi + 7] - clean.x[bi - 7])
                var d = abs(a - b)
                if (d > Math.PI) d = 2 * Math.PI - d
                // True corners flip the tangent in one step; the corner measure judges those.
                if (d < 0.8) { angleSum += d * d; angleN++ }
            }
        }
        dist.sort()
        val corner = if (clean.corners.isEmpty()) Double.NaN
        else clean.corners.map { (cx, cy) -> ix.indices.minOf { hypot(ix[it] - cx, iy[it] - cy) } }.average()
        // Every sample is first shown raw, at the pen tip. Sliding along the line is invisible, so only
        // the distance from that first position to the settled line counts.
        var from = 0
        val settle = s.x.indices.map { k ->
            var best = Double.MAX_VALUE
            for (i in from until min(ix.size, from + 160)) {
                val d = hypot(ix[i] - s.x[k], iy[i] - s.y[k])
                if (d < best) { best = d; from = i }
            }
            from = max(0, from - 40)
            best
        }.average()
        var lag = 0.0
        var lagN = 0
        for (i in 2 until s.x.size - 1) {
            val vx = (clean.xAt(s.t[i] + 1) - clean.xAt(s.t[i] - 1)) / 2
            val vy = (clean.yAt(s.t[i] + 1) - clean.yAt(s.t[i] - 1)) / 2
            val v2 = vx * vx + vy * vy
            if (v2 < 0.04) continue
            lag += ((clean.xAt(s.t[i]) - f.x[i]) * vx + (clean.yAt(s.t[i]) - f.y[i]) * vy) / v2
            lagN++
        }
        return doubleArrayOf(
            dist.average(), dist[(dist.size * .95).toInt().coerceAtMost(dist.lastIndex)], corner,
            // A dot has no direction. Judging it only when a filter happens to leave enough points
            // would make neighbouring settings incomparable.
            if (clean.x.size < 100 || angleN == 0) Double.NaN else Math.toDegrees(sqrt(angleSum / angleN)), settle, if (lagN == 0) Double.NaN else lag / lagN,
        )
    }

    /** Tracking error (ref .03, weight .5) and error in change per px of travel, i.e. ragged edges (ref .01, weight .5). */
    class PressureMetrics(val tracking: Double, val roughness: Double, val lagMs: Double) {
        val score: Double get() = 100 / (1 + .5 * tracking / .03 + .5 * roughness / .01)
    }

    fun pressure(set: List<SampledStroke>, filter: (DoubleArray, DoubleArray) -> DoubleArray): PressureMetrics {
        var e = 0.0; var en = 0; var r = 0.0; var rn = 0; var num = 0.0; var den = 0.0
        for (s in set) {
            val clean = s.clean ?: continue
            if (s.p.size < 6) continue
            val f = filter(s.t, s.p)
            for (i in f.indices) {
                val truth = clean.pAt(s.t[i])
                e += (f[i] - truth) * (f[i] - truth); en++
                val slope = (clean.pAt(s.t[i] + 1) - clean.pAt(s.t[i] - 1)) / 2
                num += (truth - f[i]) * slope; den += slope * slope
                if (i > 0) {
                    val ds = max(1.0, hypot(s.x[i] - s.x[i - 1], s.y[i] - s.y[i - 1]))
                    val d = ((f[i] - f[i - 1]) - (truth - clean.pAt(s.t[i - 1]))) / ds
                    r += d * d; rn++
                }
            }
        }
        return PressureMetrics(sqrt(e / en), sqrt(r / rn), num / max(1e-12, den))
    }
}
