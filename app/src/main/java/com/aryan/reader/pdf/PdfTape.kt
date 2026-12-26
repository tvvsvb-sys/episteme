package com.aryan.reader.pdf

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerInputChange
import com.aryan.reader.pdf.data.PdfAnnotation
import com.aryan.reader.shared.pdf.SharedPdfTape
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.util.UUID
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot

/*
 * Tape over an answer. How it is stored, and why, is told at SharedPdfTape: a thick opaque pen
 * stroke that is known as tape by its id. Here is what the reader does with it.
 */

internal val PdfAnnotation.isTape: Boolean get() = type == AnnotationType.INK && SharedPdfTape.isTape(id)

/** Colour and height of new tape. [height] is in page widths, like stroke widths. */
internal data class PdfTapeLook(val color: Color, val height: Float)

/** Anything shorter was a slip of the pen, not a strip. In page widths. */
private const val MIN_TAPE_LENGTH = 14f / 600f

/** How far around thin tape a tap still counts, so that a finger can hit it. */
internal const val TAPE_TOUCH_HEIGHT_DP = 44f

internal const val TAPE_PEEL_MILLIS = 320
private val PeelEasing = CubicBezierEasing(0.23f, 1f, 0.32f, 1f)

/** A level strip from where the pen landed to below where it is now, or null while it is too short. */
internal fun newPdfTape(pageIndex: Int, from: PdfPoint, to: PdfPoint, look: PdfTapeLook, id: String, nowMillis: Long): PdfAnnotation? {
    if (abs(to.x - from.x) < MIN_TAPE_LENGTH) return null
    val tape = SharedPdfTape.create(
        uniqueId = id,
        pageIndex = pageIndex,
        // From left to right, whichever way it was drawn, so that it always peels the same way.
        start = PdfPoint(minOf(from.x, to.x), from.y).toShared(),
        end = PdfPoint(maxOf(from.x, to.x), from.y).toShared(),
        thickness = look.height,
        colorArgb = 0,
        createdAtMillis = nowMillis,
        pageAspectRatio = 1f,
    )
    return PdfAnnotation(
        type = AnnotationType.INK,
        inkType = InkType.PEN,
        pageIndex = pageIndex,
        points = tape.points.map { it.toAndroid() },
        color = look.color.copy(alpha = 1f),
        strokeWidth = tape.strokeWidth,
        id = tape.id,
    )
}

/**
 * The topmost tape under [point], covering or peeled. [touchHeight] is the least height that takes
 * a tap, in page widths; [pageAspectRatio] is page width over height.
 */
internal fun pdfTapeAt(
    annotations: List<PdfAnnotation>,
    point: PdfPoint,
    touchHeight: Float,
    pageAspectRatio: Float,
): PdfAnnotation? = annotations.lastOrNull { annotation ->
    if (!annotation.isTape || annotation.points.isEmpty()) return@lastOrNull false
    val a = annotation.points.first()
    val b = annotation.points.last()
    val dx = b.x - a.x
    val dy = (b.y - a.y) / pageAspectRatio
    val length = hypot(dx, dy).coerceAtLeast(1e-6f)
    val px = point.x - a.x
    val py = (point.y - a.y) / pageAspectRatio
    val along = (px * dx + py * dy) / length
    val across = (py * dx - px * dy) / length
    along in 0f..length && abs(across) <= maxOf(annotation.strokeWidth, touchHeight) / 2f
}

/**
 * Which tapes are peeled, and the strip being laid or moved.
 *
 * Peeling belongs to this reading only and is never saved, so a book always opens covered.
 */
@Stable
internal class PdfTapeState {
    /** The tape tool is in hand: dragging lays tape instead of ink. */
    var isInHand: Boolean by mutableStateOf(false)
    var look: PdfTapeLook by mutableStateOf(PdfTapeLook(PdfTapeColors.first(), PDF_TAPE_DEFAULT_HEIGHT))

    /** The strip under the pen; it stands in for the one with the same id on the page. */
    var draft: PdfAnnotation? by mutableStateOf(null)
        private set

    // 0 covers, 1 is peeled away. Only tapes that were touched are here.
    private val peeled = mutableStateMapOf<String, Float>()
    private val open = HashSet<String>()
    private val running = HashMap<String, Job>()

    fun isPeeled(id: String): Boolean = id in open

    fun progressOf(id: String): Float = peeled[id] ?: 0f

    /** Peels the tape away or sticks it back; at any moment, also halfway. Returns whether it is now open. */
    fun toggle(id: String, scope: CoroutineScope): Boolean {
        val opens = open.add(id)
        if (!opens) open.remove(id)
        running.remove(id)?.cancel()
        running[id] = scope.launch {
            animate(progressOf(id), if (opens) 1f else 0f, animationSpec = tween(TAPE_PEEL_MILLIS, easing = PeelEasing)) { value, _ ->
                peeled[id] = value
            }
        }
        return opens
    }

    fun coverAll() {
        running.values.forEach { it.cancel() }
        running.clear()
        open.clear()
        peeled.clear()
    }

    internal fun drag(strip: PdfAnnotation?) {
        draft = strip
    }
}

/** Yours to change in the tray; the approved colours, in order. */
internal val PdfTapeColors =
    listOf(0xFFE3A78F, 0xFF93C2A8, 0xFFA3B8E6, 0xFFE8C964, 0xFFC2A7DA, 0xFFB9C0BC).map { Color(it) }

internal const val PDF_TAPE_DEFAULT_HEIGHT = 32f / 600f
internal val PdfTapeHeights = 24f / 600f..60f / 600f

/**
 * One gesture with the tape tool, from a [down] the ink detector accepted: a drag over empty page
 * lays a strip, a drag on tape moves it, a tap peels it.
 */
internal suspend fun AwaitPointerEventScope.runPdfTapeSession(
    down: PointerInputChange,
    policy: PdfPenInputPolicy,
    pageIndex: Int,
    pageAspectRatio: Float,
    /** Width of the page on the screen now, in the pixels of this pointer input. */
    pageWidthPx: Float,
    tapes: PdfTapeState,
    editor: PdfInkEditor,
    toPage: (Offset) -> PdfPoint?,
    onTap: (tapeId: String) -> Unit,
) {
    val from = toPage(down.position) ?: return
    val held = pdfTapeAt(editor.page(pageIndex), from, TAPE_TOUCH_HEIGHT_DP * density / pageWidthPx, pageAspectRatio)
    val id = held?.id ?: UUID.randomUUID().toString()
    val now = System.currentTimeMillis()
    var isDrag = false
    var isFinished = false
    try {
        while (true) {
            val event = awaitPointerEvent()
            if (policy.endsSelectionSession(event, down.id)) return
            val change = event.changes.firstOrNull { it.id == down.id }
            if (change == null && policy.isPenPressed(down.id.value)) continue
            if (change == null || !change.pressed) break
            change.consume()
            if (!isDrag && (change.position - down.position).getDistance() > viewConfiguration.touchSlop) isDrag = true
            val to = toPage(change.position)
            if (isDrag && to != null) {
                tapes.drag(
                    held?.movedOnPageBy(to.x - from.x, to.y - from.y)
                        ?: newPdfTape(pageIndex, from, to, tapes.look, id, now)
                )
            }
        }
        isFinished = true
    } finally {
        val strip = tapes.draft
        tapes.drag(null)
        if (isFinished && isDrag && strip != null) editor.layTape(pageIndex, strip, moved = held)
    }
    if (isFinished && !isDrag && held != null) onTap(held.id)
}

private fun PdfAnnotation.movedOnPageBy(dx: Float, dy: Float): PdfAnnotation =
    applyPdfSelectionTransform(listOf(this), setOf(id), PdfSelectionTransform.Move(dx, dy), 1f).single()

internal fun PdfInkEditor.layTape(pageIndex: Int, strip: PdfAnnotation, moved: PdfAnnotation?) {
    val page = page(pageIndex)
    if (moved == null) {
        commit(pageIndex, page + strip, HistoryAction.Add(pageIndex, strip), "tape_add")
    } else if (strip != moved) {
        commit(
            pageIndex, restorePdfAnnotationsById(page, listOf(strip)),
            HistoryAction.Transform(pageIndex, listOf(moved), listOf(strip)), "tape_move",
        )
    }
}

/** All tape of a page, over its writing. [widthPx] and [heightPx] are the page's size here. */
internal fun DrawScope.drawPdfTapes(page: List<PdfAnnotation>, pageIndex: Int, state: PdfTapeState?, widthPx: Float, heightPx: Float) {
    val draft = state?.draft?.takeIf { it.pageIndex == pageIndex }
    for (tape in page) {
        if (tape.id == draft?.id) continue
        drawPdfTape(tape, state?.progressOf(tape.id) ?: 0f, widthPx, heightPx)
    }
    if (draft != null) drawPdfTape(draft, state.progressOf(draft.id), widthPx, heightPx)
}

private fun DrawScope.drawPdfTape(tape: PdfAnnotation, peeled: Float, widthPx: Float, heightPx: Float) {
    if (tape.points.isEmpty()) return
    val a = tape.points.first().let { Offset(it.x * widthPx, it.y * heightPx) }
    val b = tape.points.last().let { Offset(it.x * widthPx, it.y * heightPx) }
    val length = (b - a).getDistance()
    val height = tape.strokeWidth * widthPx
    if (length < 0.5f || height < 0.5f) return
    val color = tape.color.copy(alpha = 1f)
    // One unit is what 1 px is on a page 600 wide, so the look does not depend on the zoom.
    val unit = widthPx / 600f
    withTransform({
        translate(a.x, a.y - height / 2f)
        rotate(Math.toDegrees(atan2(b.y - a.y, b.x - a.x).toDouble()).toFloat(), Offset(0f, height / 2f))
    }) {
        if (peeled > 0f) {
            // Shows where the answer is, and where to tap to cover it again.
            drawRoundRect(
                Color(0xFF6B7A72), Offset.Zero, Size(length, height), CornerRadius(4f * unit),
                alpha = 0.6f * peeled,
                style = Stroke(1.6f * unit, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f * unit, 5f * unit))),
            )
        }
        val stuck = length * (1f - peeled)
        if (peeled < 0.995f) {
            drawRect(Color(0x33141E19), Offset(0f, unit), Size(stuck, height + 1.5f * unit))
            drawRect(color, Offset.Zero, Size(stuck, height))
            drawTapeStripes(Rect(0f, 0f, stuck, height), unit)
        }
        if (peeled > 0.02f && peeled < 1f) {
            val flap = length * 0.88f * peeled
            withTransform({
                translate(0f, -peeled * 14f * unit)
                rotate(peeled * 5f, Offset(stuck, height / 2f))
            }) {
                val fade = ((1f - peeled) / 0.4f).coerceIn(0f, 1f)
                val topLeft = Offset(stuck - flap, 0f)
                drawRect(color, topLeft, Size(flap, height), alpha = fade)
                drawRect(
                    Brush.horizontalGradient(
                        0f to Color.White.copy(alpha = 0.62f), 0.8f to Color.White.copy(alpha = 0.2f), 1f to Color.Black.copy(alpha = 0.14f),
                        startX = stuck - flap, endX = stuck,
                    ),
                    topLeft, Size(flap, height), alpha = fade,
                )
            }
        }
    }
}

private fun DrawScope.drawTapeStripes(area: Rect, unit: Float) {
    val step = 14.3f * unit
    val lean = area.height * 0.466f
    clipRect(area.left, area.top, area.right, area.bottom) {
        var x = -lean
        while (x < area.right + lean) {
            drawLine(Color.White.copy(alpha = 0.34f), Offset(x + lean, area.top), Offset(x, area.bottom), 5f * unit)
            x += step
        }
    }
}
