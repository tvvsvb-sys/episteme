package com.aryan.reader.pdf

import kotlin.math.abs
import kotlin.math.hypot

/**
 * How long after the pen last touched or hovered over the page a new touch is still
 * treated as the resting hand.
 */
internal const val PDF_PEN_TOUCH_REJECTION_GRACE_MS = 500L

internal enum class PdfInputPointerKind { TOUCH, PEN, OTHER }

internal data class PdfInputPointer(
    val id: Long,
    val kind: PdfInputPointerKind,
    val pressed: Boolean,
    val x: Float = 0f,
    val y: Float = 0f,
)

/**
 * The tool a pen draws with. While reading, the pen writes without switching to edit mode first,
 * so a selected tool that does not draw gives way to the pen used last.
 */
internal fun pdfPenInkTool(
    isEditMode: Boolean,
    selectedTool: InkType,
    lastPenTool: InkType,
): InkType = when {
    isEditMode -> selectedTool
    selectedTool == InkType.TEXT || selectedTool == InkType.SELECT || selectedTool == InkType.ERASER -> lastPenTool
    else -> selectedTool
}

/** What an accepted touch was doing when the pen showed that it is the resting hand. */
internal enum class PdfTouchTakeover { NONE, GESTURE, STROKE }

/**
 * Decides who owns the page while the reader is written on: the pen, a drawing finger, or the
 * page navigation gestures.
 *
 * One instance serves the whole reader, not one page. In two-page view the hand can rest on one
 * page while the pen writes on the other, and each page's own gesture detector only sees the
 * pointers that landed on it.
 *
 * Plain state on purpose: gesture detectors read it live for every event, so a change here never
 * restarts a detector and never recomposes the reader.
 */
internal class PdfPenInputPolicy(
    private val graceMillis: Long = PDF_PEN_TOUCH_REJECTION_GRACE_MS,
) {
    private var pressedPenId: Long? = null
    private val pressedTouches = mutableSetOf<Long>()

    // A rejected touch stays rejected until it lifts, however long the hand rests there.
    private val rejectedTouches = mutableSetOf<Long>()
    private val liftedTouches = mutableSetOf<Long>()
    private var lastPenActivityMillis: Long? = null
    private var isPenInUse = false

    /**
     * The reader switched finger writing on themselves, so it stays on next to a pen. Without that a
     * pen seen once means that fingers are for reading. The resting hand is rejected either way.
     */
    var isFingerWritingChosen = false

    /**
     * While true the page stays where it is: one finger never scrolls, pans, zooms or turns it, and
     * only a two-finger horizontal swipe turns the page. The pen and a drawing finger are not
     * affected. Off unless a full-screen writing mode asks for it.
     */
    var isPageHeld = false
    private val heldTouchStarts = mutableMapOf<Long, PdfInputPointer>()
    private var isHeldGestureBlocked = false
    private var canHeldSwipeTurnPage = false
    private var lastHeldTouchUpMillis: Long? = null

    private var strokePointerId: Long? = null
    private var strokePointerKind = PdfInputPointerKind.OTHER

    /**
     * Feeds one pointer event, before any page gesture sees it.
     *
     * [isInkMode] is true while a page is being annotated. The pen also writes on a page that is
     * being read, but only its first contact there tells that it is used for writing.
     *
     * The result asks the caller to undo what the palm did so far: [PdfTouchTakeover.STROKE] ink
     * to discard, or [PdfTouchTakeover.GESTURE] for a touch that may be dragging the page. It is
     * reported once, and stroke ownership is released before the pen starts.
     */
    fun onPointerEvent(
        pointers: List<PdfInputPointer>,
        uptimeMillis: Long,
        isInkMode: Boolean,
    ): PdfTouchTakeover {
        val acceptedTouches = pressedTouches - rejectedTouches

        // Kept through the lift event itself, so that the lift cannot act as a tap.
        rejectedTouches -= liftedTouches
        liftedTouches.clear()

        for (pointer in pointers) {
            when (pointer.kind) {
                PdfInputPointerKind.PEN -> {
                    // There is one pen. Under a new id it is still the same pen, and what it
                    // reported under the old id is over.
                    pressedPenId = if (pointer.pressed) pointer.id else null
                    lastPenActivityMillis = uptimeMillis
                    if (isInkMode || pointer.pressed) isPenInUse = true
                }

                PdfInputPointerKind.TOUCH -> {
                    if (pointer.pressed) {
                        pressedTouches += pointer.id
                    } else {
                        pressedTouches -= pointer.id
                        liftedTouches += pointer.id
                    }
                }

                PdfInputPointerKind.OTHER -> Unit
            }
        }

        // All touches, not only those in this event: the pen can arrive in an event of its own.
        if (isPenActive(uptimeMillis)) rejectedTouches += pressedTouches

        if (strokePointerKind == PdfInputPointerKind.TOUCH && strokePointerId in rejectedTouches) {
            strokePointerId = null
            return PdfTouchTakeover.STROKE
        }
        return if (acceptedTouches.any { it in rejectedTouches }) {
            PdfTouchTakeover.GESTURE
        } else {
            PdfTouchTakeover.NONE
        }
    }

    /** The event stream stopped (detector restart); no further lift events can be expected. */
    fun onPointersLost() {
        pressedPenId = null
        pressedTouches.clear()
        rejectedTouches.clear()
        liftedTouches.clear()
        clearHeldGesture()
    }

    private fun isPenActive(uptimeMillis: Long): Boolean {
        if (pressedPenId != null) return true
        val lastActivity = lastPenActivityMillis ?: return false
        return uptimeMillis - lastActivity <= graceMillis
    }

    fun isPenPressed(pointerId: Long): Boolean = pressedPenId == pointerId

    fun isTouchRejected(pointerId: Long): Boolean = pointerId in rejectedTouches

    /** Whether the page has to ignore this touch: it is the palm, or the page is held. */
    fun isTouchBlocked(pointerId: Long): Boolean =
        pointerId in rejectedTouches || (isHeldGestureBlocked && pointerId in heldTouchStarts)

    /**
     * Applies [isPageHeld] to the touches of an event that [onPointerEvent] has already seen.
     *
     * Returns the page turn a two-finger swipe asks for: 1 for the next page, -1 for the previous
     * one, 0 for none. One gesture turns at most one page.
     */
    fun onHeldPageEvent(
        pointers: List<PdfInputPointer>,
        uptimeMillis: Long,
        touchSlopPx: Float,
        swipeDistancePx: Float,
        doubleTapTimeoutMillis: Long,
    ): Int {
        // Cleared on the event after the lift, so that the lift is still blocked.
        val touches = pointers.filter { it.kind == PdfInputPointerKind.TOUCH }
        val isGestureOver = heldTouchStarts.keys.none { id ->
            id in pressedTouches || touches.any { it.id == id }
        }
        if (isGestureOver || !isPageHeld) clearHeldGesture()
        if (!isPageHeld) return 0

        val pressed = touches.filter { it.pressed }
        if (touches.isNotEmpty() && pressedTouches.isEmpty()) lastHeldTouchUpMillis = uptimeMillis

        val newTouches = pressed.filter { it.id !in heldTouchStarts }
        if (newTouches.isNotEmpty()) {
            val lastUp = lastHeldTouchUpMillis
            // The second tap of a double tap would zoom.
            if (heldTouchStarts.isEmpty() && lastUp != null && uptimeMillis - lastUp <= doubleTapTimeoutMillis) {
                isHeldGestureBlocked = true
            }
            newTouches.forEach { heldTouchStarts[it.id] = it }
            // Every finger is measured from the moment the last one landed.
            pressed.forEach { heldTouchStarts[it.id] = it }
            canHeldSwipeTurnPage = heldTouchStarts.size == 2
        }

        if (pressedTouches.size > 1) {
            isHeldGestureBlocked = true
        } else {
            val drawsWithFinger = strokePointerId != null && strokePointerKind == PdfInputPointerKind.TOUCH
            if (drawsWithFinger) {
                isHeldGestureBlocked = false
                return 0
            }
            if (pressed.any { movedBy(it).let { (dx, dy) -> hypot(dx, dy) > touchSlopPx } }) {
                isHeldGestureBlocked = true
            }
        }

        if (!canHeldSwipeTurnPage || pressed.size != 2 || pressed.any { it.id in rejectedTouches }) return 0
        val (firstDx, firstDy) = movedBy(pressed[0])
        val (secondDx, secondDy) = movedBy(pressed[1])
        val dx = (firstDx + secondDx) / 2f
        val dy = (firstDy + secondDy) / 2f
        // Both fingers have to travel, or one side of a pinch would count as a swipe.
        val bothSwipe = firstDx * secondDx > 0f && minOf(abs(firstDx), abs(secondDx)) > swipeDistancePx / 2f
        if (!bothSwipe || abs(dx) <= swipeDistancePx || abs(dx) <= abs(dy) * 1.5f) return 0
        canHeldSwipeTurnPage = false
        return if (dx < 0f) 1 else -1
    }

    private fun movedBy(touch: PdfInputPointer): Pair<Float, Float> {
        val start = heldTouchStarts[touch.id] ?: return 0f to 0f
        return touch.x - start.x to touch.y - start.y
    }

    private fun clearHeldGesture() {
        heldTouchStarts.clear()
        isHeldGestureBlocked = false
        canHeldSwipeTurnPage = false
    }

    /** While annotating, fingers move the page instead of drawing on it. */
    fun fingersNavigate(isStylusOnlyMode: Boolean): Boolean =
        isStylusOnlyMode || (isPenInUse && !isFingerWritingChosen)

    /** This touch only closed a panel: until it lifts it neither writes nor moves the page. */
    fun rejectTouch(pointerId: Long) {
        rejectedTouches += pointerId
    }

    /** Whether a pointer that just went down may draw. The pen always may, even over a palm. */
    fun mayStartStroke(
        pointerId: Long,
        kind: PdfInputPointerKind,
        isStylusOnlyMode: Boolean,
    ): Boolean = kind != PdfInputPointerKind.TOUCH ||
        (
            !fingersNavigate(isStylusOnlyMode) &&
                pointerId !in rejectedTouches &&
                pressedTouches.none { it != pointerId }
            )

    fun onStrokeStarted(pointerId: Long, kind: PdfInputPointerKind) {
        strokePointerId = pointerId
        strokePointerKind = kind
    }

    /** Only the owner releases the stroke; a palm stroke the pen replaced must not end the pen's. */
    fun onStrokeFinished(pointerId: Long) {
        if (strokePointerId == pointerId) strokePointerId = null
    }

    fun ownsStroke(pointerId: Long): Boolean = strokePointerId == pointerId

    /** A finger stroke ends when the pen took over or a second finger landed anywhere. */
    fun mayContinueTouchStroke(pointerId: Long): Boolean =
        ownsStroke(pointerId) && pressedTouches.none { it != pointerId }
}
