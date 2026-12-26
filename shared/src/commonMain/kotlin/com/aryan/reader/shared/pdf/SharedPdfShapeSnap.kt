package com.aryan.reader.shared.pdf

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.round
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Draw-and-hold shapes: a rough stroke whose pen then rests in place becomes a
 * clean shape, as in Samsung Notes.
 *
 * Nothing is ever converted without the hold ([SharedPdfPenHold]), so ordinary
 * handwriting is safe. All fitting happens in "page widths", the space the eye
 * sees, because normalized x and y have different scales.
 */
enum class SharedPdfShapeKind {
    LINE, ARROW, TRIANGLE, SQUARE, RECTANGLE, DIAMOND, PENTAGON, HEXAGON, STAR, CIRCLE, ELLIPSE
}

/**
 * Each number sits at the top of its curve on generated strokes (see
 * SharedPdfShapeSamples in the tests): results get worse on both sides, or
 * stay flat on one, where the stricter end of the flat part is used.
 */
internal data class SharedPdfShapeTuning(
    /** Smallest shape diagonal, in page widths: keeps held letters as letters. */
    val minSize: Float = 0.065f,
    /** Longest shaky deviation of a line, as a share of its length. */
    val lineWobble: Float = 0.075f,
    /** Widest gap between the ends of a loop, as a share of the drawn length. */
    val maxGap: Float = 0.15f,
    /** Largest mean distance from the fitted ellipse, as a share of its radius. */
    val roundError: Float = 0.05f,
    /** Largest mean distance from the fitted polygon, as a share of its radius. */
    val polygonError: Float = 0.1f,
    /** How many times the ellipse's error a polygon may have and still win: straight sides are the stronger sign. */
    val polygonAdvantage: Float = 1.5f,
    /** Axis ratio from which an ellipse counts as a circle, and a rectangle as a square. */
    val evenRatio: Float = 0.8f,
    /** Sides this close to level or upright become exactly so. */
    val levelDegrees: Float = 10f,
)

/** How long the pen must rest. Shorter catches pauses in handwriting; longer outlasts people's patience. */
const val SHARED_PDF_SHAPE_HOLD_MILLIS = 450L

/** How far a resting pen may wander. */
const val SHARED_PDF_PEN_HOLD_JITTER_DP = 5f

/**
 * Where and since when the pen has been resting, in screen px and event time.
 *
 * Start one at pen-down, feed every sample to [moved], and wait
 * [remainingMillis]: a resting pen may send no events at all.
 */
data class SharedPdfPenHold(val xPx: Float, val yPx: Float, val sinceMillis: Long) {
    /**
     * Jitter around the resting place keeps the hold. Moving further starts a
     * new one, which cancels the old; slow drift counts, as it is measured from
     * where the hold began.
     */
    fun moved(
        xPx: Float,
        yPx: Float,
        timeMillis: Long,
        density: Float,
        jitterDp: Float = SHARED_PDF_PEN_HOLD_JITTER_DP,
    ): SharedPdfPenHold =
        if (hypot(xPx - this.xPx, yPx - this.yPx) <= jitterDp * density) this
        else SharedPdfPenHold(xPx, yPx, timeMillis)

    fun remainingMillis(nowMillis: Long): Long =
        (sinceMillis + SHARED_PDF_SHAPE_HOLD_MILLIS - nowMillis).coerceAtLeast(0L)

    fun isHeld(nowMillis: Long): Boolean = remainingMillis(nowMillis) == 0L
}

/**
 * A recognised shape. [outline] holds its corners in drawing order (closed
 * shapes repeat the first), [anchor] the point that stays put while resizing:
 * the centre, or the start of a line or arrow.
 */
data class SharedPdfSnappedShape(
    val kind: SharedPdfShapeKind,
    val outline: List<PdfPagePoint>,
    val anchor: PdfPagePoint,
    val pageAspectRatio: Float,
) {
    /**
     * The stroke to store. Closely spaced so smoothing cannot round corners,
     * and timed as a slow steady pen so every pen type draws an even width.
     */
    val points: List<PdfPagePoint> by lazy {
        val step = maxOf(0.005f, outline.zipWithNext { a, b -> pdfVisualDistance(a, b, pageAspectRatio) }.sum() / 200f)
        val start = outline.first().timestamp
        var travelled = 0f
        buildList {
            add(outline.first())
            outline.zipWithNext { a, b ->
                val length = pdfVisualDistance(a, b, pageAspectRatio)
                val pieces = (length / step).toInt().coerceAtLeast(1)
                for (piece in 1..pieces) {
                    val t = piece.toFloat() / pieces
                    add(
                        b.copy(
                            x = if (piece == pieces) b.x else a.x + (b.x - a.x) * t,
                            y = if (piece == pieces) b.y else a.y + (b.y - a.y) * t,
                            timestamp = start + ((travelled + length * t) * STEADY_MILLIS_PER_PAGE_WIDTH).toLong(),
                        )
                    )
                }
                travelled += length
            }
            // Stored twice, the ends of a closed shape get no taper, so its joint does not show.
            if (first().hasPressure && outline.size > 2 && outline.first().let { a -> outline.last().let { b -> a.x == b.x && a.y == b.y } }) {
                add(0, first())
                add(last())
            }
        }
    }

    /**
     * This shape after the still-pressed pen moved from [grab], where it was
     * when the shape appeared, to [current]. Always call it on the shape as
     * first snapped, so rounding does not build up. Closed shapes grow around
     * their centre and stop at the page edge; lines and arrows also turn.
     */
    fun resized(grab: PdfPagePoint, current: PdfPagePoint): SharedPdfSnappedShape {
        val scale = pdfUniformScaleForCornerDrag(
            anchor.x, anchor.y, grab.x, grab.y, current.x, current.y, pageAspectRatio,
        )
        if (kind != SharedPdfShapeKind.LINE && kind != SharedPdfShapeKind.ARROW) {
            val capped = pdfCappedUniformScale(anchor.x, anchor.y, pdfInkPointsBounds(outline)!!, scale)
            return copy(outline = outline.scaledPdfPointsAround(anchor.x, anchor.y, capped, capped))
        }
        fun angleTo(point: PdfPagePoint) =
            pdfAngleAroundCenterDegrees(anchor.x, anchor.y, point.x, point.y, pageAspectRatio)
        val shaft = angleTo(outline[1])
        val turn = levelled(shaft + angleTo(current) - angleTo(grab), SharedPdfShapeTuning().levelDegrees) - shaft
        val origin = ShapePoint(anchor.x, anchor.y / pageAspectRatio)
        val moved = outline.map { origin + (ShapePoint(it.x, it.y / pageAspectRatio) - origin).turned(turn) * scale }
        return copy(outline = moved.onPage(anchor, pageAspectRatio))
    }
}

/** [recognizeSharedPdfShape], but only once [hold] has lasted long enough. */
fun snapSharedPdfHeldShape(
    points: List<PdfPagePoint>,
    hold: SharedPdfPenHold,
    nowMillis: Long,
    pageAspectRatio: Float,
): SharedPdfSnappedShape? =
    if (hold.isHeld(nowMillis)) recognizeSharedPdfShape(points, pageAspectRatio) else null

/**
 * The clean shape a finished rough stroke stands for, or null when unsure.
 * Call [snapSharedPdfHeldShape] from the drawing gesture: this function alone
 * would turn a handwritten "o" into a circle.
 */
internal fun recognizeSharedPdfShape(
    points: List<PdfPagePoint>,
    pageAspectRatio: Float,
    tuning: SharedPdfShapeTuning = SharedPdfShapeTuning(),
): SharedPdfSnappedShape? {
    if (points.size < 2) return null
    val aspect = pageAspectRatio.takeIf { it.isFinite() && it > 0f } ?: 1f
    val raw = points.map { ShapePoint(it.x, it.y / aspect) }.withoutRestingTail()
    if (raw.diagonal() < tuning.minSize) return null
    val path = raw.evenlySpaced(SAMPLES)

    val fitted = fitLine(path, tuning) ?: fitArrow(path, tuning) ?: fitLoop(path, tuning) ?: return null
    // Every point copies one from mid-stroke with the stroke's mean pressure, so
    // the whole shape is as heavy as the drawing was.
    val pressed = points.filter { it.hasPressure }
    val template = points[points.size / 2].copy(
        timestamp = points.first().timestamp,
        pressure = if (pressed.isEmpty()) PDF_INK_UNKNOWN else pressed.map { it.pressure }.average().toFloat(),
    )
    val outline = fitted.outline.onPage(template, aspect, clamp = false)
    val center = fitted.center
    if (center == null) {
        val onPage = fitted.outline.onPage(template, aspect)
        return SharedPdfSnappedShape(fitted.kind, onPage, onPage.first(), aspect)
    }
    val anchor = listOf(center).onPage(template, aspect).single()
    val fit = pdfCappedUniformScale(anchor.x, anchor.y, pdfInkPointsBounds(outline)!!, 1f)
    return SharedPdfSnappedShape(
        fitted.kind, outline.scaledPdfPointsAround(anchor.x, anchor.y, fit, fit), anchor, aspect,
    )
}

private const val SAMPLES = 64

/** 1.5% of width change on the velocity-driven fountain pen. */
private const val STEADY_MILLIS_PER_PAGE_WIDTH = 20_000f

/** A point in page widths, as seen on screen. */
internal data class ShapePoint(val x: Float, val y: Float) {
    operator fun plus(o: ShapePoint) = ShapePoint(x + o.x, y + o.y)
    operator fun minus(o: ShapePoint) = ShapePoint(x - o.x, y - o.y)
    operator fun times(k: Float) = ShapePoint(x * k, y * k)
    fun dot(o: ShapePoint) = x * o.x + y * o.y
    fun cross(o: ShapePoint) = x * o.y - y * o.x
    val length get() = sqrt(x * x + y * y)
    val degrees get() = atan2(y, x) * 180f / PI.toFloat()
    fun turned(degrees: Float): ShapePoint {
        val radians = degrees * PI.toFloat() / 180f
        return ShapePoint(x * cos(radians) - y * sin(radians), x * sin(radians) + y * cos(radians))
    }
}

/** [center] is null for shapes that start at a point: lines and arrows. */
internal class FittedShape(val kind: SharedPdfShapeKind, val outline: List<ShapePoint>, val center: ShapePoint?)

private fun List<ShapePoint>.onPage(template: PdfPagePoint, aspect: Float, clamp: Boolean = true) = map {
    val x = it.x
    val y = it.y * aspect
    if (clamp) template.copy(x = x.coerceIn(0f, 1f), y = y.coerceIn(0f, 1f)) else template.copy(x = x, y = y)
}

internal fun List<ShapePoint>.pathLength() = zipWithNext { a, b -> (b - a).length }.sum()

internal fun List<ShapePoint>.diagonal() =
    hypot(maxOf { it.x } - minOf { it.x }, maxOf { it.y } - minOf { it.y })

internal fun List<ShapePoint>.middle() = reduce { a, b -> a + b } * (1f / size)

/** Drops the scribble a trembling pen leaves while it is held. */
private fun List<ShapePoint>.withoutRestingTail(): List<ShapePoint> {
    val first = indexOfLast { (it - last()).length > 0.006f } + 1
    return take(first + 1)
}

internal fun List<ShapePoint>.evenlySpaced(count: Int): List<ShapePoint> {
    val step = pathLength() / (count - 1)
    if (step <= 0f) return List(count) { first() }
    val result = mutableListOf(first())
    var travelled = 0f
    zipWithNext { a, b ->
        val length = (b - a).length
        while (length > 0f && result.size < count - 1 && travelled + length >= result.size * step) {
            result += a + (b - a) * ((result.size * step - travelled) / length)
        }
        travelled += length
    }
    while (result.size < count) result += last()
    return result
}

internal fun distanceToSegment(p: ShapePoint, a: ShapePoint, b: ShapePoint): Float {
    val ab = b - a
    val t = if (ab.length > 0f) ((p - a).dot(ab) / ab.dot(ab)).coerceIn(0f, 1f) else 0f
    return (p - (a + ab * t)).length
}

/** [degrees] moved to the nearest multiple of 90 when it is within [tolerance]. */
internal fun levelled(degrees: Float, tolerance: Float): Float {
    val square = round(degrees / 90f) * 90f
    return if (abs(degrees - square) <= tolerance) square else degrees
}

private fun direction(degrees: Float) = ShapePoint(1f, 0f).turned(degrees).let {
    // Exact zeros keep level sides exactly level.
    ShapePoint(if (abs(it.x) < 1e-6f) 0f else it.x, if (abs(it.y) < 1e-6f) 0f else it.y)
}

internal fun fitLine(path: List<ShapePoint>, tuning: SharedPdfShapeTuning): FittedShape? {
    val chord = path.last() - path.first()
    if (chord.length < path.pathLength() * 0.9f) return null
    if (path.any { distanceToSegment(it, path.first(), path.last()) > chord.length * tuning.lineWobble }) return null
    val end = path.first() + direction(levelled(chord.degrees, tuning.levelDegrees)) * chord.length
    return FittedShape(SharedPdfShapeKind.LINE, listOf(path.first(), end), null)
}

/** One stroke: shaft to the tip, back along one barb, to the tip again, out along the other. */
internal fun fitArrow(path: List<ShapePoint>, tuning: SharedPdfShapeTuning): FittedShape? {
    val corners = path.corners(path.diagonal() * 0.045f)
    if (corners.size != 5) return null
    val (start, tip, barb1, tipAgain, barb2) = corners
    val shaft = tip - start
    if ((tipAgain - tip).length > shaft.length * 0.2f) return null
    val sides = listOf(barb1 - tip, barb2 - tipAgain).map { barb ->
        if (barb.length !in shaft.length * 0.08f..shaft.length * 0.7f) return null
        val back = shaft * -1f
        val angle = atan2(back.cross(barb), back.dot(barb)) * 180f / PI.toFloat()
        if (abs(angle) !in 12f..75f) return null
        angle
    }
    if (sides[0] * sides[1] > 0f) return null
    val heading = levelled(shaft.degrees, tuning.levelDegrees)
    val end = start + direction(heading) * shaft.length
    val spread = (abs(sides[0]) + abs(sides[1])) / 2f * if (sides[0] < 0f) -1f else 1f
    val barb = ((barb1 - tip).length + (barb2 - tipAgain).length) / 2f
    fun barbAt(angle: Float) = end + direction(heading + 180f + angle) * barb
    return FittedShape(SharedPdfShapeKind.ARROW, listOf(start, end, barbAt(spread), end, barbAt(-spread)), null)
}

/** Closed shapes: the better of a fitted ellipse and a fitted regular-enough polygon. */
internal fun fitLoop(path: List<ShapePoint>, tuning: SharedPdfShapeTuning): FittedShape? {
    val loop = path.closedLoop(tuning.maxGap) ?: return null
    val closed = (loop + loop.first()).evenlySpaced(SAMPLES + 1)
    val center = loop.middle()
    val turns = abs(round((closed.zipWithNext { a, b ->
        val u = a - center
        val v = b - center
        atan2(u.cross(v), u.dot(v))
    }.sum() / (2f * PI.toFloat())))).toInt()
    if (turns == 2) return fitCrossedStar(closed, tuning)
    if (turns != 1) return null

    val ellipse = fitEllipse(loop)
    val roundError = ellipse?.error ?: Float.MAX_VALUE
    val polygon = fitPolygon(closed, tuning, minOf(tuning.polygonError, roundError * tuning.polygonAdvantage))
    return polygon ?: ellipse?.takeIf { it.error <= tuning.roundError }?.shape(tuning)
}

/**
 * The loop part of a stroke whose ends stop short of each other or overshoot,
 * or null when they are too far apart. Up to a fifth of the stroke may be
 * trimmed; a small charge per trimmed length keeps loops that already meet.
 */
internal fun List<ShapePoint>.closedLoop(maxGap: Float): List<ShapePoint>? {
    val length = pathLength()
    val spare = size / 5
    var best: List<ShapePoint>? = null
    var bestCost = Float.MAX_VALUE
    for (from in 0..spare) for (cut in 0..spare - from) {
        val gap = (this[from] - this[lastIndex - cut]).length
        val cost = gap + (from + cut) * length / size * 0.15f
        if (cost < bestCost && gap <= length * maxGap) {
            bestCost = cost
            best = subList(from, size - cut)
        }
    }
    return best
}

/** Ramer-Douglas-Peucker: the points that matter when wiggles under [tolerance] are ignored. */
internal fun List<ShapePoint>.corners(tolerance: Float): List<ShapePoint> {
    if (size < 3) return this
    val far = (1 until lastIndex).maxBy { distanceToSegment(this[it], first(), last()) }
    if (distanceToSegment(this[far], first(), last()) <= tolerance) return listOf(first(), last())
    return subList(0, far + 1).corners(tolerance).dropLast(1) + subList(far, size).corners(tolerance)
}

internal class FittedEllipse(
    val center: ShapePoint, val radiusA: Float, val radiusB: Float, val degrees: Float, val error: Float,
) {
    fun shape(tuning: SharedPdfShapeTuning): FittedShape {
        val circle = minOf(radiusA, radiusB) >= maxOf(radiusA, radiusB) * tuning.evenRatio
        val even = sqrt(radiusA * radiusB)
        val a = if (circle) even else radiusA
        val b = if (circle) even else radiusB
        val tilt = if (circle) 0f else levelled(degrees, tuning.levelDegrees)
        val outline = (0..72).map { step ->
            val along = direction((step % 72) * 5f)
            center + ShapePoint(along.x * a, along.y * b).turned(tilt)
        }
        return FittedShape(if (circle) SharedPdfShapeKind.CIRCLE else SharedPdfShapeKind.ELLIPSE, outline, center)
    }
}

/**
 * Least-squares ellipse through [points]: the conic
 * `ax² + bxy + cy² + dx + ey = 1`. Unlike a bounding box it is not thrown off
 * by a missing or doubled piece of the loop.
 */
internal fun fitEllipse(points: List<ShapePoint>): FittedEllipse? {
    val middle = points.middle()
    val size = points.diagonal()
    val rows = points.map { ((it - middle) * (1f / size)).let { p ->
        doubleArrayOf((p.x * p.x).toDouble(), (p.x * p.y).toDouble(), (p.y * p.y).toDouble(), p.x.toDouble(), p.y.toDouble())
    } }
    val matrix = Array(5) { i -> DoubleArray(6) { j -> rows.sumOf { r -> r[i] * if (j < 5) r[j] else 1.0 } } }
    for (i in 0 until 5) {
        val pivot = (i until 5).maxBy { abs(matrix[it][i]) }
        if (abs(matrix[pivot][i]) < 1e-9) return null
        matrix[i] = matrix[pivot].also { matrix[pivot] = matrix[i] }
        for (k in 0 until 5) if (k != i) {
            val factor = matrix[k][i] / matrix[i][i]
            for (j in i until 6) matrix[k][j] -= factor * matrix[i][j]
        }
    }
    val (a, b, c, d, e) = List(5) { matrix[it][5] / matrix[it][it] }
    val det = 4 * a * c - b * b
    if (det <= 0) return null
    val x = (b * e - 2 * c * d) / det
    val y = (b * d - 2 * a * e) / det
    val k = 1 + a * x * x + b * x * y + c * y * y
    val spread = sqrt((a - c).pow(2) + b * b)
    // Half squared radii along the two axes.
    val r1 = 2 * k / (a + c - spread)
    val r2 = 2 * k / (a + c + spread)
    if (r1 <= 0 || r2 <= 0 || r1 > 4) return null
    val center = middle + ShapePoint(x.toFloat(), y.toFloat()) * size
    val radiusA = sqrt(r1).toFloat() * size
    val radiusB = sqrt(r2).toFloat() * size
    val degrees = (atan2(-b, c - a) * 90 / PI).toFloat()
    val error = points.map { point ->
        val p = (point - center).turned(-degrees)
        abs(hypot(p.x / radiusA, p.y / radiusB) - 1f)
    }.average().toFloat()
    return FittedEllipse(center, radiusA, radiusB, degrees, error)
}

/** The polygon that lies closest to the loop once made regular, if it is within [maxError]. */
private fun fitPolygon(closed: List<ShapePoint>, tuning: SharedPdfShapeTuning, maxError: Float): FittedShape? =
    closed.bestCorners(listOf(3, 4, 5, 6, 10))
        .mapNotNull { corners -> polygonThrough(corners, tuning)?.let { it to closed.meanErrorTo(it.outline) } }
        .filter { (_, error) -> error <= maxError }
        .minByOrNull { (_, error) -> error }?.first

internal fun polygonThrough(corners: List<ShapePoint>, tuning: SharedPdfShapeTuning): FittedShape? =
    when (corners.size) {
        3 -> triangle(corners, tuning)
        4 -> diamond(corners, tuning) ?: rectangle(corners, tuning)
        5 -> regular(corners, SharedPdfShapeKind.PENTAGON, tuning)
        6 -> regular(corners, SharedPdfShapeKind.HEXAGON, tuning)
        10 -> outlinedStar(corners, tuning)
        else -> null
    }

/** Mean distance to [outline], as a share of the loop's mean radius. */
internal fun List<ShapePoint>.meanErrorTo(outline: List<ShapePoint>): Float {
    val center = middle()
    val radius = map { (it - center).length }.average()
    return (map { p -> outline.zipWithNext { a, b -> distanceToSegment(p, a, b) }.min() }.average() / radius).toFloat()
}

/**
 * For each of [counts], the points of a closed loop (first repeated last) that
 * make the least-squares best polygon with that many corners.
 */
internal fun List<ShapePoint>.bestCorners(counts: List<Int>): List<List<ShapePoint>> {
    // The point furthest out is a corner of any of our polygons.
    val center = middle()
    val start = (0 until lastIndex).maxBy { (this[it] - center).length }
    val loop = subList(start, lastIndex) + subList(0, start + 1)
    val sideCost = List(loop.size) { from ->
        FloatArray(loop.size) { to ->
            var sum = 0f
            for (k in from + 1 until to) distanceToSegment(loop[k], loop[from], loop[to]).let { sum += it * it }
            sum
        }
    }
    // cost[to] of reaching a point with n sides, and where each last side began.
    var cost = FloatArray(loop.size) { if (it == 0) 0f else Float.MAX_VALUE }
    val cameFrom = List(counts.max()) {
        val next = FloatArray(loop.size) { Float.MAX_VALUE }
        val from = IntArray(loop.size)
        for (to in 1..loop.lastIndex) for (via in 0 until to) {
            val total = cost[via] + sideCost[via][to]
            if (total < next[to]) {
                next[to] = total
                from[to] = via
            }
        }
        cost = next
        from
    }
    return counts.map { count ->
        var at = loop.lastIndex
        List(count) { side ->
            at = cameFrom[count - 1 - side][at]
            loop[at]
        }.asReversed()
    }
}

private fun angleBetween(a: ShapePoint, b: ShapePoint) = abs(atan2(a.cross(b), a.dot(b))) * 180f / PI.toFloat()

private fun closedOutline(corners: List<ShapePoint>) = corners + corners.first()

private fun triangle(corners: List<ShapePoint>, tuning: SharedPdfShapeTuning): FittedShape? {
    val points = corners.toMutableList()
    for (i in 0..2) {
        val j = (i + 1) % 3
        if (angleBetween(corners[(i + 2) % 3] - corners[i], corners[j] - corners[i]) < 15f) return null
        val side = points[j] - points[i]
        val angle = levelled(side.degrees, tuning.levelDegrees)
        if (angle % 90f != 0f) continue
        val level = angle % 180f == 0f
        val mean = (points[i] + points[j]) * 0.5f
        for (k in listOf(i, j)) points[k] = if (level) points[k].copy(y = mean.y) else points[k].copy(x = mean.x)
    }
    return FittedShape(SharedPdfShapeKind.TRIANGLE, closedOutline(points), points.middle())
}

/** Four corners whose diagonals are level and upright and cut each other in half. */
private fun diamond(corners: List<ShapePoint>, tuning: SharedPdfShapeTuning): FittedShape? {
    val (first, second) = (corners[2] - corners[0]) to (corners[3] - corners[1])
    val angles = listOf(first, second).map { levelled(it.degrees, tuning.levelDegrees * 1.5f) }
    if (angles.any { it % 90f != 0f } || (angles[0] - angles[1]) % 180f == 0f) return null
    val shift = (corners[0] + corners[2] - corners[1] - corners[3]).length / 2f
    if (shift > (first.length + second.length) * 0.08f) return null
    val center = corners.middle()
    val even = isEven(first.length, second.length, tuning)
    val mean = (first.length + second.length) / 4f
    val halves = listOf(first, second).mapIndexed { i, d -> direction(angles[i]) * if (even) mean else d.length / 2f }
    return FittedShape(
        SharedPdfShapeKind.DIAMOND,
        closedOutline(listOf(center - halves[0], center - halves[1], center + halves[0], center + halves[1])),
        center,
    )
}

private fun isEven(a: Float, b: Float, tuning: SharedPdfShapeTuning) = minOf(a, b) >= maxOf(a, b) * tuning.evenRatio

private fun rectangle(corners: List<ShapePoint>, tuning: SharedPdfShapeTuning): FittedShape? {
    val sides = List(4) { corners[(it + 1) % 4] - corners[it] }
    if (sides.indices.any { abs(angleBetween(sides[it] * -1f, sides[(it + 1) % 4]) - 90f) > 25f }) return null
    // Averaging four times the angle treats all four sides alike; long sides count more.
    val quad = sides.map { side -> direction(side.degrees * 4f) * side.length }.reduce { a, b -> a + b }
    val angle = levelled(quad.degrees / 4f, tuning.levelDegrees)
    val center = corners.middle()
    val flat = corners.map { (it - center).turned(-angle) }
    var halfWidth = flat.map { abs(it.x) }.average().toFloat()
    var halfHeight = flat.map { abs(it.y) }.average().toFloat()
    val square = isEven(halfWidth, halfHeight, tuning)
    if (square) {
        halfWidth = (halfWidth + halfHeight) / 2f
        halfHeight = halfWidth
    }
    val along = direction(angle) * halfWidth
    val down = direction(angle + 90f) * halfHeight
    return FittedShape(
        if (square) SharedPdfShapeKind.SQUARE else SharedPdfShapeKind.RECTANGLE,
        closedOutline(listOf(center - along - down, center + along - down, center + along + down, center - along + down)),
        center,
    )
}

/**
 * Corners spread evenly around a circle, [stepsApart] places from one to the
 * next. Returns the regular polygon's centre, radius and first angle, turned so
 * that a side is level when it nearly is.
 */
private fun evenRing(corners: List<ShapePoint>, tuning: SharedPdfShapeTuning, stepsApart: Int = 1): Ring? {
    val center = corners.middle()
    val radius = corners.map { (it - center).length }.average().toFloat()
    if (corners.any { abs((it - center).length - radius) > radius * 0.25f }) return null
    val step = 360f * stepsApart / corners.size
    val turns = corners.indices.map { i ->
        val a = corners[i] - center
        val b = corners[(i + 1) % corners.size] - center
        atan2(a.cross(b), a.dot(b)) * 180f / PI.toFloat()
    }
    val sign = if (turns.sum() < 0f) -1f else 1f
    if (turns.any { abs(it * sign - step) > 25f }) return null
    // Average how far each corner is from its even place.
    val drift = corners.mapIndexed { i, corner -> direction((corner - center).degrees - sign * step * i) }
        .reduce { a, b -> a + b }.degrees
    return Ring(center, radius, drift)
}

private class Ring(val center: ShapePoint, val radius: Float, val degrees: Float) {
    /** Turned so a corner points up, down or sideways when one nearly does. */
    fun upright(corners: Int, tolerance: Float): Ring {
        val tilt = (0 until corners).map { degrees + it * 360f / corners }
            .map { levelled(it, tolerance) - it }.minBy { if (it == 0f) Float.MAX_VALUE else abs(it) }
        return Ring(center, radius, degrees + tilt)
    }

    fun corner(index: Int, corners: Int, scale: Float = 1f) =
        center + direction(degrees + 360f * index / corners) * (radius * scale)
}

private fun regular(corners: List<ShapePoint>, kind: SharedPdfShapeKind, tuning: SharedPdfShapeTuning): FittedShape? {
    val ring = evenRing(corners, tuning)?.upright(corners.size, tuning.levelDegrees) ?: return null
    return FittedShape(kind, closedOutline(corners.indices.map { ring.corner(it, corners.size) }), ring.center)
}

/** The one-stroke star whose five lines cross. */
private fun fitCrossedStar(closed: List<ShapePoint>, tuning: SharedPdfShapeTuning): FittedShape? {
    val corners = closed.bestCorners(listOf(5)).single()
    return star(evenRing(corners, tuning, stepsApart = 2) ?: return null, tuning)
}

/** A star drawn around its edge: corners alternate between far and near. */
private fun outlinedStar(corners: List<ShapePoint>, tuning: SharedPdfShapeTuning): FittedShape? {
    val rings = List(2) { odd -> evenRing(corners.filterIndexed { i, _ -> i % 2 == odd }, tuning) ?: return null }
    val (inner, outer) = rings.sortedBy { it.radius }
    if (inner.radius > outer.radius * 0.75f) return null
    return star(outer, tuning)
}

private fun star(ring: Ring, tuning: SharedPdfShapeTuning): FittedShape {
    val upright = ring.upright(5, tuning.levelDegrees)
    val corners = (0 until 10).map { upright.corner(it, 10, if (it % 2 == 0) 1f else 0.382f) }
    return FittedShape(SharedPdfShapeKind.STAR, closedOutline(corners), ring.center)
}
