package com.aryan.reader.pdf

import com.aryan.reader.pdf.data.PdfAnnotation

internal typealias PdfPageInk = Map<Int, List<PdfAnnotation>>

/**
 * The reader's writing, for tools that change what is already on a page.
 *
 * [show] only changes what is seen, for a change still under the finger. [commit] also saves it, as
 * one undo step.
 */
internal class PdfInkEditor(
    private val read: () -> PdfPageInk,
    private val write: (PdfPageInk) -> Unit,
    private val pushHistory: (HistoryAction) -> Unit,
    private val persist: (ink: PdfPageInk, removed: Collection<PdfAnnotation>, reason: String) -> Unit,
) {
    val ink: PdfPageInk get() = read()

    fun page(pageIndex: Int): List<PdfAnnotation> = ink[pageIndex].orEmpty()

    fun show(pageIndex: Int, annotations: List<PdfAnnotation>) = write(ink + (pageIndex to annotations))

    /** Saves [annotations] as the page. [before] is the page the step started from, if some of it is shown already. */
    fun commit(
        pageIndex: Int,
        annotations: List<PdfAnnotation>,
        step: HistoryAction,
        reason: String,
        before: List<PdfAnnotation> = page(pageIndex),
    ) {
        show(pageIndex, annotations)
        pushHistory(step)
        persist(ink, removedPdfAnnotations(mapOf(pageIndex to before), mapOf(pageIndex to annotations)), reason)
    }
}
