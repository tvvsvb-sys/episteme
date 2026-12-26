package com.aryan.reader.pdf

import com.aryan.reader.pdf.data.PdfAnnotation
import com.aryan.reader.shared.pdf.PdfPageBounds
import com.aryan.reader.shared.pdf.SharedPdfEraserMode
import com.aryan.reader.shared.pdf.SharedPdfEraserSweep
import com.aryan.reader.shared.pdf.pdfInkPointsBounds
import com.aryan.reader.shared.pdf.sharedPdfEraserReach
import com.aryan.reader.shared.pdf.sharedPdfInkPiecesOutside
import java.util.IdentityHashMap
import java.util.UUID

/**
 * What one eraser gesture did, for one undo step.
 *
 * [pieces] are what is left of the [removed] strokes. A piece is a new annotation with its own id
 * and the stroke it came from is deleted. That is all other devices need to know, and none of them
 * can merge a whole stroke back over its pieces.
 */
internal data class PdfErasure(
    val removed: Map<Int, List<PdfAnnotation>>,
    val pieces: Map<Int, List<PdfAnnotation>>,
    /** Ids on each page before the gesture, back to front, so that undo puts strokes back in their place. */
    private val order: Map<Int, List<String>>,
) {
    fun undo(annotations: Map<Int, List<PdfAnnotation>>): Map<Int, List<PdfAnnotation>> =
        swapped(annotations, out = pieces, back = removed)

    fun redo(annotations: Map<Int, List<PdfAnnotation>>): Map<Int, List<PdfAnnotation>> =
        swapped(annotations, out = removed, back = pieces)

    /** The same step after pages were inserted or deleted; null when none of its pages are left. */
    fun remapped(
        pageMapping: Map<Int, Int>,
        remap: (Map<Int, List<PdfAnnotation>>) -> Map<Int, List<PdfAnnotation>>,
    ): PdfErasure? = PdfErasure(
        removed = remap(removed),
        pieces = remap(pieces),
        order = order.mapNotNull { (page, ids) -> pageMapping[page]?.let { it to ids } }.toMap(),
    ).takeIf { it.removed.isNotEmpty() }

    private fun swapped(
        annotations: Map<Int, List<PdfAnnotation>>,
        out: Map<Int, List<PdfAnnotation>>,
        back: Map<Int, List<PdfAnnotation>>,
    ): Map<Int, List<PdfAnnotation>> = annotations + removed.keys.associateWith { page ->
        val outIds = out[page].orEmpty().mapTo(HashSet()) { it.id }
        val rank = order[page].orEmpty().withIndex().associate { (index, id) -> id to index }
        // A stable sort: strokes that arrived meanwhile, from another device, stay on top.
        (annotations[page].orEmpty().filterNot { it.id in outIds } + back[page].orEmpty())
            .sortedBy { rank[it.id] ?: Int.MAX_VALUE }
    }
}

/**
 * Rubs out ink during one eraser gesture at a time.
 *
 * Takes and returns the reader's annotations by page. An untouched page keeps its list, and every
 * untouched stroke stays the same object, so nothing else is redrawn.
 */
internal class PdfInkEraser(private val isPeeledTape: (id: String) -> Boolean = { false }) {
    private var lastPageIndex = -1
    private var lastPoint: PdfPoint? = null
    private val removed = HashMap<Int, MutableList<PdfAnnotation>>()
    private val order = HashMap<Int, MutableList<String>>()
    private val pieceIds = HashSet<String>()
    private val bounds = IdentityHashMap<PdfAnnotation, PdfPageBounds>()

    val hasErased: Boolean get() = removed.isNotEmpty()

    // One gesture takes off tape or rubs out ink: what the tape hid must not go unseen.
    private var takesTape = false

    fun start() {
        lastPoint = null
        takesTape = false
        removed.clear()
        order.clear()
        pieceIds.clear()
        bounds.clear()
    }

    /** [radius] is in page widths, [pageAspectRatio] is page width over height. */
    fun erase(
        annotations: Map<Int, List<PdfAnnotation>>,
        pageIndex: Int,
        point: PdfPoint,
        radius: Float,
        pageAspectRatio: Float,
        mode: SharedPdfEraserMode,
    ): Map<Int, List<PdfAnnotation>> {
        // The way from another page is not a line on this one.
        val from = lastPoint.takeIf { pageIndex == lastPageIndex }
        lastPoint = point
        lastPageIndex = pageIndex
        val page = annotations[pageIndex] ?: return annotations
        val sweep = SharedPdfEraserSweep(from?.toShared(), point.toShared(), radius, pageAspectRatio)

        if (!takesTape && removed.isEmpty() && page.any { it.isTape && piecesOutside(it, sweep, mode) != null }) takesTape = true

        var result: MutableList<PdfAnnotation>? = null
        page.forEachIndexed { index, annotation ->
            val pieces = if (annotation.isTape == takesTape) piecesOutside(annotation, sweep, mode) else null
            if (pieces == null) {
                result?.add(annotation)
                return@forEachIndexed
            }
            val kept = result ?: page.subList(0, index).toMutableList().also { result = it }
            replace(pageIndex, page, annotation, pieces)
            kept += pieces
        }
        return result?.let { annotations + (pageIndex to it) } ?: annotations
    }

    /** Ends the gesture; null when nothing was erased. */
    fun finish(annotations: Map<Int, List<PdfAnnotation>>): PdfErasure? {
        val erasure = if (removed.isEmpty()) null else PdfErasure(
            removed = removed.mapValues { it.value.toList() },
            pieces = removed.keys.associateWith { page -> annotations[page].orEmpty().filter { it.id in pieceIds } }
                .filterValues { it.isNotEmpty() },
            order = order.mapValues { it.value.toList() },
        )
        start()
        return erasure
    }

    /** The gesture turned out to be the resting hand: everything as it was. */
    fun cancel(annotations: Map<Int, List<PdfAnnotation>>): Map<Int, List<PdfAnnotation>> =
        finish(annotations)?.undo(annotations) ?: annotations

    /** What remains of the stroke, or null when the eraser does not touch it. */
    private fun piecesOutside(
        annotation: PdfAnnotation,
        sweep: SharedPdfEraserSweep,
        mode: SharedPdfEraserMode,
    ): List<PdfAnnotation>? {
        val tool = annotation.inkType.toSharedPdfInkTool()
        if (annotation.points.isEmpty() || !mode.erases(tool)) return null
        if (annotation.isTape && isPeeledTape(annotation.id)) return null
        val box = bounds.getOrPut(annotation) {
            pdfInkPointsBounds(annotation.points.map { it.toShared() }) ?: return null
        }
        // Twice the width, as some pens draw wider than the width they are set to.
        if (!sweep.mayTouch(box, annotation.strokeWidth * 2f)) return null
        // Tape hides an answer as one strip; half of it would be a plain pen stroke.
        val inParts = mode != SharedPdfEraserMode.STROKE && annotation.type == AnnotationType.INK &&
            !annotation.isTape
        val reach = if (inParts) sharedPdfEraserReach(tool, annotation.strokeWidth) else annotation.strokeWidth / 2f
        val hits = sweep.hits(annotation.points, PdfPointReader, reach)
        if (hits.isEmpty()) return null
        if (!inParts) return emptyList()
        return sharedPdfInkPiecesOutside(tool, annotation.points.map { it.toShared() }, hits)
            .mapIndexed { index, points ->
                annotation.copy(
                    id = UUID.randomUUID().toString(),
                    points = points.map { it.toAndroid() },
                    // One note, not one for every piece.
                    note = annotation.note.takeIf { index == 0 },
                )
            }
    }

    private fun replace(pageIndex: Int, page: List<PdfAnnotation>, annotation: PdfAnnotation, pieces: List<PdfAnnotation>) {
        bounds.remove(annotation)
        val pageOrder = order.getOrPut(pageIndex) { page.mapTo(ArrayList()) { it.id } }
        // Pieces rank right after what they were cut from.
        pageOrder.addAll(pageOrder.indexOf(annotation.id) + 1, pieces.map { it.id })
        // A piece that is cut again never was part of the saved document.
        if (!pieceIds.remove(annotation.id)) removed.getOrPut(pageIndex) { mutableListOf() } += annotation
        pieces.forEach { pieceIds += it.id }
    }
}
