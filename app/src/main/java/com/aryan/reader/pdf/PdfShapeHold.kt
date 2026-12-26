package com.aryan.reader.pdf

import android.os.SystemClock
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEvent
import com.aryan.reader.pdf.data.PdfAnnotation
import com.aryan.reader.shared.pdf.SHARED_PDF_SHAPE_HOLD_MILLIS
import com.aryan.reader.shared.pdf.SHARED_PDF_SHAPE_SETTLE_MILLIS
import com.aryan.reader.shared.pdf.SharedPdfPenHold
import com.aryan.reader.shared.pdf.SharedPdfShapeKind
import com.aryan.reader.shared.pdf.SharedPdfShapeMorph
import com.aryan.reader.shared.pdf.SharedPdfSnappedShape
import com.aryan.reader.shared.pdf.snapSharedPdfHeldShape
import com.aryan.reader.shared.pdf.withPdfInkSavedPrecision
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** The input queue may hold newer samples for up to a frame after the main thread was busy. */
private const val QUEUED_INPUT_MILLIS = 32L

private val ShapeSettleEasing = CubicBezierEasing(0.23f, 1f, 0.32f, 1f)

/**
 * Notices a pen that rests in place at the end of one stroke, and later whether it moves enough to
 * resize the shape. Works in screen px and event time.
 */
internal class PdfShapeHold(down: Offset, downUptimeMillis: Long, private val density: Float) {
    private var rest = SharedPdfPenHold(down.x, down.y, downUptimeMillis)
    private var lastEventMillis = downUptimeMillis

    // This rest was already looked at; only moving on and resting again asks once more.
    private var isAnswered = false
    private var isResizing = false

    /** Any input event tells the time, also one of the resting hand alone. */
    fun onEvent(uptimeMillis: Long, penPosition: Offset?) {
        lastEventMillis = maxOf(lastEventMillis, uptimeMillis)
        if (penPosition == null) return
        val next = rest.moved(penPosition.x, penPosition.y, uptimeMillis, density)
        if (next !== rest) isAnswered = false
        rest = next
    }

    /** How long to wait for the next event before the pen counts as resting: 0 is now, null is never. */
    fun millisToRest(nowMillis: Long): Long? = when {
        isAnswered -> null
        rest.isHeld(lastEventMillis) -> 0L
        // A resting pen may send nothing at all. After a busy moment there can also be movement
        // that has not been delivered yet, which must not count as rest.
        else -> maxOf(rest.remainingMillis(nowMillis), QUEUED_INPUT_MILLIS)
    }

    /** Answers a rest found by [awaitPdfInkEvent]: turns the stroke into the shape it stands for, if there is one. */
    fun onRested(drawingState: PdfDrawingState?, pageAspectRatio: Float, scope: CoroutineScope) {
        isAnswered = true
        val shape = drawingState?.snapToShape(rest, pageAspectRatio) ?: return
        scope.launch {
            animate(0f, 1f, animationSpec = tween(SHARED_PDF_SHAPE_SETTLE_MILLIS, easing = ShapeSettleEasing)) { value, _ ->
                drawingState.settleShape(shape, value)
            }
        }
    }

    /** A trembling pen, or one being lifted, leaves the shape alone. */
    fun resizesShape(penPosition: Offset): Boolean {
        if (rest.moved(penPosition.x, penPosition.y, lastEventMillis, density) !== rest) isResizing = true
        return isResizing
    }
}

/** The next event, or null once the pen has rested long enough for [PdfShapeHold.onRested]. */
internal suspend fun AwaitPointerEventScope.awaitPdfInkEvent(hold: PdfShapeHold): PointerEvent? =
    when (val wait = hold.millisToRest(SystemClock.uptimeMillis())) {
        null -> awaitPointerEvent()
        0L -> null
        else -> withTimeoutOrNull(wait) { awaitPointerEvent() }
    }

/** A hand-drawn stroke that became a shape while the pen was still down. */
internal class PdfHeldShape private constructor(
    /** What the first undo gives back. */
    val drawn: PdfAnnotation,
    private val snapped: SharedPdfSnappedShape,
) {
    private val morph = SharedPdfShapeMorph(drawn.points.map { it.toShared() }, snapped)
    private var shape = snapped
    private var grab: PdfPoint? = null
    private var progress = 0f

    /** The stroke as it is now, on its way to the exact shape. */
    fun current(): PdfAnnotation = drawn.withPoints(progress)

    fun finished(): PdfAnnotation = drawn.withPoints(1f)

    fun settle(value: Float) {
        progress = value
    }

    /** Always from the shape as it first appeared, so that rounding does not build up. */
    fun resize(point: PdfPoint) {
        val from = grab ?: point.also { grab = it }
        shape = snapped.resized(from.toShared(), point.toShared())
    }

    private fun PdfAnnotation.withPoints(progress: Float) = copy(
        points = morph.at(shape, progress).map { it.withPdfInkSavedPrecision().toAndroid() },
    )

    companion object {
        fun of(drawn: PdfAnnotation, hold: SharedPdfPenHold, pageAspectRatio: Float): PdfHeldShape? {
            val shape = snapSharedPdfHeldShape(
                points = drawn.points.map { it.toShared() },
                hold = hold,
                nowMillis = hold.sinceMillis + SHARED_PDF_SHAPE_HOLD_MILLIS,
                pageAspectRatio = pageAspectRatio,
            ) ?: return null
            // A highlighter marks lines of text; circles are for pens.
            val isHighlighter = drawn.inkType == InkType.HIGHLIGHTER || drawn.inkType == InkType.HIGHLIGHTER_ROUND
            if (isHighlighter && shape.kind != SharedPdfShapeKind.LINE) return null
            return PdfHeldShape(drawn, shape)
        }
    }
}

/**
 * How a finished stroke goes into the undo history. A shape goes in as two steps, the drawing and
 * its change into the shape, so that the first undo gives back the hand-drawn stroke.
 */
internal fun pdfInkHistoryFor(finished: PdfAnnotation, drawn: PdfAnnotation?): List<HistoryAction> =
    if (drawn == null || drawn.id != finished.id) {
        listOf(HistoryAction.Add(finished.pageIndex, finished))
    } else {
        listOf(
            HistoryAction.Add(drawn.pageIndex, drawn),
            HistoryAction.Transform(drawn.pageIndex, before = listOf(drawn), after = listOf(finished)),
        )
    }
