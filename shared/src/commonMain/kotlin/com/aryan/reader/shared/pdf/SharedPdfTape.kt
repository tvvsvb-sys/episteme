package com.aryan.reader.shared.pdf

/**
 * Tape: an opaque strip laid over an answer, tapped to peek underneath.
 *
 * A tape is stored as an ordinary opaque [PdfInkTool.PEN] stroke whose id
 * starts with [ID_PREFIX]; nothing in the saved format changes. Every codec,
 * merge and exporter already carries ids and pen strokes, so readers that do
 * not know about tape show a thick pen stroke that still hides the answer.
 * A new [PdfInkTool] would not be safe: one unknown tool name makes existing
 * readers drop the whole annotation store.
 *
 * Which tapes are revealed is session state (a set of ids) and is never saved,
 * so a book always reopens covered and peeking causes no sync traffic.
 */
object SharedPdfTape {
    const val ID_PREFIX = "tape-"

    /** Allowed thickness, in page widths. Far wider than pens. */
    val thicknessRange = 0.01f..0.2f

    fun isTape(annotationId: String): Boolean = annotationId.startsWith(ID_PREFIX)

    /** [newId] marked as tape when it replaces a tape's id. */
    fun idLike(sourceId: String, newId: String): String = if (isTape(sourceId)) ID_PREFIX + newId else newId

    /** A strip from [start] to [end], levelled when drawn nearly level or upright. */
    fun create(
        uniqueId: String,
        pageIndex: Int,
        start: PdfPagePoint,
        end: PdfPagePoint,
        thickness: Float,
        colorArgb: Int,
        createdAtMillis: Long,
        pageAspectRatio: Float,
    ): SharedPdfAnnotation = SharedPdfAnnotation(
        id = ID_PREFIX + uniqueId,
        pageIndex = pageIndex,
        kind = PdfAnnotationKind.INK,
        tool = PdfInkTool.PEN,
        points = listOf(start, SharedPdfInkRenderer.calculateSnappedPoint(end, start, pageAspectRatio))
            .map { it.copy(timestamp = createdAtMillis) },
        colorArgb = colorArgb or 0xFF000000.toInt(),
        strokeWidth = thickness.coerceIn(thicknessRange),
        createdAt = createdAtMillis,
    )

    /** Topmost tape under a tap. */
    fun hit(
        annotations: List<SharedPdfAnnotation>,
        normX: Float,
        normY: Float,
        pageAspectRatio: Float,
    ): SharedPdfAnnotation? = annotations.lastOrNull {
        isTape(it.id) && pdfIsStrokeTapHit(it.points, normX, normY, 0f, it.strokeWidth, pageAspectRatio)
    }

    fun toggled(revealedIds: Set<String>, id: String): Set<String> =
        if (id in revealedIds) revealedIds - id else revealedIds + id
}
