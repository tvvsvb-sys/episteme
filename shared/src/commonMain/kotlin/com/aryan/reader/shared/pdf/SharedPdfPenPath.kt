package com.aryan.reader.shared.pdf

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path

/** Reads a platform's own point type without copying the stroke. */
interface SharedPdfInkPointReader<T> {
    fun x(point: T): Float
    fun y(point: T): Float
    fun timestamp(point: T): Long
    fun pressure(point: T): Float
    fun tilt(point: T): Float
}

object SharedPdfPagePointReader : SharedPdfInkPointReader<PdfPagePoint> {
    override fun x(point: PdfPagePoint) = point.x
    override fun y(point: PdfPagePoint) = point.y
    override fun timestamp(point: PdfPagePoint) = point.timestamp
    override fun pressure(point: PdfPagePoint) = point.pressure
    override fun tilt(point: PdfPagePoint) = point.tilt
}

/** Pressure is all or nothing for a stroke, so its first point answers for all of them. */
fun <T> sharedPdfUsesPenGeometry(tool: PdfInkTool, points: List<T>, reader: SharedPdfInkPointReader<T>): Boolean =
    points.isNotEmpty() && sharedPdfUsesPenGeometry(tool, reader.pressure(points[0]) >= 0f)

fun sharedPdfPenColor(tool: PdfInkTool, color: Color): Color = color.copy(alpha = color.alpha * sharedPdfPenAlpha(tool))

/** Every contour of a stroke, in page units. Null when the tool draws the original way. */
fun <T> sharedPdfPenContours(
    tool: PdfInkTool,
    points: List<T>,
    reader: SharedPdfInkPointReader<T>,
    strokeWidthNorm: Float,
    pageAspect: Float,
    sink: (SharedPdfInkContours) -> Unit,
): Boolean {
    if (!sharedPdfUsesPenGeometry(tool, points, reader)) return false
    val stroke = SharedPdfPenStroke(tool, strokeWidthNorm, reader.pressure(points[0]) >= 0f)
    stroke.addPoints(points, 0, reader, pageAspect)
    val tail = SharedPdfInkContours()
    stroke.update(SharedPdfInkContours(), tail, sink)
    sink(tail)
    return true
}

/** The stroke as one path in pixels, or null when the tool draws the original way. */
fun <T> sharedPdfPenPath(
    tool: PdfInkTool,
    points: List<T>,
    reader: SharedPdfInkPointReader<T>,
    strokeWidth: Float,
    pageWidthPx: Float,
    pageHeightPx: Float,
): Path? {
    if (!sharedPdfUsesPenGeometry(tool, points, reader)) return null
    val path = Path()
    val scale = pageWidthPx / SHARED_PDF_PEN_UNITS_PER_PAGE
    sharedPdfPenContours(
        tool, points, reader, SharedPdfInkRenderer.effectiveStrokeWidthNorm(strokeWidth, pageWidthPx), pageHeightPx / pageWidthPx,
    ) { path.addContours(it, scale) }
    return path
}

private fun <T> SharedPdfPenStroke.addPoints(points: List<T>, from: Int, reader: SharedPdfInkPointReader<T>, pageAspect: Float) {
    for (i in from until points.size) {
        val point = points[i]
        addPoint(
            x = reader.x(point) * SHARED_PDF_PEN_UNITS_PER_PAGE,
            y = reader.y(point) * SHARED_PDF_PEN_UNITS_PER_PAGE * pageAspect,
            timestamp = reader.timestamp(point),
            pressure = reader.pressure(point),
            tilt = reader.tilt(point),
        )
    }
}

private fun Path.addContours(contours: SharedPdfInkContours, scale: Float) {
    val xy = contours.xy
    for (c in 0 until contours.contourCount) {
        val start = contours.start(c)
        moveTo(xy[start * 2] * scale, xy[start * 2 + 1] * scale)
        for (i in start + 1 until contours.end(c)) lineTo(xy[i * 2] * scale, xy[i * 2 + 1] * scale)
        close()
    }
}

/**
 * The stroke under the pen, kept between frames.
 *
 * Finished parts stay in paths that are never touched again; each frame only
 * reshapes the short tail. Draw [paths] in order with one opaque colour, or
 * [singlePath] when the colour is translucent, so overlaps do not show.
 */
class SharedPdfLivePenStroke<T>(private val reader: SharedPdfInkPointReader<T>) {
    private var stroke: SharedPdfPenStroke? = null
    private var tool: PdfInkTool? = null
    private var strokeWidth = 0f
    private var widthPx = 0f
    private var heightPx = 0f
    private var first: T? = null
    private val finished = ArrayList<Path>()
    private val tailPath = Path()
    private val joined = Path()
    private val scratch = SharedPdfInkContours()
    private val tail = SharedPdfInkContours()
    private val onFinished: (SharedPdfInkContours) -> Unit = { contours ->
        finished += Path().apply { addContours(contours, widthPx / SHARED_PDF_PEN_UNITS_PER_PAGE) }
    }

    val finishedPaths: List<Path> get() = finished
    val livePath: Path get() = tailPath

    fun reset() {
        stroke = null
        first = null
        finished.clear()
        tailPath.rewind()
    }

    /** Brings the outline up to date with [points]; false when the tool draws the original way. */
    fun sync(tool: PdfInkTool, points: List<T>, strokeWidth: Float, pageWidthPx: Float, pageHeightPx: Float): Boolean {
        if (pageWidthPx <= 0f || pageHeightPx <= 0f || !sharedPdfUsesPenGeometry(tool, points, reader)) {
            reset()
            return false
        }
        val current = stroke
        val sameStroke = current != null && this.tool == tool && this.strokeWidth == strokeWidth &&
            widthPx == pageWidthPx && heightPx == pageHeightPx && first == points[0] && points.size >= current.pointCount
        val active = if (current != null && sameStroke) current else {
            reset()
            this.tool = tool
            this.strokeWidth = strokeWidth
            widthPx = pageWidthPx
            heightPx = pageHeightPx
            first = points[0]
            SharedPdfPenStroke(
                tool, SharedPdfInkRenderer.effectiveStrokeWidthNorm(strokeWidth, pageWidthPx), reader.pressure(points[0]) >= 0f,
            ).also { stroke = it }
        }
        active.addPoints(points, active.rewindToSettled(), reader, pageHeightPx / pageWidthPx)
        active.update(scratch, tail, onFinished)
        tailPath.rewind()
        tailPath.addContours(tail, pageWidthPx / SHARED_PDF_PEN_UNITS_PER_PAGE)
        return true
    }

    fun singlePath(): Path {
        joined.rewind()
        for (i in finished.indices) joined.addPath(finished[i])
        joined.addPath(tailPath)
        return joined
    }
}
