package com.aryan.reader.pdf

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.unit.IntSize
import com.aryan.reader.shared.pdf.PdfPagePoint
import com.aryan.reader.shared.pdf.SharedPdfInkSample
import com.aryan.reader.shared.pdf.SharedPdfRuler
import com.aryan.reader.shared.pdf.SharedPdfRulerEdge
import com.aryan.reader.shared.pdf.snapToSharedPdfRuler
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.round
import kotlin.math.sin

internal const val RULER_HEIGHT_DP = 72f
private const val RULER_LENGTH_DP = 640f
private const val RULER_SMALL_LENGTH_DP = 330f
private const val HANDLE_INSET_DP = 34f
private const val HANDLE_RADIUS_DP = 26f

/** How far outside an edge a pen still lands on it, and how far past the ends. */
private const val SNAP_DP = 28f
private const val END_DP = 20f
private const val UPRIGHT_SNAP_DEGREES = 2f

/**
 * The ruler on the glass over the pages: it keeps its place on the screen while the page below it
 * is zoomed, scrolled or turned, so it works the same in every view.
 *
 * All positions are pixels of the reader area, [area]. The ink rule itself is [SharedPdfRuler],
 * which here gets the reader area as its page.
 */
@Stable
internal class PdfRulerState {
    var isShown: Boolean by mutableStateOf(false)
        private set
    var center: Offset by mutableStateOf(Offset.Unspecified)
        private set

    /** Clockwise from level, -90 to 90. */
    var angleDegrees: Float by mutableFloatStateOf(0f)
        private set
    var area: IntSize by mutableStateOf(IntSize.Zero)
        private set
    private var density = 1f

    /** Where the reader area is, to translate positions of pages that are zoomed or moved. */
    internal var coordinates: LayoutCoordinates? = null

    val heightPx: Float get() = RULER_HEIGHT_DP * density
    val lengthPx: Float
        get() = (if (area.width < 600 * density) RULER_SMALL_LENGTH_DP else RULER_LENGTH_DP) * density

    fun show(isShown: Boolean) {
        this.isShown = isShown
        touches.clear()
        if (isShown && center == Offset.Unspecified && area != IntSize.Zero) {
            center = Offset(area.width / 2f, area.height * 0.46f)
            angleDegrees = -8f
        }
    }

    fun turnTo(degrees: Float) {
        angleDegrees = halfTurn(degrees)
    }

    /** The reader area was laid out, or turned; the ruler stays within reach. */
    fun onArea(size: IntSize, density: Float) {
        this.density = density
        area = size
        if (center != Offset.Unspecified) center = kept(center) else if (isShown) show(true)
    }

    private fun kept(point: Offset) =
        Offset(point.x.coerceIn(0f, area.width.toFloat()), point.y.coerceIn(0f, area.height.toFloat()))

    /** Along the ruler from its middle, and across it, downwards when it is level. */
    private fun local(point: Offset): Offset {
        val radians = angleDegrees * PI.toFloat() / 180f
        val d = point - center
        return Offset(d.x * cos(radians) + d.y * sin(radians), d.y * cos(radians) - d.x * sin(radians))
    }

    // ---- Touch -------------------------------------------------------------

    internal class Touch(val id: Long, val position: Offset, val isPressed: Boolean)

    private val touches = LinkedHashMap<Long, Offset>()
    private var isTurning = false

    // Not rounded to the marks yet, so that a slow turn can leave them again.
    private var freeAngle = 0f

    internal fun isOnBody(point: Offset, slackDp: Float = 0f): Boolean {
        if (!isShown || center == Offset.Unspecified) return false
        val p = local(point)
        return abs(p.x) <= lengthPx / 2f + slackDp * density && abs(p.y) <= heightPx / 2f + slackDp * density
    }

    private fun isOnHandle(point: Offset): Boolean =
        (local(point) - Offset(lengthPx / 2f - HANDLE_INSET_DP * density, 0f)).getDistance() <= HANDLE_RADIUS_DP * density

    /**
     * Follows the fingers: one moves the ruler, or turns it by its handle; two do both. Returns the
     * touches that belong to the ruler and must not reach the page. While [isPenActive] the hand
     * resting on the ruler does not move it.
     */
    internal fun onTouches(changed: List<Touch>, isPenActive: Boolean): Set<Long> {
        val mine = HashSet<Long>()
        val before = LinkedHashMap(touches)
        for (touch in changed) {
            val isKnown = touch.id in touches
            if (isKnown) mine += touch.id
            if (!touch.isPressed) {
                touches -= touch.id
            } else if (isKnown) {
                touches[touch.id] = touch.position
            } else if (!isPenActive && touches.size < 2 && isOnBody(touch.position, if (touches.isEmpty()) 0f else 40f)) {
                if (touches.isEmpty()) isTurning = isOnHandle(touch.position)
                freeAngle = angleDegrees
                touches[touch.id] = touch.position
                mine += touch.id
            }
        }
        if (isPenActive || touches.isEmpty() || touches.keys != before.keys) {
            if (touches.isEmpty()) isTurning = false
            return mine
        }
        val now = touches.values.toList()
        val old = touches.keys.map { before.getValue(it) }
        if (now.size == 2) {
            val turn = directionOf(now[1] - now[0]) - directionOf(old[1] - old[0])
            val pivotBefore = (old[0] + old[1]) / 2f
            val pivotNow = (now[0] + now[1]) / 2f
            val shown = angleDegrees
            turnFreely(turn)
            // The ruler turns about the fingers, by as much as it really turned.
            val radians = (angleDegrees - shown) * PI.toFloat() / 180f
            val arm = center - pivotBefore
            center = kept(
                pivotNow + Offset(arm.x * cos(radians) - arm.y * sin(radians), arm.x * sin(radians) + arm.y * cos(radians))
            )
        } else if (isTurning) {
            turnFreely(directionOf(now[0] - center) - directionOf(old[0] - center))
        } else {
            center = kept(center + now[0] - old[0])
        }
        return mine
    }

    private fun directionOf(v: Offset) = atan2(v.y, v.x) * 180f / PI.toFloat()

    private fun turnFreely(degrees: Float) {
        freeAngle = halfTurn(freeAngle + degrees)
        val mark = round(freeAngle / 45f) * 45f
        angleDegrees = halfTurn(if (abs(freeAngle - mark) < UPRIGHT_SNAP_DEGREES) mark else freeAngle)
    }

    /** A ruler looks the same after half a turn. */
    private fun halfTurn(degrees: Float): Float {
        var d = degrees % 180f
        if (d > 90f) d -= 180f
        if (d <= -90f) d += 180f
        return d
    }

    // ---- Ink ---------------------------------------------------------------

    /**
     * The guide for a stroke that starts at [position], or null when it starts away from the ruler.
     * Decided once, so a stroke never jumps onto the ruler or off it on the way.
     *
     * [strokeWidthPx] is the width on the screen: the ink touches the edge from outside, as with a
     * real ruler, instead of hiding half under it.
     */
    fun guideFor(position: Offset, strokeWidthPx: Float, page: LayoutCoordinates?): PdfRulerGuide? {
        if (!isShown || center == Offset.Unspecified || area.width <= 0 || area.height <= 0) return null
        val here = coordinates
        val isTranslated = page != null && here != null && page.isAttached && here.isAttached
        val toArea: (Offset) -> Offset = if (isTranslated) { p -> here!!.localPositionOf(page!!, p) } else { p -> p }
        val toPage: (Offset) -> Offset = if (isTranslated) { p -> page!!.localPositionOf(here!!, p) } else { p -> p }
        val start = toArea(position)
        if (abs(local(start).x) > lengthPx / 2f + END_DP * density) return null
        val ruler = SharedPdfRuler(
            centerX = center.x / area.width,
            centerY = center.y / area.height,
            angleDegrees = angleDegrees,
            width = (heightPx + strokeWidthPx) / area.width,
        )
        val guide = PdfRulerGuide(ruler, Offset(area.width.toFloat(), area.height.toFloat()), toArea, toPage)
        return guide.takeIf { it.start(start, SNAP_DP * density / area.width) }
    }
}

/** Keeps one stroke on one edge of the ruler. Positions are those of the page's pointer input. */
internal class PdfRulerGuide(
    private val ruler: SharedPdfRuler,
    private val area: Offset,
    private val toArea: (Offset) -> Offset,
    private val toPage: (Offset) -> Offset,
) {
    private var edge: SharedPdfRulerEdge? = null

    internal fun start(position: Offset, snapDistance: Float): Boolean {
        edge = snapToSharedPdfRuler(normalized(position), ruler, area.x / area.y, snapDistance = snapDistance)?.edge
        return edge != null
    }

    private fun normalized(p: Offset) = PdfPagePoint(p.x / area.x, p.y / area.y)

    fun along(position: Offset): Offset {
        val snapped = snapToSharedPdfRuler(
            normalized(toArea(position)), ruler, area.x / area.y, lockedEdge = edge, snapDistance = Float.MAX_VALUE / 4f,
        ) ?: return position
        return toPage(Offset(snapped.point.x * area.x, snapped.point.y * area.y))
    }

    fun along(sample: SharedPdfInkSample): SharedPdfInkSample = sample.copy(position = along(sample.position))
}

/** A hand that rests on the ruler while writing lies there a moment longer than the pen. */
private const val PEN_REST_MILLIS = 500L

/**
 * Takes the touches on the ruler before the page sees them. Put it on the reader area, outside
 * `pdfPenInputGuard`; the overlay itself takes no touches, so the pen can write right up to it.
 *
 * [onClaimed] gets every new touch of the ruler, for detectors that look at touches others consumed.
 */
internal fun Modifier.pdfRulerTouches(state: PdfRulerState, onClaimed: (pointerId: Long) -> Unit): Modifier =
    pointerInput(state) {
        val claimed = HashSet<Long>()
        var penMillis: Long? = null
        awaitPointerEventScope {
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                if (!state.isShown) {
                    claimed.clear()
                    continue
                }
                val now = event.changes.firstOrNull()?.uptimeMillis ?: continue
                if (event.changes.any { it.type.isPdfPen }) penMillis = now
                val mine = state.onTouches(
                    event.changes.filter { it.type == PointerType.Touch }
                        .map { PdfRulerState.Touch(it.id.value, it.position, it.pressed) },
                    isPenActive = penMillis?.let { now - it <= PEN_REST_MILLIS } == true,
                )
                for (change in event.changes) {
                    if (change.id.value !in mine) continue
                    if (claimed.add(change.id.value)) onClaimed(change.id.value)
                    change.consume()
                    if (!change.pressed) claimed -= change.id.value
                }
            }
        }
    }
