package com.aryan.reader.pdf

import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.MutatePriority
import androidx.compose.foundation.pager.PagerState
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.changedToDownIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp

internal val PointerType.isPdfPen: Boolean
    get() = this == PointerType.Stylus || this == PointerType.Eraser

internal val PointerType.pdfInputKind: PdfInputPointerKind
    get() = when {
        isPdfPen -> PdfInputPointerKind.PEN
        this == PointerType.Touch -> PdfInputPointerKind.TOUCH
        else -> PdfInputPointerKind.OTHER
    }

internal fun PdfPenInputPolicy.blocksAnyTouchOf(event: PointerEvent): Boolean =
    event.changes.any { isTouchBlocked(it.id.value) }

/**
 * Feeds [policy] and consumes the touches it blocks.
 *
 * Must wrap everything that reacts to touches on the document. It works in the Initial pass, so
 * the pager, the zoom and pan detectors and the tap detectors all find a resting hand's events
 * already consumed. The lambdas are captured once and have to read live state.
 */
internal fun Modifier.pdfPenInputGuard(
    policy: PdfPenInputPolicy,
    isInkMode: () -> Boolean,
    onTouchTakeover: (PdfTouchTakeover) -> Unit,
    onHeldPageTurn: (direction: Int) -> Unit,
): Modifier = pointerInput(policy) {
    try {
        awaitPointerEventScope {
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val uptimeMillis = event.changes.firstOrNull()?.uptimeMillis ?: continue
                val pointers = event.changes.map {
                    PdfInputPointer(
                        id = it.id.value,
                        kind = it.type.pdfInputKind,
                        pressed = it.pressed,
                        x = it.position.x,
                        y = it.position.y,
                    )
                }
                val takeover = policy.onPointerEvent(
                    pointers = pointers,
                    uptimeMillis = uptimeMillis,
                    isInkMode = isInkMode(),
                )
                if (takeover != PdfTouchTakeover.NONE) onTouchTakeover(takeover)
                val pageTurn = policy.onHeldPageEvent(
                    pointers = pointers,
                    uptimeMillis = uptimeMillis,
                    touchSlopPx = viewConfiguration.touchSlop,
                    swipeDistancePx = HELD_PAGE_SWIPE_DISTANCE.toPx(),
                    doubleTapTimeoutMillis = viewConfiguration.doubleTapTimeoutMillis,
                )
                if (pageTurn != 0) onHeldPageTurn(pageTurn)
                event.changes.forEach {
                    if (policy.isTouchBlocked(it.id.value)) it.consume()
                }
            }
        }
    } finally {
        policy.onPointersLost()
    }
}

private const val PAGE_RETURN_DURATION_MS = 120
private val HELD_PAGE_SWIPE_DISTANCE = 48.dp

/** Puts the page back that the resting hand was dragging when the pen arrived. */
internal suspend fun PagerState.returnToSettledPage() {
    if (!isScrollInProgress) return
    val page = settledPage
    // Only this priority ends the drag, and it has to last until the page is back: the pager
    // answers a lost drag with a fling of its own, which could still go to the next page.
    scroll(MutatePriority.PreventUserInput) {
        val pageStep = layoutInfo.pageSize + layoutInfo.pageSpacing
        val distance = (page - currentPage - currentPageOffsetFraction) * pageStep
        var travelled = 0f
        animate(0f, distance, animationSpec = tween(PAGE_RETURN_DURATION_MS)) { value, _ ->
            travelled += scrollBy(value - travelled)
        }
    }
    scrollToPage(page)
}

/**
 * Runs [block] for every pointer that goes down and may draw or edit ink.
 *
 * Unlike `awaitEachGesture` this does not wait for all pointers to lift between strokes: the hand
 * rests on the page for a whole line of handwriting, and each pen stroke has to start regardless.
 *
 * While [block] runs its pointer owns the stroke in [policy]. If the detector is torn down the
 * ownership is left in place for the caller's cleanup to settle.
 */
internal suspend fun PointerInputScope.awaitEachPdfInkDown(
    policy: PdfPenInputPolicy,
    isStylusOnlyMode: Boolean,
    block: suspend AwaitPointerEventScope.(down: PointerInputChange) -> Unit,
) {
    awaitPointerEventScope {
        var event = awaitPointerEvent()
        while (true) {
            val downs = event.changes.filter {
                it.changedToDownIgnoreConsumed() &&
                    policy.mayStartStroke(it.id.value, it.type.pdfInputKind, isStylusOnlyMode)
            }
            val down = downs.firstOrNull { it.type.isPdfPen } ?: downs.firstOrNull()
            if (down != null) {
                policy.onStrokeStarted(down.id.value, down.type.pdfInputKind)
                block(down)
                policy.onStrokeFinished(down.id.value)
            }
            // The event that ended a palm's stroke can be the one that brought the pen down.
            event = if (currentEvent !== event) currentEvent else awaitPointerEvent()
        }
    }
}

/**
 * Tells writing from tapping where a pen landed on something it can tap, such as a link.
 *
 * Returns true once the pen moved past the touch slop, or false when it lifted before that or
 * something else claimed it. Until then nothing is consumed, so a tap still reaches its target.
 */
internal suspend fun AwaitPointerEventScope.awaitPdfPenWriting(
    policy: PdfPenInputPolicy,
    down: PointerInputChange,
): Boolean {
    while (true) {
        val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id }
        if (change == null && policy.isPenPressed(down.id.value)) continue
        if (change == null || !change.pressed || change.isConsumed) return false
        if ((change.position - down.position).getDistance() > viewConfiguration.touchSlop) {
            change.consume()
            return true
        }
    }
}
