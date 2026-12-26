package com.aryan.reader.pdf

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import com.aryan.reader.pdf.data.PdfAnnotation
import com.aryan.reader.shared.pdf.SharedPdfTape
import java.util.UUID

/** Page widths a duplicate lands down and to the right of its original. */
private const val DUPLICATE_OFFSET = 0.03f

/**
 * Everything the lasso does to the writing it holds, the same in every view.
 *
 * A selection belongs to the page it began on. Moves and style changes show at once and become one
 * undo step when they end.
 */
@Stable
internal class PdfInkSelectionEditor(
    private val editor: PdfInkEditor,
    private val pageAspectRatio: (pageIndex: Int) -> Float,
    private val isPeeledTape: (id: String) -> Boolean = { false },
    private val newId: () -> String = { UUID.randomUUID().toString() },
) {
    var selection: PdfInkSelection by mutableStateOf(PdfInkSelection())
        private set

    /** While the ink moves, resizes or turns; its actions stay out of the way then. */
    var isTransforming: Boolean by mutableStateOf(false)
        private set
    var activeRotation: Float? by mutableStateOf(null)
        private set

    /** Copied ink, kept until something else is copied, so that it can go on many pages. */
    var clipboard: List<PdfAnnotation> by mutableStateOf(emptyList())
        private set

    /** Where on which page the reader was asked to paste. */
    var pasteSpot: Pair<Int, PdfPoint>? by mutableStateOf(null)
        private set

    private var moveStart: Pair<Int, List<PdfAnnotation>>? = null
    private var styleStart: List<PdfAnnotation>? = null

    /** What the lasso can pick on this page. Peeled tape is out of the way, not out of the document. */
    fun selectable(pageIndex: Int): List<PdfAnnotation> =
        editor.page(pageIndex).filterNot { it.isTape && isPeeledTape(it.id) }

    val selected: List<PdfAnnotation>
        get() = selection.pageIndex?.let { page -> editor.page(page).filter { it.id in selection.selectedIds } }.orEmpty()

    val bounds: Rect? get() = pdfSelectionUnionBounds(selected)

    fun select(pageIndex: Int, ids: Set<String>) {
        finishStyle()
        pasteSpot = null
        selection = if (ids.isEmpty()) PdfInkSelection() else PdfInkSelection(pageIndex, ids)
        endTransform()
    }

    /** A tap on ink selects it; a tap beside it lets go, or asks where to paste. */
    fun onTap(pageIndex: Int, annotationId: String?, at: PdfPoint?) {
        val hadSelection = !selection.isEmpty
        select(pageIndex, setOfNotNull(annotationId))
        if (annotationId == null && !hadSelection && clipboard.isNotEmpty() && at != null) pasteSpot = pageIndex to at
    }

    fun clear() = select(0, emptySet())

    // ---- Move, resize, turn ------------------------------------------------

    fun startTransform(pageIndex: Int) {
        finishStyle()
        pasteSpot = null
        // Dragging another page's ink does not move a selection.
        if (selection.pageIndex != pageIndex) return
        moveStart = pageIndex to editor.page(pageIndex)
        isTransforming = true
    }

    fun transform(pageIndex: Int, transform: PdfSelectionTransform) {
        val (page, start) = moveStart ?: return
        if (selection.isEmpty || page != pageIndex) return
        activeRotation = (transform as? PdfSelectionTransform.Rotate)?.angleDegrees
        editor.show(pageIndex, applyPdfSelectionTransform(start, selection.selectedIds, transform, pageAspectRatio(pageIndex)))
    }

    fun endTransform(isKept: Boolean) {
        moveStart?.let { (page, start) ->
            if (isKept) commitChange(page, start, "selection_transform", HistoryAction::Transform) else editor.show(page, start)
        }
        endTransform()
    }

    private fun endTransform() {
        moveStart = null
        isTransforming = false
        activeRotation = null
    }

    private fun commitChange(
        page: Int,
        start: List<PdfAnnotation>,
        reason: String,
        step: (Int, List<PdfAnnotation>, List<PdfAnnotation>) -> HistoryAction,
    ) {
        val before = start.filter { it.id in selection.selectedIds }
        val after = selected
        if (after != before) editor.commit(page, editor.page(page), step(page, before, after), reason)
    }

    // ---- Colour and thickness ----------------------------------------------

    val color: Color? get() = selected.map { it.color.copy(alpha = 1f) }.distinct().singleOrNull()
    val thickness: Float get() = selected.firstOrNull()?.strokeWidth ?: 0f

    /** The widths all of the selected ink allows; the widest range when they differ. */
    val thicknessRange: ClosedFloatingPointRange<Float>
        get() = selected.map { it.selectionStrokeWidthRange }
            .reduceOrNull { a, b -> minOf(a.start, b.start)..maxOf(a.endInclusive, b.endInclusive) } ?: 0.001f..0.015f

    /** Highlighters stay as see-through as they are, and tape stays opaque. */
    fun recolor(color: Color) = restyle { it.copy(color = color.copy(alpha = it.color.alpha)) }

    fun changeThickness(width: Float) = restyle {
        it.copy(strokeWidth = width.coerceIn(it.selectionStrokeWidthRange.start, it.selectionStrokeWidthRange.endInclusive))
    }

    private fun restyle(change: (PdfAnnotation) -> PdfAnnotation) {
        val page = selection.pageIndex ?: return
        val current = editor.page(page)
        if (styleStart == null) styleStart = current
        editor.show(page, current.map { if (it.id in selection.selectedIds) change(it) else it })
    }

    /** Makes the changes since the last step one undo step. Safe to call when there are none. */
    fun finishStyle() {
        val start = styleStart ?: return
        styleStart = null
        commitChange(selection.pageIndex ?: return, start, "selection_style", HistoryAction::StyleChange)
    }

    // ---- Copies ------------------------------------------------------------

    fun delete() {
        finishStyle()
        val page = selection.pageIndex ?: return
        val gone = selected
        if (gone.isEmpty()) return
        val before = editor.page(page)
        val rest = before.filterNot { it.id in selection.selectedIds }
        // An erasure, so that undo puts the ink back where it was, below what covers it.
        val step = HistoryAction.Erase(
            PdfErasure(mapOf(page to gone), emptyMap(), mapOf(page to before.map { it.id }))
        )
        editor.commit(page, rest, step, "selection_delete")
        clear()
    }

    fun duplicate() {
        finishStyle()
        val page = selection.pageIndex ?: return
        val box = bounds ?: return
        // Away from an edge the originals already touch, so that the copy never lies exactly on them.
        val dx = if (box.right + DUPLICATE_OFFSET <= 1f) DUPLICATE_OFFSET else -DUPLICATE_OFFSET
        val dy = if (box.bottom + DUPLICATE_OFFSET <= 1f) DUPLICATE_OFFSET else -DUPLICATE_OFFSET
        add(page, selected.map { it.copyOn(page, dx, dy) }, "selection_duplicate")
    }

    fun copy() {
        finishStyle()
        clipboard = selected
    }

    /** Pastes with its middle at [pasteSpot], as far as the page allows. */
    fun paste() {
        val (page, spot) = pasteSpot ?: return
        val source = clipboard
        val box = pdfSelectionUnionBounds(source) ?: return
        // Same size on a page of another shape: heights are relative to the page's own.
        val ratio = pageAspectRatio(page) / pageAspectRatio(source.first().pageIndex)
        val fitted = source.map { ink -> ink.copy(points = ink.points.map { it.copy(y = box.top + (it.y - box.top) * ratio) }) }
        val fittedBox = pdfSelectionUnionBounds(fitted) ?: return
        val dx = (spot.x - fittedBox.center.x).within(-fittedBox.left, 1f - fittedBox.right)
        val dy = (spot.y - fittedBox.center.y).within(-fittedBox.top, 1f - fittedBox.bottom)
        add(page, fitted.map { it.copyOn(page, dx, dy) }, "selection_paste")
    }

    /** The limit wins at the start when the ink is larger than the page. */
    private fun Float.within(low: Float, high: Float) = if (low > high) low else coerceIn(low, high)

    private fun PdfAnnotation.copyOn(page: Int, dx: Float, dy: Float): PdfAnnotation =
        movedSelectionBy(dx, dy).copy(id = SharedPdfTape.idLike(id, newId()), pageIndex = page)

    private fun add(page: Int, copies: List<PdfAnnotation>, reason: String) {
        if (copies.isEmpty()) return
        editor.commit(page, editor.page(page) + copies, HistoryAction.AddMany(page, copies), reason)
        select(page, copies.mapTo(HashSet()) { it.id })
    }
}
