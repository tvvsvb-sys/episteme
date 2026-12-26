package com.aryan.reader.shared.pdf

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * A straight ruler lying on a page: centre in normalized coords, clockwise
 * angle as seen on screen, and body [width] in page widths. It is endless, so
 * strokes can follow it across the whole page.
 */
data class SharedPdfRuler(
    val centerX: Float,
    val centerY: Float,
    val angleDegrees: Float,
    val width: Float = 0.12f,
)

/** The two drawing edges, named for a level ruler. */
enum class SharedPdfRulerEdge { ABOVE, BELOW }

data class SharedPdfRulerSnap(val point: PdfPagePoint, val edge: SharedPdfRulerEdge)

/**
 * [point] moved squarely onto the ruler's edge, or null when it is not near
 * one. "Near" is under the ruler's body or within [snapDistance] page widths
 * outside it.
 *
 * Pass the edge returned for the previous point of the same stroke as
 * [lockedEdge], so a pen drifting under the body stays on its edge instead of
 * jumping to the other one.
 */
fun snapToSharedPdfRuler(
    point: PdfPagePoint,
    ruler: SharedPdfRuler,
    pageAspectRatio: Float,
    lockedEdge: SharedPdfRulerEdge? = null,
    snapDistance: Float = 0.02f,
): SharedPdfRulerSnap? {
    val aspect = pageAspectRatio.takeIf { it.isFinite() && it > 0f } ?: 1f
    val radians = ruler.angleDegrees * PI.toFloat() / 180f
    val dirX = cos(radians)
    val dirY = sin(radians)
    // Page widths from the ruler's centre: along it, and across it.
    val dx = point.x - ruler.centerX
    val dy = (point.y - ruler.centerY) / aspect
    val across = dy * dirX - dx * dirY
    val half = ruler.width / 2f
    if (abs(across) > half + snapDistance) return null

    val edge = lockedEdge ?: if (across < 0f) SharedPdfRulerEdge.ABOVE else SharedPdfRulerEdge.BELOW
    val side = if (edge == SharedPdfRulerEdge.ABOVE) -half else half
    val edgeX = ruler.centerX - side * dirY
    val edgeY = ruler.centerY / aspect + side * dirX
    // Slide along the edge, rather than clamping x and y, to stay on the page.
    val onPageX = pageRange(edgeX, dirX, 1f) ?: return null
    val onPageY = pageRange(edgeY, dirY, 1f / aspect) ?: return null
    val from = maxOf(onPageX.start, onPageY.start)
    val to = minOf(onPageX.endInclusive, onPageY.endInclusive)
    if (from > to) return null
    val along = (dx * dirX + dy * dirY).coerceIn(from, to)
    return SharedPdfRulerSnap(
        point.copy(
            x = (edgeX + along * dirX).coerceIn(0f, 1f),
            y = ((edgeY + along * dirY) * aspect).coerceIn(0f, 1f),
        ),
        edge,
    )
}

/** Distances along a direction for which `origin + t * step` stays in 0..[limit]. */
private fun pageRange(origin: Float, step: Float, limit: Float): ClosedFloatingPointRange<Float>? {
    if (abs(step) < 1e-6f) return if (origin in 0f..limit) -Float.MAX_VALUE..Float.MAX_VALUE else null
    val a = -origin / step
    val b = (limit - origin) / step
    return minOf(a, b)..maxOf(a, b)
}
