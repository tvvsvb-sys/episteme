package com.aryan.reader.pdf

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
     * Full screen: the page stays where it is. One finger or a resting hand never scrolls, pans, zooms
     * or turns it; two fingers still do. Whatever moves the page reads this for every event, so text
     * boxes, selection handles and links keep getting single fingers.
     */
    var isPageHeld = false

    /** Zoom and position stay as they are. Page turns and scrolling through the document go on. */
    var isZoomLocked = false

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
    }

    private fun isPenActive(uptimeMillis: Long): Boolean {
        if (pressedPenId != null) return true
        val lastActivity = lastPenActivityMillis ?: return false
        return uptimeMillis - lastActivity <= graceMillis
    }

    fun isPenPressed(pointerId: Long): Boolean = pressedPenId == pointerId

    fun isTouchRejected(pointerId: Long): Boolean = pointerId in rejectedTouches

    /** Whether the page has to ignore this touch, because it is the palm. */
    fun isTouchBlocked(pointerId: Long): Boolean = pointerId in rejectedTouches

    /** While annotating, fingers move the page instead of drawing on it. */
    fun fingersNavigate(isStylusOnlyMode: Boolean): Boolean =
        isStylusOnlyMode || isPenInUse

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
