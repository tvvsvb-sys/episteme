package com.aryan.reader.shared.pdf

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/** What the eraser takes away. Saved by [name]. */
enum class SharedPdfEraserMode {
    /** Only the ink under the eraser; the rest of the stroke stays. */
    PART,
    /** Every stroke the eraser touches. */
    STROKE,
    /** Like [PART], but only highlighter strokes. */
    HIGHLIGHTER;

    fun erases(tool: PdfInkTool): Boolean = this != HIGHLIGHTER || tool.isPdfHighlighterInk

    companion object {
        fun fromName(name: String?): SharedPdfEraserMode = entries.firstOrNull { it.name == name } ?: PART
    }
}

internal val PdfInkTool.isPdfHighlighterInk: Boolean
    get() = this == PdfInkTool.HIGHLIGHTER || this == PdfInkTool.HIGHLIGHTER_ROUND

/**
 * The area a round eraser covered between two samples: a thick line from [from]
 * to [to], or one disc when [from] is null. Distances are in page widths;
 * [pageAspectRatio] is page width over height.
 */
class SharedPdfEraserSweep(
    from: PdfPagePoint?,
    to: PdfPagePoint,
    private val radius: Float,
    pageAspectRatio: Float,
) {
    private val aspect = pageAspectRatio.takeIf { it.isFinite() && it > 0f } ?: 1f
    private val x1 = to.x
    private val y1 = to.y / aspect
    private val x0 = from?.x ?: x1
    private val y0 = from?.let { it.y / aspect } ?: y1

    /** Whether ink within these normalized bounds can be touched at all. */
    fun mayTouch(bounds: PdfPageBounds, strokeWidth: Float): Boolean {
        val reach = radius + strokeWidth / 2f
        return bounds.right >= min(x0, x1) - reach && bounds.left <= max(x0, x1) + reach &&
            bounds.bottom / aspect >= min(y0, y1) - reach && bounds.top / aspect <= max(y0, y1) + reach
    }

    /**
     * The stretches of a stroke's centre line within [reach] of the eraser's
     * edge. Positions count points: 2.5 is halfway between points 2 and 3.
     */
    fun <T> hits(points: List<T>, reader: SharedPdfInkPointReader<T>, reach: Float): List<ClosedFloatingPointRange<Float>> {
        val r = radius + reach
        val found = ArrayList<ClosedFloatingPointRange<Float>>()
        if (points.isEmpty()) return found
        var ax = reader.x(points[0])
        var ay = reader.y(points[0]) / aspect
        if (points.size == 1) {
            if (covered(ax, ay, 0f, 0f, r)) found += 0f..0f
            return found
        }
        for (i in 0 until points.lastIndex) {
            val bx = reader.x(points[i + 1])
            val by = reader.y(points[i + 1]) / aspect
            val isNear = max(ax, bx) >= min(x0, x1) - r && min(ax, bx) <= max(x0, x1) + r &&
                max(ay, by) >= min(y0, y1) - r && min(ay, by) <= max(y0, y1) + r
            if (isNear && covered(ax, ay, bx - ax, by - ay, r)) {
                val last = found.lastOrNull()
                if (last != null && i + enter <= last.endInclusive + 1e-4f) {
                    found[found.lastIndex] = last.start..max(last.endInclusive, i + leave)
                } else {
                    found += (i + enter)..(i + leave)
                }
            }
            ax = bx
            ay = by
        }
        return found
    }

    // Where along a segment the covered part begins and ends, 0..1. The area is
    // convex, so a straight segment has one covered part at most.
    private var enter = 0f
    private var leave = 0f

    private fun covered(ax: Float, ay: Float, dx: Float, dy: Float, r: Float): Boolean {
        enter = Float.MAX_VALUE
        leave = -Float.MAX_VALUE
        disc(ax - x0, ay - y0, dx, dy, r)
        val ex = x1 - x0
        val ey = y1 - y0
        val length = sqrt(ex * ex + ey * ey)
        if (length > 1e-7f) {
            disc(ax - x1, ay - y1, dx, dy, r)
            // The rectangle between the two discs, in its own axes.
            val ux = ex / length
            val uy = ey / length
            var from = 0f
            var to = 1f
            fun clip(start: Float, step: Float, low: Float, high: Float) {
                if (abs(step) < 1e-9f) {
                    if (start < low || start > high) to = -1f
                    return
                }
                val a = (low - start) / step
                val b = (high - start) / step
                from = max(from, min(a, b))
                to = min(to, max(a, b))
            }
            clip((ax - x0) * ux + (ay - y0) * uy, dx * ux + dy * uy, 0f, length)
            clip((ay - y0) * ux - (ax - x0) * uy, dy * ux - dx * uy, -r, r)
            include(from, to)
        }
        return enter <= leave
    }

    private fun disc(fx: Float, fy: Float, dx: Float, dy: Float, r: Float) {
        val a = dx * dx + dy * dy
        val c = fx * fx + fy * fy - r * r
        if (a < 1e-14f) {
            if (c <= 0f) include(0f, 1f)
            return
        }
        val b = fx * dx + fy * dy
        val inside = b * b - a * c
        if (inside < 0f) return
        val root = sqrt(inside)
        include(max(0f, (-b - root) / a), min(1f, (-b + root) / a))
    }

    private fun include(from: Float, to: Float) {
        if (from > to) return
        enter = min(enter, from)
        leave = max(leave, to)
    }
}

/**
 * How far past the eraser's edge a stroke's centre line is cut. Pens end in a
 * round tip, so cutting half a width further leaves that tip just touching the
 * eraser. The flat highlighter ends where its centre line ends.
 */
fun sharedPdfEraserReach(tool: PdfInkTool, strokeWidth: Float): Float =
    if (tool == PdfInkTool.HIGHLIGHTER) 0f else strokeWidth * sharedPdfPenPlainWidth(tool) / 2f

/** What is left of a stroke once the stretches found by [SharedPdfEraserSweep.hits] are gone, in drawing order. */
fun sharedPdfInkPiecesOutside(
    tool: PdfInkTool,
    points: List<PdfPagePoint>,
    erased: List<ClosedFloatingPointRange<Float>>,
): List<List<PdfPagePoint>> {
    if (erased.isEmpty()) return listOf(points)
    val end = points.lastIndex.toFloat()
    val pieces = ArrayList<List<PdfPagePoint>>()
    var from = 0f
    for (gap in erased) {
        if (gap.start > from) pieces += points.piece(tool, from, gap.start)
        from = gap.endInclusive
    }
    if (from < end) pieces += points.piece(tool, from, end)
    return pieces.filter { it.isNotEmpty() }
}

/**
 * The stroke from position [from] to [to]. The ends the eraser made are stored
 * so that every pen draws them as wide as the stroke was there; the ink that
 * stays must not change its look.
 */
private fun List<PdfPagePoint>.piece(tool: PdfInkTool, from: Float, to: Float): List<PdfPagePoint> {
    val hasPressure = first().hasPressure
    val blunt = sharedPdfPenTapers(tool, hasPressure)
    val firstKept = from.toInt() + 1
    val startIsCut = from > 0f
    val endIsCut = to < lastIndex
    val piece = ArrayList<PdfPagePoint>()
    if (startIsCut) {
        val start = between(from)
        piece += start
        if (blunt) piece += start
        // The original fountain pen starts each stroke at full width and thins over the next few
        // points. More points in the first few ms get that over with at once.
        if (tool == PdfInkTool.FOUNTAIN_PEN && !hasPressure && firstKept < to) {
            val next = this[firstKept]
            val steps = (next.timestamp - start.timestamp).coerceIn(0L, 8L).toInt()
            for (k in 1 until steps) {
                piece += between(from + (firstKept - from) * k / steps)
                    .copy(timestamp = start.timestamp + (next.timestamp - start.timestamp) * k / steps)
            }
        }
    } else {
        piece += first()
    }
    for (i in firstKept..lastIndex) if (i < to || (!endIsCut && i == lastIndex)) piece += this[i]
    if (endIsCut) {
        val end = between(to)
        piece += end
        if (blunt) piece += end
    }
    // Slivers below the saved precision have no direction and no visible length.
    if (piece.all { it.x == piece[0].x && it.y == piece[0].y }) return emptyList()
    return if (tool == PdfInkTool.PENCIL && !hasPressure) piece.atAverageSpeedOf(this) else piece
}

private fun List<PdfPagePoint>.between(position: Float): PdfPagePoint {
    val i = position.toInt().coerceIn(0, lastIndex)
    val a = this[i]
    val b = this[min(i + 1, lastIndex)]
    val u = position - i
    fun mix(from: Float, to: Float) = from + (to - from) * u
    return a.copy(
        x = mix(a.x, b.x),
        y = mix(a.y, b.y),
        timestamp = a.timestamp + ((b.timestamp - a.timestamp) * u).toLong(),
        pressure = if (a.hasPressure && b.hasPressure) mix(a.pressure, b.pressure) else a.pressure,
    ).withPdfInkSavedPrecision()
}

/** The original pencil is as dark as its whole stroke was slow, so a piece has to keep that average. */
private fun List<PdfPagePoint>.atAverageSpeedOf(whole: List<PdfPagePoint>): List<PdfPagePoint> {
    // On an average page shape; the ratio of two lengths of one stroke hardly depends on it.
    fun length(points: List<PdfPagePoint>) = points.zipWithNext { a, b -> pdfVisualDistance(a, b, 0.75f) }.sum()
    val total = length(whole)
    val duration = whole.last().timestamp - whole.first().timestamp
    if (total <= 0f || duration <= 0L) return this
    var travelled = 0f
    return mapIndexed { i, point ->
        if (i > 0) travelled += pdfVisualDistance(this[i - 1], point, 0.75f)
        point.copy(timestamp = first().timestamp + (duration * (travelled / total)).toLong())
    }
}
