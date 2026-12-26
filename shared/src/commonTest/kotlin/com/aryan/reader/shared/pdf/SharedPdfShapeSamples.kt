package com.aryan.reader.shared.pdf

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * Generated pen strokes for tuning and guarding draw-and-hold shapes. They are
 * a model of sloppy drawing, not recordings of a real pen. Equal seeds give
 * equal strokes. Coordinates are page widths until [ShapeSample] is built.
 *
 * @property expected null for handwriting, which must never become a shape
 * @property ideal the shape the stroke was a rough version of
 */
internal class ShapeSample(
    val name: String,
    val expected: SharedPdfShapeKind?,
    val points: List<PdfPagePoint>,
    val aspect: Float,
    val ideal: List<ShapePoint>,
) {
    /** Plays the pen samples through the hold detector, as the drawing gesture does. */
    fun play(
        holdMillis: Long = SHARED_PDF_SHAPE_HOLD_MILLIS,
        jitterDp: Float = SHARED_PDF_PEN_HOLD_JITTER_DP,
        recognize: (List<PdfPagePoint>, Float) -> SharedPdfSnappedShape? = { points, aspect ->
            recognizeSharedPdfShape(points, aspect)
        },
    ): SharedPdfSnappedShape? {
        fun xDp(point: PdfPagePoint) = point.x * PAGE_WIDTH_DP
        fun yDp(point: PdfPagePoint) = point.y / aspect * PAGE_WIDTH_DP
        var hold = SharedPdfPenHold(xDp(points[0]), yDp(points[0]), points[0].timestamp)
        points.forEachIndexed { index, point ->
            hold = hold.moved(xDp(point), yDp(point), point.timestamp, density = 1f, jitterDp = jitterDp)
            if (point.timestamp - hold.sinceMillis >= holdMillis) {
                return recognize(points.subList(0, index + 1), aspect)
            }
        }
        return null
    }

    companion object {
        const val PAGE_WIDTH_DP = 800f
    }
}

internal class SharedPdfShapeSamples(seed: Int) {
    private val random = Random(seed)
    private fun between(from: Double, to: Double) = random.nextDouble(from, to)
    private fun gaussian() = sqrt(-2 * ln(1 - random.nextDouble())) * cos(2 * PI * random.nextDouble())
    private fun chance(share: Double) = random.nextDouble() < share

    fun shapes(perKind: Int): List<ShapeSample> =
        SharedPdfShapeKind.entries.flatMap { kind -> List(perKind) { shape(kind) } }

    /** Letters, digits, words, ticks and scribbles, ending with the short rests people make. */
    fun handwriting(count: Int): List<ShapeSample> = List(count) { index ->
        val (name, glyph) = GLYPHS.entries.elementAt(index % GLYPHS.size)
        writing(name, glyph, rest = naturalRest())
    }

    /** The same handwriting held on purpose, leaving out what truly looks like a shape. */
    fun heldHandwriting(count: Int): List<ShapeSample> {
        val glyphs = GLYPHS.filterKeys { it !in SHAPE_LIKE }.entries.toList()
        return List(count) { index ->
            val (name, glyph) = glyphs[index % glyphs.size]
            writing(name, glyph, rest = 1_500.0)
        }
    }

    private fun shape(kind: SharedPdfShapeKind): ShapeSample {
        val size = exp(between(ln(0.04), ln(0.3)))
        val stretch = between(0.35, 0.7)
        // Most shapes are meant to be level but come out a little turned.
        val meantLevel = chance(0.7) || kind == SharedPdfShapeKind.DIAMOND
        val tilt = when {
            meantLevel -> between(-7.0, 7.0)
            kind == SharedPdfShapeKind.SQUARE -> between(-28.0, 28.0) // further round it is a diamond
            else -> between(-90.0, 90.0)
        }
        fun ring(corners: Int, start: Double, step: Int = 1, y: Double = 1.0) = List(corners) {
            val angle = (start + 360.0 * it * step / corners) * PI / 180
            p(cos(angle), sin(angle) * y)
        }
        val closed = kind != SharedPdfShapeKind.LINE && kind != SharedPdfShapeKind.ARROW
        val corners = when (kind) {
            SharedPdfShapeKind.LINE -> listOf(p(-1.0, 0.0), p(1.0, 0.0))
            SharedPdfShapeKind.ARROW -> between(0.2, 0.5).let { barb ->
                val open = between(25.0, 45.0) * PI / 180
                val (x, y) = 1 - 2 * barb * cos(open) to 2 * barb * sin(open)
                listOf(p(-1.0, 0.0), p(1.0, 0.0), p(x, -y), p(1.0, 0.0), p(x, y))
            }
            SharedPdfShapeKind.TRIANGLE -> listOf(p(between(-0.8, 0.8), -1.0), p(1.0, 0.8), p(-1.0, 0.8))
            SharedPdfShapeKind.SQUARE -> ring(4, 45.0)
            SharedPdfShapeKind.RECTANGLE -> ring(4, 45.0, y = stretch)
            SharedPdfShapeKind.DIAMOND -> ring(4, 0.0, y = between(0.45, 1.0))
            SharedPdfShapeKind.PENTAGON -> ring(5, -90.0)
            SharedPdfShapeKind.HEXAGON -> ring(6, 0.0)
            SharedPdfShapeKind.STAR -> ring(5, -90.0, step = 2)
            SharedPdfShapeKind.CIRCLE -> ring(72, 0.0)
            SharedPdfShapeKind.ELLIPSE -> ring(72, 0.0, y = stretch)
        }.map { it * size.toFloat() }
        val round = corners.size == 72
        val ideal = (if (closed) corners + corners.first() else corners).map { it.turned(if (meantLevel) 0f else tilt.toFloat()) }

        // Corners land a little off, and a loop starts anywhere, stops short or overshoots.
        val off = if (round) 0.0 else 0.045 * size
        val placed = corners.map { it.turned(tilt.toFloat()) + p(gaussian() * off, gaussian() * off) }
        val path = if (!closed) placed else {
            val first = if (round || chance(0.7)) random.nextInt(corners.size) else -1
            val start = if (first >= 0) placed[first] else (placed[0] + placed[1]) * 0.5f
            val rest = List(placed.size) { placed[(maxOf(first, 0) + 1 + it) % placed.size] }
            val loop = listOf(start) + if (first >= 0) rest else rest + start
            val ending = between(-0.1, 0.1).toFloat()
            // Crossed stars stop at a corner, so only their end point moves.
            when {
                kind == SharedPdfShapeKind.STAR -> loop.dropLast(1) + (loop.last() + p(gaussian(), gaussian()) * (size * 0.08).toFloat())
                ending < 0 -> loop.evenlySpaced(200).take((200 * (1 + ending)).toInt())
                else -> loop + loop.evenlySpaced(200).take((200 * ending).toInt() + 1).drop(1)
            }
        }
        val drawn = if (chance(0.5)) path.map { ShapePoint(-it.x, it.y) } to ideal.map { ShapePoint(-it.x, it.y) } else path to ideal
        return sample(
            kind.name, kind, drawn.first, drawn.second,
            wobble = between(0.0, 0.08) * size, speed = between(0.15, 0.9),
            // Holding until something happens: patience differs.
            rest = 900 * exp(0.25 * gaussian()),
        )
    }

    private fun writing(name: String, glyph: String, rest: Double): ShapeSample {
        // 3 to 9 mm tall on an A4 page; now and then someone writes large.
        val height = if (chance(0.85)) between(0.014, 0.045) else between(0.045, 0.12)
        val slant = between(-0.1, 0.35)
        val narrow = between(0.75, 1.2)
        val corners = glyph.split(' ').map { it.split(',') }.map { (x, y) ->
            val up = 1 - y.toDouble() / 10
            p((x.toDouble() / 10 * narrow + up * slant + gaussian() * 0.03) * height, (-up + gaussian() * 0.03) * height)
        }
        val curved = name !in ANGULAR
        return sample(
            name, null, if (curved) corners.smooth() else corners, emptyList(),
            wobble = 0.02 * height, speed = if (chance(0.9)) between(0.08, 0.4) else between(0.01, 0.04), rest = rest,
        )
    }

    /** Usually a blink before the pen lifts, sometimes a moment of thought. */
    private fun naturalRest() = if (chance(0.04)) between(200.0, 900.0) else 80 * exp(0.7 * gaussian())

    private fun p(x: Double, y: Double) = ShapePoint(x.toFloat(), y.toFloat())

    /** Catmull-Rom through the glyph's points. */
    private fun List<ShapePoint>.smooth(): List<ShapePoint> = (0 until lastIndex).flatMap { i ->
        val (a, b, c, d) = listOf(this[maxOf(i - 1, 0)], this[i], this[i + 1], this[minOf(i + 2, lastIndex)])
        List(10) { step ->
            val t = step / 10f
            (b * 2f + (c - a) * t + (a * 2f - b * 5f + c * 4f - d) * (t * t) + (b * 3f - a - c * 3f + d) * (t * t * t)) * 0.5f
        }
    } + last()

    private fun sample(
        name: String, expected: SharedPdfShapeKind?, path: List<ShapePoint>, ideal: List<ShapePoint>,
        wobble: Double, speed: Double, rest: Double,
    ): ShapeSample {
        val aspect = listOf(0.6f, 0.707f, 0.773f, 1.414f).random(random)
        val left = path.minOf { it.x }
        val top = path.minOf { it.y }
        val width = path.maxOf { it.x } - left
        val height = path.maxOf { it.y } - top
        val origin = p(
            between(0.0, maxOf(0.01, 0.96 - width)) + 0.02 - left,
            between(0.0, maxOf(0.01, 0.96 / aspect - height)) + 0.02 - top,
        )
        // A hand wavers slowly along the stroke, in both directions.
        val waves = List(6) { Triple(between(0.5, 5.0), between(0.0, 2 * PI), gaussian() * wobble * 0.6) }
        fun waver(t: Double, from: Int) = waves.subList(from, from + 3).sumOf { (f, phase, size) -> size * sin(2 * PI * f * t + phase) / sqrt(f) }

        val length = path.pathLength()
        val points = mutableListOf<PdfPagePoint>()
        var time = 1_000L
        fun add(point: ShapePoint) {
            points += PdfPagePoint(point.x.coerceIn(0f, 1f), (point.y * aspect).coerceIn(0f, 1f), time)
            time += 8
        }
        var travelled = 0.0
        val dense = path.evenlySpaced(400)
        while (travelled < length) {
            val t = travelled / length
            val at = dense[(t * 399).toInt()]
            val before = dense[maxOf((t * 399).toInt() - 6, 0)]
            val after = dense[minOf((t * 399).toInt() + 6, 399)]
            add(at + origin + p(waver(t, 0) + gaussian() * 0.0004, waver(t, 3) + gaussian() * 0.0004))
            // The pen slows at corners and towards both ends.
            val straight = (after - before).length / maxOf((at - before).length + (after - at).length, 1e-6f)
            val ease = minOf(1.0, 0.25 + 8 * minOf(t, 1 - t))
            travelled += speed * 0.008 * ease * straight.toDouble().let { it * it }.coerceIn(0.15, 1.0)
        }
        // Resting: a tremble around a place that slowly drifts.
        val end = dense.last() + origin + p(waver(1.0, 0), waver(1.0, 3))
        val tremble = between(0.3, 1.3) / ShapeSample.PAGE_WIDTH_DP
        val drift = p(gaussian(), gaussian()) * (1.2f / ShapeSample.PAGE_WIDTH_DP)
        var x = 0.0
        var y = 0.0
        repeat((rest / 8).toInt()) { step ->
            x = 0.9 * x + 0.44 * tremble * gaussian()
            y = 0.9 * y + 0.44 * tremble * gaussian()
            add(end + drift * (step * 0.008f) + p(x, y))
        }
        return ShapeSample(name, expected, points, aspect, ideal.map { it + origin })
    }

    companion object {
        /** Handwriting that has the outline of a shape; only the hold and size tell them apart. */
        val SHAPE_LIKE = setOf("o", "0", "l", "underline", "dash", "D")
        private val ANGULAR = setOf("1", "4", "7", "k", "v", "w", "z", "x-loop", "tick", "zigzag", "M", "N", "caret", "L")

        /** Pen paths on a 10-high grid, y down. */
        private val GLYPHS = mapOf(
            "o" to "3,4 1,5 0,7 1,9 3,10 5,9 6,7 5,5 3,4",
            "0" to "3,0 1,1 0,5 1,9 3,10 5,9 6,5 5,1 3,0",
            "l" to "1,0 1,10", "underline" to "0,10 12,10 25,10", "dash" to "0,5 3,5 8,5",
            "D" to "0,0 0,5 0,10 3,10 6,8 7,5 6,2 3,0 0,0",
            "1" to "0,3 2,0 2,10", "2" to "0,2 2,0 5,1 5,4 0,10 3,9 6,10", "3" to "0,1 3,0 5,2 2,5 5,7 3,10 0,9",
            "4" to "4,0 0,6 7,6", "5" to "5,0 1,0 0,4 4,4 6,7 3,10 0,9", "6" to "5,0 1,4 0,8 3,10 5,8 4,6 1,7",
            "7" to "0,0 6,0 2,10", "8" to "5,1 2,0 1,3 5,7 3,10 0,8 4,3 5,1", "9" to "5,2 2,0 0,3 2,5 5,2 5,6 4,10",
            "a" to "5,4 1,5 0,8 2,10 5,7 5,4 5,9 7,10", "b" to "0,0 0,9 1,6 4,5 5,8 3,10 0,9",
            "c" to "5,5 2,4 0,7 2,10 5,9", "d" to "5,5 2,4 0,7 2,10 5,8 5,0 5,10", "e" to "0,7 5,6 3,4 0,6 1,9 3,10 6,9",
            "g" to "5,4 1,4 0,7 2,9 5,6 5,4 5,12 2,14 0,13", "h" to "0,0 0,10 1,6 3,4 5,6 5,10",
            "k" to "0,0 0,10 0,7 4,4 1,7 5,10", "m" to "0,4 0,10 1,5 3,5 3,10 4,5 6,5 6,10", "n" to "0,4 0,10 1,5 4,4 5,10",
            "r" to "0,4 0,10 1,5 4,4", "s" to "5,4 1,4 1,6 5,8 4,10 0,9", "u" to "0,4 0,9 3,10 5,7 5,4 5,10",
            "v" to "0,4 3,10 6,4", "w" to "0,4 2,10 4,5 6,10 8,4", "y" to "0,4 2,8 5,4 3,11 0,14", "z" to "0,4 5,4 0,10 6,10",
            "q" to "5,4 1,4 0,7 2,9 5,6 5,4 5,14 7,12", "L" to "0,0 0,10 6,10", "M" to "0,10 0,0 4,7 8,0 8,10",
            "N" to "0,10 0,0 6,10 6,0", "C" to "6,1 3,0 0,4 1,8 4,10 7,8", "S" to "6,1 3,0 0,2 3,5 6,7 3,10 0,9",
            "G" to "6,1 3,0 0,4 1,9 5,10 6,6 3,6", "U" to "0,0 0,7 3,10 6,7 6,0", "alpha" to "7,4 3,10 0,7 3,4 7,10",
            "sigma" to "8,4 3,4 0,7 3,10 6,8 4,4", "x-loop" to "0,4 6,10 6,4 0,10", "caret" to "0,10 3,5 6,10", "paren" to "2,0 0,3 0,7 2,10",
            "tick" to "0,6 3,10 9,0", "question" to "0,2 3,0 6,2 3,5 3,8", "integral" to "5,0 3,1 3,9 0,10",
            "zigzag" to "0,0 2,10 4,0 6,10 8,0 10,10 12,0", "scratch" to "0,3 12,2 0,5 12,4 1,7 12,6 0,9",
            "spiral" to "5,5 6,4 7,6 5,8 2,6 3,2 7,1 10,5 8,10 3,11 0,6 1,0",
            "wavy" to "0,8 3,6 6,8 9,6 12,8 15,6 18,8", "double underline" to "0,8 12,8 24,8 12,9 0,10 12,10 24,10",
            "word ell" to "0,8 3,6 2,4 0,7 2,10 5,7 7,1 6,0 5,5 7,10 10,7 12,1 11,0 10,5 12,10 14,9",
            "word no" to "0,4 0,10 1,5 4,4 5,10 8,7 9,4 7,6 8,10 11,9 11,5 9,4 13,5",
            "word mine" to "0,4 0,10 1,5 3,5 3,10 4,5 6,5 6,10 8,8 9,4 9,10 11,4 11,10 12,5 14,5 14,10 17,7 16,4 15,8 18,10",
        )
    }
}

/** Counts from playing samples through one recogniser. */
internal class ShapeScore(val right: Int, val wrong: Int, val missed: Int, val fitError: Double) {
    val total get() = right + wrong + missed
    override fun toString() = "right=$right wrong=$wrong missed=$missed fit=$fitError"
}

internal fun List<ShapeSample>.score(play: (ShapeSample) -> SharedPdfSnappedShape?): ShapeScore {
    var right = 0
    var wrong = 0
    val errors = mutableListOf<Double>()
    forEach { sample ->
        val shape = play(sample) ?: return@forEach
        if (shape.kind != sample.expected) wrong++ else {
            right++
            errors += sample.fitError(shape)
        }
    }
    return ShapeScore(right, wrong, size - right - wrong, if (errors.isEmpty()) 0.0 else errors.average())
}

/** Mean distance between the snapped and intended outlines, as a share of the shape's size. */
private fun ShapeSample.fitError(shape: SharedPdfSnappedShape): Double {
    val snapped = shape.points.map { ShapePoint(it.x, it.y / aspect) }
    // A crossed star snaps to its outer edge, so compare the five tips.
    val from = if (shape.kind == SharedPdfShapeKind.STAR) ideal else ideal.evenlySpaced(100)
    return from.map { p -> snapped.minOf { hypot(it.x - p.x, it.y - p.y) } }.average() / ideal.diagonal()
}
