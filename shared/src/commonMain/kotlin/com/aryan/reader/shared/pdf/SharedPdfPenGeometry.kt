package com.aryan.reader.shared.pdf

import kotlin.math.PI
import kotlin.math.acos
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Pen strokes are shaped in units of 1/2048 of the page width and only then
 * scaled to a screen or a PDF. Live ink, saved ink and exports therefore get
 * the same outline at any zoom.
 */
const val SHARED_PDF_PEN_UNITS_PER_PAGE = 2048f

/** Newest points of a live stroke that later samples can still move. */
const val SHARED_PDF_INK_UNSETTLED_POINTS = SHARED_PDF_INK_SMOOTHING_HALF_WINDOW + 1

/** Tools whose outline [SharedPdfPenStroke] draws; other tools and old strokes keep their original look. */
fun sharedPdfUsesPenGeometry(tool: PdfInkTool, strokeHasPressure: Boolean): Boolean = when (tool) {
    PdfInkTool.GEL_PEN,
    PdfInkTool.CALLIGRAPHY_PEN,
    PdfInkTool.BRUSH,
    PdfInkTool.MARKER -> true
    PdfInkTool.PEN,
    PdfInkTool.FOUNTAIN_PEN,
    PdfInkTool.PENCIL -> strokeHasPressure
    else -> false
}

/**
 * Pens that narrow towards both ends of a stroke. An end that is stored twice, with one position and
 * one time, was cut and stays blunt: the ink next to an eraser keeps the width it had, and a closed
 * shape has no thin spot at its joint. The pen itself never produces such a pair.
 */
fun sharedPdfPenTapers(tool: PdfInkTool, strokeHasPressure: Boolean): Boolean =
    strokeHasPressure && profileFor(tool).taperLength > 0f

/** Usual width of a pen's ink as a multiple of the chosen stroke width. */
internal fun sharedPdfPenPlainWidth(tool: PdfInkTool): Float =
    if (sharedPdfUsesPenGeometry(tool, strokeHasPressure = true)) profileFor(tool).plainWidth else 1f

/** Opacity a pen adds on top of its colour. Marker ink builds up where strokes cross. */
fun sharedPdfPenAlpha(tool: PdfInkTool): Float = if (tool == PdfInkTool.MARKER) 0.86f else 1f

/** Closed polygons, all wound the same way, meant for one non-zero fill. */
class SharedPdfInkContours {
    var xy = FloatArray(256)
        private set
    private var starts = IntArray(16)
    var vertexCount = 0
        private set
    var contourCount = 0
        private set

    fun clear() {
        vertexCount = 0
        contourCount = 0
    }

    fun begin() {
        if (contourCount == starts.size) starts = starts.copyOf(starts.size * 2)
        starts[contourCount++] = vertexCount
    }

    fun add(x: Float, y: Float) {
        if (vertexCount * 2 == xy.size) xy = xy.copyOf(xy.size * 2)
        xy[vertexCount * 2] = x
        xy[vertexCount * 2 + 1] = y
        vertexCount++
    }

    fun start(contour: Int): Int = starts[contour]
    fun end(contour: Int): Int = if (contour + 1 < contourCount) starts[contour + 1] else vertexCount
}

/** How one pen turns pressure, speed and tilt into a nib. Widths are multiples of the chosen stroke width. */
private class PenProfile(
    val minWidth: Float,
    val maxWidth: Float,
    /** Width used when a stroke carries no pressure at all. */
    val plainWidth: Float,
    /** Short axis of the nib relative to the long one; 1 is round. */
    val nibRatio: Float = 1f,
    val nibAngle: Float = 0f,
    val taperLength: Float = 0f,
    val taperTip: Float = 1f,
    val speedThinning: Float = 0f,
    val grain: Boolean = false,
)

private val BALLPOINT = PenProfile(0.74f, 1.16f, 1f)
private val GEL = PenProfile(0.92f, 0.92f, 0.92f)
private val FOUNTAIN = PenProfile(0.34f, 1.55f, 1f, taperLength = 2.2f, taperTip = 0.35f, speedThinning = 260f)
private val CALLIGRAPHY = PenProfile(1.5f, 2.0f, 1.75f, nibRatio = 0.13f, nibAngle = (-PI / 4).toFloat())
private val BRUSH = PenProfile(0.16f, 2.6f, 1f, taperLength = 4.5f, taperTip = 0.12f)
private val PENCIL = PenProfile(0.7f, 1.0f, 1f, grain = true)
private val MARKER = PenProfile(1.75f, 1.95f, 1.85f, nibRatio = 0.62f, nibAngle = (-PI / 2.6).toFloat())

private fun profileFor(tool: PdfInkTool): PenProfile = when (tool) {
    PdfInkTool.GEL_PEN -> GEL
    PdfInkTool.FOUNTAIN_PEN -> FOUNTAIN
    PdfInkTool.CALLIGRAPHY_PEN -> CALLIGRAPHY
    PdfInkTool.BRUSH -> BRUSH
    PdfInkTool.PENCIL -> PENCIL
    PdfInkTool.MARKER -> MARKER
    else -> BALLPOINT
}

/**
 * The outline of one stroke, built as points arrive.
 *
 * Settled ink is cut into chunks of [CHUNK_NODES] centreline nodes. A finished
 * chunk is emitted once and never revisited; only the tail, whose length does
 * not depend on how long the stroke already is, is rebuilt for each frame.
 * Feeding a stroke point by point or all at once yields the same contours.
 */
class SharedPdfPenStroke(
    private val tool: PdfInkTool,
    strokeWidthNorm: Float,
    private val hasPressure: Boolean,
) {
    private val profile = profileFor(tool)
    private val baseWidth = strokeWidthNorm * SHARED_PDF_PEN_UNITS_PER_PAGE

    // Centreline points.
    private var px = FloatArray(64)
    private var py = FloatArray(64)
    private var pt = LongArray(64)
    private var pw = FloatArray(64)
    private var pd = FloatArray(64)
    private var speed = FloatArray(64)
    private var lastNode = IntArray(64)
    private var points = 0
    private var settledPoints = 0

    // Flattened curve. nd is pencil darkness, ns the distance travelled.
    private var nx = FloatArray(256)
    private var ny = FloatArray(256)
    private var nw = FloatArray(256)
    private var nd = FloatArray(256)
    private var ns = FloatArray(256)
    private var nodes = 0
    private var finishedChunks = 0

    private val nib = nibDirections()

    /** Number of points received so far, settled or not. */
    val pointCount: Int get() = points

    /** Drops every point after the settled ones so the caller can feed the revised tail again. */
    fun rewindToSettled(): Int {
        points = settledPoints
        return settledPoints
    }

    /** [x] and [y] are in page units: normalized position times the page width in units, and its height. */
    fun addPoint(x: Float, y: Float, timestamp: Long, pressure: Float, tilt: Float) {
        if (points == px.size) growPoints()
        val i = points++
        px[i] = x
        py[i] = y
        pt[i] = timestamp
        val p = if (pressure >= 0f) pressure else 0.5f
        var width = if (hasPressure) profile.minWidth + (profile.maxWidth - profile.minWidth) * p else profile.plainWidth
        var dark = 0.40f + 0.62f * p
        speed[i] = 0f
        if (i > 0) {
            val blend = min(1f, (timestamp - pt[i - 1]).coerceAtLeast(0L) / 40f)
            speed[i] = speed[i - 1] + (segmentSpeed(i, speed[i - 1]) - speed[i - 1]) * blend
        }
        if (i == 2 && startIsCut()) {
            // The pen was already moving where the eraser cut, so there is no speeding up to show.
            speed[2] = segmentSpeed(2, speed[2])
            pw[0] *= speedWidth(speed[2])
            pw[1] = pw[0]
        }
        width *= speedWidth(speed[i])
        if (profile.grain && tilt > TILT_START) {
            // Laid on its side a pencil shades: wide and pale.
            val lean = min(1f, (tilt - TILT_START) / TILT_RANGE)
            width *= 1f + 1.6f * lean
            dark *= 1f - 0.35f * lean
        }
        width *= baseWidth
        if (i > 0) {
            // The outline may only widen or narrow gradually along the line, whatever the input does.
            val dx = x - px[i - 1]
            val dy = y - py[i - 1]
            val room = MAX_WIDTH_SLOPE * sqrt(dx * dx + dy * dy)
            width = width.coerceIn(pw[i - 1] - room, pw[i - 1] + room)
        }
        pw[i] = width
        pd[i] = dark
    }

    /** Page widths per ms on the way to point [i]; [fallback] when both points carry the same time. */
    private fun segmentSpeed(i: Int, fallback: Float): Float {
        val dt = pt[i] - pt[i - 1]
        return if (dt <= 0L) fallback else distance(px[i - 1], py[i - 1], px[i], py[i]) / SHARED_PDF_PEN_UNITS_PER_PAGE / dt
    }

    private fun speedWidth(speed: Float): Float =
        if (profile.speedThinning > 0f) max(0.55f, 1f / (1f + speed * profile.speedThinning)) else 1f

    private fun sameSample(i: Int, j: Int) = px[i] == px[j] && py[i] == py[j] && pt[i] == pt[j]
    private fun startIsCut() = points > 2 && sameSample(0, 1)
    private fun endIsCut() = points > 2 && sameSample(points - 1, points - 2)

    /**
     * Rebuilds what the new points changed. Chunks that became final are passed to
     * [onFinished] one by one; the unfinished rest replaces the contents of [tail].
     */
    fun update(scratch: SharedPdfInkContours, tail: SharedPdfInkContours, onFinished: (SharedPdfInkContours) -> Unit) {
        tail.clear()
        if (points == 0) return
        val keep = max(0, settledPoints - 2)
        if (settledPoints == 0) {
            nodes = 0
            addNode(px[0], py[0], pw[0], pd[0])
            lastNode[0] = 0
        } else {
            nodes = lastNode[keep] + 1
        }
        for (segment in keep until points - 1) addSegment(segment)
        bluntStart = startIsCut()
        bluntEnd = endIsCut()
        settledPoints = max(settledPoints, points - SHARED_PDF_INK_UNSETTLED_POINTS)
        if (nodes == 1) {
            // A tap reports the light pressure of first contact; a dot still has to be seen.
            addNib(tail, px[0], py[0], max(pw[0], MIN_DOT_WIDTH * profile.plainWidth * baseWidth))
            return
        }

        // Nodes up to here can no longer move; a chunk also needs its following node for the joint.
        val finalNodes = if (settledPoints < 2) 0 else lastNode[settledPoints - 2] + 1
        while (true) {
            val end = (finishedChunks + 1) * CHUNK_NODES
            if (end + 1 >= finalNodes) break
            val settledLength = ns[finalNodes - 1]
            if (settledLength * TAPER_SHARE < taperUnits || settledLength - ns[end] <= taperUnits) break
            scratch.clear()
            emit(end - CHUNK_NODES, end, scratch)
            onFinished(scratch)
            finishedChunks++
        }
        // Same chunk cuts as above, so finishing the stroke changes nothing.
        var from = finishedChunks * CHUNK_NODES
        while (from < nodes - 1) {
            val to = min(nodes - 1, from + CHUNK_NODES)
            emit(from, to, tail)
            from = to
        }
    }

    private var bluntStart = false
    private var bluntEnd = false
    private val taperUnits = if (hasPressure) profile.taperLength * baseWidth else 0f

    private fun addSegment(i: Int) {
        val x0 = px[i]
        val y0 = py[i]
        val x3 = px[i + 1]
        val y3 = py[i + 1]
        val chord = distance(x0, y0, x3, y3)
        if (chord < 1e-3f) {
            lastNode[i + 1] = nodes - 1
            return
        }
        tangent(i)
        val x1 = x0 + tangentX / 3f
        val y1 = y0 + tangentY / 3f
        tangent(i + 1)
        val x2 = x3 - tangentX / 3f
        val y2 = y3 - tangentY / 3f
        // Enough steps to stay within FLATNESS of the true curve.
        val bend = max(distance(x0 + x2, y0 + y2, 2 * x1, 2 * y1), distance(x1 + x3, y1 + y3, 2 * x2, 2 * y2))
        val steps = ceil(sqrt(0.75f * bend / FLATNESS)).toInt().coerceIn(1, 16)
        for (k in 1..steps) {
            val u = k.toFloat() / steps
            val v = 1f - u
            val a = v * v * v
            val b = 3f * v * v * u
            val c = 3f * v * u * u
            val d = u * u * u
            addNode(
                a * x0 + b * x1 + c * x2 + d * x3,
                a * y0 + b * y1 + c * y2 + d * y3,
                pw[i] + (pw[i + 1] - pw[i]) * u,
                pd[i] + (pd[i + 1] - pd[i]) * u,
            )
        }
        lastNode[i + 1] = nodes - 1
    }

    private var tangentX = 0f
    private var tangentY = 0f

    /** The rule of [buildPdfInkCubicSegments], without its allocations. */
    private fun tangent(i: Int) {
        if (i == 0 || i == points - 1) {
            val a = if (i == 0) 0 else i - 1
            tangentX = px[a + 1] - px[a]
            tangentY = py[a + 1] - py[a]
            return
        }
        tangentX = 0f
        tangentY = 0f
        val ix = px[i] - px[i - 1]
        val iy = py[i] - py[i - 1]
        val ox = px[i + 1] - px[i]
        val oy = py[i + 1] - py[i]
        val il = sqrt(ix * ix + iy * iy)
        val ol = sqrt(ox * ox + oy * oy)
        if (il <= 1e-4f || ol <= 1e-4f || ix * ox + iy * oy <= 0f) return
        val dx = ix / il + ox / ol
        val dy = iy / il + oy / ol
        val scale = min(il, ol) / sqrt(dx * dx + dy * dy)
        tangentX = dx * scale
        tangentY = dy * scale
    }

    private fun addNode(x: Float, y: Float, width: Float, dark: Float) {
        val i = nodes
        var travelled = 0f
        if (i > 0) {
            val step = distance(nx[i - 1], ny[i - 1], x, y)
            if (step < 1e-4f) return
            travelled = ns[i - 1] + step
        }
        if (i == nx.size) {
            val size = i * 2
            nx = nx.copyOf(size); ny = ny.copyOf(size); nw = nw.copyOf(size); nd = nd.copyOf(size); ns = ns.copyOf(size)
        }
        nx[i] = x
        ny[i] = y
        nw[i] = width
        nd[i] = dark
        ns[i] = travelled
        nodes = i + 1
    }

    private fun widthAt(i: Int): Float {
        if (taperUnits <= 0f) return nw[i]
        val total = ns[nodes - 1]
        val length = min(taperUnits, total * TAPER_SHARE)
        if (length <= 0f) return nw[i]
        var width = nw[i]
        if (!bluntStart) width *= taper(ns[i] / length)
        if (!bluntEnd) width *= taper((total - ns[i]) / length)
        return width
    }

    private fun taper(u: Float): Float {
        if (u >= 1f) return 1f
        val v = 1f - u
        return profile.taperTip + (1f - profile.taperTip) * (1f - v * v)
    }

    private fun emit(from: Int, to: Int, out: SharedPdfInkContours) {
        if (profile.grain) emitGrain(from, to, out) else emitSolid(from, to, out)
    }

    // ---- Solid ink ---------------------------------------------------------

    private var left = FloatArray(CHUNK_NODES * 2 + 4)
    private var right = FloatArray(CHUNK_NODES * 2 + 4)
    private var edges = 0
    private var offsetX = 0f
    private var offsetY = 0f

    /** Point of the nib furthest along the normal of travel direction ([dx], [dy]). */
    private fun nibOffset(dx: Float, dy: Float, width: Float) {
        val normalX = dy
        val normalY = -dx
        val a = width / 2f
        val b = a * profile.nibRatio
        val along = normalX * nibCos + normalY * nibSin
        val across = -normalX * nibSin + normalY * nibCos
        val length = sqrt(a * a * along * along + b * b * across * across).coerceAtLeast(1e-6f)
        val u = a * a * along / length
        val v = b * b * across / length
        offsetX = u * nibCos - v * nibSin
        offsetY = u * nibSin + v * nibCos
    }

    private fun putEdge(node: Int, dx: Float, dy: Float) {
        nibOffset(dx, dy, widthAt(node))
        left[edges * 2] = nx[node] + offsetX
        left[edges * 2 + 1] = ny[node] + offsetY
        right[edges * 2] = nx[node] - offsetX
        right[edges * 2 + 1] = ny[node] - offsetY
        edges++
    }

    /** True while both edges move forward; a tight bend folds the inner one back. */
    private fun edgesAdvance(dx: Float, dy: Float): Boolean {
        val b = (edges - 1) * 2
        val a = b - 2
        return (left[b] - left[a]) * dx + (left[b + 1] - left[a + 1]) * dy > 0f &&
            (right[b] - right[a]) * dx + (right[b + 1] - right[a + 1]) * dy > 0f
    }

    private fun flushStrip(out: SharedPdfInkContours) {
        if (edges >= 2) {
            out.begin()
            for (i in 0 until edges) out.add(left[i * 2], left[i * 2 + 1])
            for (i in edges - 1 downTo 0) out.add(right[i * 2], right[i * 2 + 1])
        }
        edges = 0
    }

    private var dirX = 0f
    private var dirY = 0f

    private fun direction(segment: Int) {
        val dx = nx[segment + 1] - nx[segment]
        val dy = ny[segment + 1] - ny[segment]
        val length = sqrt(dx * dx + dy * dy)
        dirX = dx / length
        dirY = dy / length
    }

    /**
     * A ribbon between the two edges of the moving nib, broken by a full nib
     * print wherever the path turns too tightly for the ribbon to bend.
     */
    private fun emitSolid(from: Int, to: Int, out: SharedPdfInkContours) {
        edges = 0
        addNib(out, nx[from], ny[from], widthAt(from))
        direction(from)
        var dx = dirX
        var dy = dirY
        putEdge(from, dx, dy)
        for (i in from until to) {
            var nextX = dx
            var nextY = dy
            var joinX = dx
            var joinY = dy
            var sharp = false
            if (i + 1 < to) {
                direction(i + 1)
                nextX = dirX
                nextY = dirY
                val turn = dx * nextX + dy * nextY
                sharp = turn < SHARP_TURN_COSINE
                if (!sharp) {
                    val scale = 1f / sqrt(2f + 2f * turn)
                    joinX = (dx + nextX) * scale
                    joinY = (dy + nextY) * scale
                }
            }
            putEdge(i + 1, joinX, joinY)
            if (!edgesAdvance(dx, dy)) {
                // Print this step square to its own direction and start afresh after it.
                edges--
                flushStrip(out)
                addNib(out, nx[i], ny[i], widthAt(i))
                putEdge(i, dx, dy)
                putEdge(i + 1, dx, dy)
                sharp = true
            }
            if (sharp && i + 1 < to) {
                flushStrip(out)
                addNib(out, nx[i + 1], ny[i + 1], widthAt(i + 1))
                putEdge(i + 1, nextX, nextY)
            }
            dx = nextX
            dy = nextY
        }
        flushStrip(out)
        addNib(out, nx[to], ny[to], widthAt(to))
    }

    private val nibCos = cos(profile.nibAngle)
    private val nibSin = sin(profile.nibAngle)

    /** Unit circle for nib prints, with just enough corners for the widest nib this stroke can use. */
    private fun nibDirections(): FloatArray {
        val radius = max(0.5f, profile.maxWidth * baseWidth / 2f)
        val corners = ceil(PI / acos(1.0 - min(0.5, FLATNESS / radius.toDouble()))).toInt().coerceIn(8, 40)
        return FloatArray(corners * 2) { i ->
            val angle = 2 * PI * (i / 2) / corners
            (if (i % 2 == 0) cos(angle) else sin(angle)).toFloat()
        }
    }

    private fun addNib(out: SharedPdfInkContours, x: Float, y: Float, width: Float) {
        val a = width / 2f
        val b = a * profile.nibRatio
        out.begin()
        for (i in 0 until nib.size / 2) {
            val u = nib[i * 2] * a
            val v = nib[i * 2 + 1] * b
            out.add(x + u * nibCos - v * nibSin, y + u * nibSin + v * nibCos)
        }
    }

    // ---- Pencil ------------------------------------------------------------

    private val grainSize = (baseWidth / 9f).coerceIn(0.9f, 1.7f)

    /**
     * Graphite as many short parallel flecks. Whether a spot takes graphite is
     * decided by a fixed paper grain and the pressure there, so darkness needs
     * no transparency and exports to PDF as plain filled shapes.
     */
    private fun emitGrain(from: Int, to: Int, out: SharedPdfInkContours) {
        var widest = 0f
        for (i in from..to) widest = max(widest, nw[i])
        val lanes = ceil(widest / grainSize).toInt().coerceIn(3, 20)
        for (lane in 0 until lanes) {
            val u0 = 2f * lane / lanes - 1f
            val u1 = 2f * (lane + 1) / lanes - 1f
            val middle = (u0 + u1) / 2f
            edges = 0
            for (i in from until to) {
                direction(i)
                val length = ns[i + 1] - ns[i]
                val cells = ceil(length / (grainSize * 1.5f)).toInt().coerceAtLeast(1)
                for (cell in 0 until cells) {
                    val a = cell.toFloat() / cells
                    val b = (cell + 1f) / cells
                    val m = (a + b) / 2f
                    val halfWidth = (nw[i] + (nw[i + 1] - nw[i]) * m) / 2f
                    val centerX = nx[i] + (nx[i + 1] - nx[i]) * m
                    val centerY = ny[i] + (ny[i + 1] - ny[i]) * m
                    val dark = nd[i] + (nd[i + 1] - nd[i]) * m
                    // The rim of the lead touches less paper than its middle.
                    val cover = dark * (1.1f - 0.45f * middle * middle * middle * middle)
                    val inked = paperGrain(centerX + dirY * middle * halfWidth, centerY - dirX * middle * halfWidth) < cover
                    if (!inked) {
                        flushStrip(out)
                        continue
                    }
                    if (edges == 0) putLane(i, a, u0, u1)
                    if (edges * 2 + 2 >= left.size) {
                        flushStrip(out)
                        putLane(i, a, u0, u1)
                    }
                    putLane(i, b, u0, u1)
                }
            }
            flushStrip(out)
        }
    }

    private fun putLane(segment: Int, u: Float, lane0: Float, lane1: Float) {
        val x = nx[segment] + (nx[segment + 1] - nx[segment]) * u
        val y = ny[segment] + (ny[segment + 1] - ny[segment]) * u
        val half = (nw[segment] + (nw[segment + 1] - nw[segment]) * u) / 2f
        left[edges * 2] = x + dirY * half * lane1
        left[edges * 2 + 1] = y - dirX * half * lane1
        right[edges * 2] = x + dirY * half * lane0
        right[edges * 2 + 1] = y - dirX * half * lane0
        edges++
    }

    /** Repeatable noise 0..1 fixed to the page, so strokes over one spot catch the same grain. */
    private fun paperGrain(x: Float, y: Float): Float {
        var h = floor(x / grainSize).toInt() * 374761393 + floor(y / grainSize).toInt() * 668265263
        h = (h xor (h ushr 13)) * 1274126177
        return ((h xor (h ushr 16)) and 0xFFFF) / 65536f
    }

    private fun growPoints() {
        val size = points * 2
        px = px.copyOf(size); py = py.copyOf(size); pt = pt.copyOf(size)
        pw = pw.copyOf(size); pd = pd.copyOf(size); speed = speed.copyOf(size); lastNode = lastNode.copyOf(size)
    }

    private fun distance(x0: Float, y0: Float, x1: Float, y1: Float): Float {
        val dx = x1 - x0
        val dy = y1 - y0
        return sqrt(dx * dx + dy * dy)
    }

    companion object {
        const val CHUNK_NODES = 96
        private const val FLATNESS = 0.05f
        private const val SHARP_TURN_COSINE = 0.5f

        /** Most the width may change per unit of travel: 0.3 px of edge movement for each px drawn. */
        const val MAX_WIDTH_SLOPE = 0.6f

        /** Each taper takes at most this share of a short stroke, so ticks and dots keep a body. */
        private const val TAPER_SHARE = 0.4f
        private const val MIN_DOT_WIDTH = 0.8f
        private const val TILT_START = 0.8f
        private const val TILT_RANGE = 0.4f
    }
}
