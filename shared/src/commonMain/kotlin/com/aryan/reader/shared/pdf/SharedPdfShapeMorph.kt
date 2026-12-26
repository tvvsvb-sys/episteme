package com.aryan.reader.shared.pdf

/** How long the drawn stroke takes to become the exact shape. */
const val SHARED_PDF_SHAPE_SETTLE_MILLIS = 180

/**
 * The way from the hand-drawn stroke to its exact shape.
 *
 * The shape may be resized while it settles. Ink is never held up: lifting the
 * pen early simply keeps the finished shape.
 */
class SharedPdfShapeMorph(drawn: List<PdfPagePoint>, shape: SharedPdfSnappedShape) {
    private val aspect = shape.pageAspectRatio
    private val start = drawn.first().timestamp
    private val from = Track(drawn, aspect).let { track -> List(STEPS + 1) { track.at(it.toFloat() / STEPS) } }
    private val isClosed = shape.outline.first().let { a -> shape.outline.last().let { b -> a.x == b.x && a.y == b.y } }

    // Where on a closed shape the drawn stroke began, and which way round it went.
    private var offset = 0f
    private var direction = 1

    init {
        if (isClosed) {
            val target = Track(shape.points, aspect).let { track -> List(STEPS) { track.at(it.toFloat() / STEPS) } }
            var best = Float.MAX_VALUE
            for (way in intArrayOf(1, -1)) for (turn in 0 until STEPS step 2) {
                var cost = 0f
                for (i in 0 until STEPS step 5) {
                    val d = pdfVisualDistance(from[i], target[(turn + way * i + STEPS) % STEPS], aspect)
                    cost += d * d
                }
                if (cost < best) {
                    best = cost
                    offset = turn.toFloat() / STEPS
                    direction = way
                }
            }
        }
    }

    /** The stroke to draw at [progress] 0..1; at 1 exactly the points of [shape]. */
    fun at(shape: SharedPdfSnappedShape, progress: Float): List<PdfPagePoint> {
        if (progress >= 1f) return shape.points
        val track = Track(shape.points, aspect)
        var time = start.toDouble()
        return List(STEPS + 1) { i ->
            val along = i.toFloat() / STEPS
            val target = track.at(if (isClosed) (offset + direction * along + 1f) % 1f else along)
            val source = from[i]
            if (i > 0) {
                // Speed sets the width of a fountain pen, so it has to change as gently as the outline.
                val drawnMillis = (source.timestamp - from[i - 1].timestamp).coerceAtLeast(1L)
                time += 1.0 / ((1f - progress) / drawnMillis + progress / STEADY_STEP_MILLIS)
            }
            source.copy(
                x = source.x + (target.x - source.x) * progress,
                y = source.y + (target.y - source.y) * progress,
                pressure = if (source.hasPressure && target.hasPressure) {
                    source.pressure + (target.pressure - source.pressure) * progress
                } else {
                    target.pressure
                },
                timestamp = time.toLong(),
            )
        }
    }

    /** A stroke that can be read at any share of its length. */
    private class Track(private val points: List<PdfPagePoint>, aspect: Float) {
        private val travelled = FloatArray(points.size).also {
            for (i in 1 until it.size) it[i] = it[i - 1] + pdfVisualDistance(points[i - 1], points[i], aspect)
        }

        fun at(share: Float): PdfPagePoint {
            val distance = travelled.last() * share
            var low = 0
            var high = points.lastIndex
            while (high - low > 1) {
                val middle = (low + high) / 2
                if (travelled[middle] <= distance) low = middle else high = middle
            }
            val a = points[low]
            val b = points[high]
            val length = travelled[high] - travelled[low]
            val u = if (length > 0f) ((distance - travelled[low]) / length).coerceIn(0f, 1f) else 0f
            return a.copy(
                x = a.x + (b.x - a.x) * u,
                y = a.y + (b.y - a.y) * u,
                timestamp = a.timestamp + ((b.timestamp - a.timestamp) * u).toLong(),
                pressure = if (a.hasPressure && b.hasPressure) a.pressure + (b.pressure - a.pressure) * u else a.pressure,
            )
        }
    }

    private companion object {
        const val STEPS = 160
        const val STEADY_STEP_MILLIS = 50f
    }
}
