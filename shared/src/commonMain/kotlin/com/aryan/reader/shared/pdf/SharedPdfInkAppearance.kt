package com.aryan.reader.shared.pdf

/**
 * PDF content-stream body for an ink annotation's normal appearance (`/AP /N`).
 *
 * Preview.app draws the annotation `/Border` rectangle when `/AP` is missing and
 * will not rebuild the path from `/InkList`. PDFium's `FPDFAnnot_SetBorder`
 * also clears any existing appearance, so callers must set the border first and
 * then install this stream.
 *
 * Coordinates are PDF page space (y-up), matching [FPDFAnnot_AddInkStroke]
 * inputs after the normalized→page transform.
 *
 * ## Opacity
 *
 * A content stream has no opacity of its own, and this API cannot hand PDFium a
 * `/Resources` dictionary. `FPDFAnnot_SetAP` builds the appearance's resources from
 * the annotation dictionary: when the annotation has `/CA < 1` it installs
 * `/Resources /ExtGState /GS` whose `CA`/`ca` both come from `/CA`, and otherwise it
 * installs no resources at all — and Apple's PDFKit drops the colour operators of an
 * appearance stream without `/Resources` and paints a black `/InkList` fallback. The
 * exporters therefore write `/C` + `/CA` from [sharedPdfInkAnnotationDictColorArgb]
 * (which keeps `/CA` strictly below 1) before installing this stream; the annotation
 * dictionary is frozen afterwards, because `FPDFAnnot_SetColor` refuses to update an
 * annotation that already has an appearance.
 *
 * So a translucent stroke is expressed by referencing that graphics state with
 * `/GS gs` — and only when [colorArgb]'s alpha is below 255, because the name must
 * resolve. Callers install the appearance for the exact colour
 * [sharedPdfInkExportColorArgb] produced; the dictionary colour differs from it by at
 * most one alpha step.
 *
 * Blend mode is out of reach: `FPDFAnnot_SetAP` always writes `/BM /Normal`. Multiply
 * over white paper is numerically identical to source-over at the same alpha, which is
 * what the on-screen highlighter renders on a page background.
 */
fun sharedPdfInkAppearanceContent(
    pagePoints: List<PdfPagePoint>,
    strokeWidthPdfUnits: Float,
    colorArgb: Int,
): String {
    if (pagePoints.isEmpty() || strokeWidthPdfUnits <= 0f) return ""

    val alpha = (colorArgb ushr 24) and 0xFF
    val red = ((colorArgb ushr 16) and 0xFF) / 255f
    val green = ((colorArgb ushr 8) and 0xFF) / 255f
    val blue = (colorArgb and 0xFF) / 255f

    return buildString {
        append("q\n")
        // Translucent strokes reference the ExtGState PDFium attaches for /CA < 1.
        if (alpha < 255) {
            append("/GS gs\n")
        }
        append(pdfFixed(red))
        append(' ')
        append(pdfFixed(green))
        append(' ')
        append(pdfFixed(blue))
        append(" RG\n")
        append(pdfFixed(strokeWidthPdfUnits))
        append(" w\n")
        // Round caps/joins match on-screen pen rendering; PDFium default is butt/miter.
        append("1 J\n1 j\n")
        // Single-point taps are zero-length segments: with round caps (1 J),
        // PDF viewers paint a filled circle of diameter = line width (the dot).
        pagePoints.forEachIndexed { index, point ->
            append(pdfFixed(point.x))
            append(' ')
            append(pdfFixed(point.y))
            if (index == 0) {
                append(" m\n")
                if (pagePoints.size == 1) {
                    append(pdfFixed(point.x))
                    append(' ')
                    append(pdfFixed(point.y))
                    append(" l\n")
                }
            } else {
                append(" l\n")
            }
        }
        append("S\n")
        append("Q\n")
    }
}

private fun pdfFixed(value: Float): String {
    if (!value.isFinite()) return "0"
    val rounded = (value * 1000f).toLong() / 1000.0
    return if (rounded == rounded.toLong().toDouble()) {
        rounded.toLong().toString()
    } else {
        rounded.toString()
    }
}

/**
 * Appearance stream for one exported stroke, with the outline the reader draws.
 *
 * Pens that vary in width are written as filled shapes; the rest keep the
 * constant-width line of [sharedPdfInkAppearanceContent]. [displayWidth] and
 * [displayHeight] are the page size as shown, after [rotationDegrees].
 */
fun SharedPdfInkAnnotationExport.pdfInkAppearance(
    displayWidth: Float,
    displayHeight: Float,
    rotationDegrees: Int,
): String {
    val color = sharedPdfInkExportColorArgb(tool, colorArgb)
    val shape = StringBuilder()
    fun move(xNorm: Float, yNorm: Float, operator: String) {
        val (x, y) = sharedPdfDisplayPointToMediabox(xNorm, yNorm, displayWidth, displayHeight, rotationDegrees) ?: return
        shape.append(pdfFixed(x)).append(' ').append(pdfFixed(y)).append(operator)
    }

    val filled = displayWidth > 0f && displayHeight > 0f && if (tool == PdfInkTool.FOUNTAIN_PEN && points.none { it.hasPressure } && points.size > 1) {
        // Strokes from before pressure: the speed-shaped outline, computed as on screen.
        val base = SharedPdfInkRenderer.effectiveStrokeWidthPx(strokeWidth, displayWidth)
        val (left, right) = SharedPdfInkRenderer.calculateFountainPenEdges(points, base, displayWidth, displayHeight)
        (left + right.asReversed()).forEachIndexed { i, p -> move(p.x / displayWidth, p.y / displayHeight, if (i == 0) " m\n" else " l\n") }
        shape.append("h\n")
        true
    } else {
        val aspect = displayHeight / displayWidth
        sharedPdfPenContours(
            tool, points, SharedPdfPagePointReader, SharedPdfInkRenderer.effectiveStrokeWidthNorm(strokeWidth, displayWidth), aspect,
        ) { contours ->
            for (c in 0 until contours.contourCount) {
                for (i in contours.start(c) until contours.end(c)) {
                    move(
                        contours.xy[i * 2] / SHARED_PDF_PEN_UNITS_PER_PAGE,
                        contours.xy[i * 2 + 1] / (SHARED_PDF_PEN_UNITS_PER_PAGE * aspect),
                        if (i == contours.start(c)) " m\n" else " l\n",
                    )
                }
                shape.append("h\n")
            }
        }
    }
    if (filled) {
        return buildString {
            append("q\n")
            if ((color ushr 24) and 0xFF < 255) append("/GS gs\n")
            append(pdfFixed(((color ushr 16) and 0xFF) / 255f)).append(' ')
            append(pdfFixed(((color ushr 8) and 0xFF) / 255f)).append(' ')
            append(pdfFixed((color and 0xFF) / 255f)).append(" rg\n")
            append(shape)
            append("f\nQ\n")
        }
    }
    return sharedPdfInkAppearanceContent(
        pagePoints = pdfInkAppearancePoints(displayWidth, displayHeight).mapNotNull { point ->
            sharedPdfDisplayPointToMediabox(point.x, point.y, displayWidth, displayHeight, rotationDegrees)
                ?.let { (x, y) -> PdfPagePoint(x, y) }
        },
        strokeWidthPdfUnits = sharedPdfInkStrokeWidthPdfUnits(strokeWidth, displayWidth),
        colorArgb = color,
    )
}
