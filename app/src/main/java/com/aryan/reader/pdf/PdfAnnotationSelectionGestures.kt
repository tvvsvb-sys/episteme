// PdfAnnotationSelectionGestures.kt
//
// Single-finger selection state machine for the SELECT tool (vertical reader).
// Runs inside the same arbitration as drawing: single finger selects / moves /
// lassos, multi-finger pans + zooms. Overlay state is kept in document px;
// annotation math stays in normalized page coords.
package com.aryan.reader.pdf

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.positionChanged
import com.aryan.reader.pdf.data.PdfAnnotation
import com.aryan.reader.shared.pdf.sharedPdfSelectionDispatchSlopPx

internal data class PdfSelectionCamera(val zoom: Float, val panX: Float, val panY: Float)

private fun PdfSelectionCamera.toDoc(screen: Offset): Offset {
    val zoom = zoom.coerceAtLeast(0.01f)
    return Offset((screen.x - panX) / zoom, (screen.y - panY) / zoom)
}

private fun PdfSelectionCamera.toScreen(doc: Offset): Offset {
    return Offset(doc.x * zoom + panX, doc.y * zoom + panY)
}

private fun List<PdfPageLayout>.pageAtDocY(docY: Float): PdfPageLayout? {
    return firstOrNull { page -> docY >= page.y && docY <= (page.y + page.height) }
}

private fun docToNorm(page: PdfPageLayout, doc: Offset): PdfPoint {
    if (page.width <= 0f || page.height <= 0f) return PdfPoint(0f, 0f)
    return PdfPoint(
        x = (doc.x / page.width).coerceIn(0f, 1f),
        y = ((doc.y - page.y) / page.height).coerceIn(0f, 1f),
    )
}

private fun normToDoc(page: PdfPageLayout, norm: PdfPoint): Offset {
    return Offset(norm.x * page.width, page.y + norm.y * page.height)
}

/**
 * Handles the SELECT gesture stream: tap-to-select, drag-to-move, corner /
 * rotate handles, and freeform lasso. Multi-touch cancels the active session
 * (transforms revert, lassos discard) so pinch-zoom always wins. A pen session
 * is never canceled by touches: those are the resting hand.
 */
internal suspend fun PointerInputScope.detectPdfInkSelectionGestures(
    layoutInfo: List<PdfPageLayout>,
    cameraProvider: () -> PdfSelectionCamera,
    touchSlopPx: Float,
    handleSlopPx: Float,
    isStylusOnlyMode: Boolean,
    penInputPolicy: PdfPenInputPolicy,
    selection: PdfInkSelection,
    annotationsProvider: (pageIndex: Int) -> List<PdfAnnotation>,
    pageAspectProvider: (pageIndex: Int) -> Float,
    onTapResult: (pageIndex: Int, annotationId: String?) -> Unit,
    onLassoResult: (pageIndex: Int, annotationIds: Set<String>) -> Unit,
    onLassoProgress: (docPoints: List<Offset>?) -> Unit,
    onTransformStart: (pageIndex: Int) -> Unit,
    onTransformUpdate: (pageIndex: Int, transform: PdfSelectionTransform) -> Unit,
    onTransformEnd: (commit: Boolean) -> Unit,
    onDown: (at: PdfPoint) -> Unit = {},
) {
    awaitEachPdfInkDown(penInputPolicy, isStylusOnlyMode) { down ->
        val camera = cameraProvider()
        val downDoc = camera.toDoc(down.position)
        // The rotate handle floats above the box, which can be above the page itself.
        val page = layoutInfo.firstOrNull { page ->
            page.index == selection.pageIndex && !selection.isEmpty && hitsSelectionHandle(
                page, camera, down.position, handleSlopPx,
                annotationsProvider(page.index).filter { it.id in selection.selectedIds },
            )
        } ?: layoutInfo.pageAtDocY(downDoc.y) ?: return@awaitEachPdfInkDown
        val aspect = pageAspectProvider(page.index)
        val startNorm = docToNorm(page, downDoc)
        onDown(startNorm)
        val pageAnnotations = annotationsProvider(page.index)

        // 1. Handles of the active selection win over everything.
        val selectionBounds = if (selection.pageIndex == page.index && !selection.isEmpty) {
            val selected = pageAnnotations.filter { it.id in selection.selectedIds }
            pdfSelectionUnionBounds(selected)
        } else {
            null
        }
        if (selectionBounds != null) {
            val handleDocs = pdfSelectionHandlePositions(selectionBounds).mapValues { (_, norm) ->
                normToDoc(page, norm)
            }
            val handleScreens = handleDocs.mapValues { (_, doc) -> camera.toScreen(doc) }
            val hitHandle = findPdfSelectionHandleHit(handleScreens, down.position, handleSlopPx)
            if (hitHandle != null) {
                runSelectionTransformSession(
                    page = page,
                    handle = hitHandle,
                    selectionBounds = selectionBounds,
                    startNorm = startNorm,
                    downId = down.id,
                    penInputPolicy = penInputPolicy,
                    cameraProvider = cameraProvider,
                    pageAspectProvider = pageAspectProvider,
                    onTransformStart = onTransformStart,
                    onTransformUpdate = onTransformUpdate,
                    onTransformEnd = onTransformEnd,
                )
                return@awaitEachPdfInkDown
            }
        }

        // 2. Stroke hit: tap selects, drag moves. The dispatch hit is tight
        // (sharedPdfSelectionDispatchSlopPx: a fraction of the finger slop) so
        // lassos can start in the gaps between strokes; a down that ends as a
        // tap re-hits generously in the lasso session below, keeping small
        // strokes tappable (shared parity rule, same as the shared engine).
        val hit = findPdfTopmostSelectionHit(
            annotations = pageAnnotations,
            normX = startNorm.x,
            normY = startNorm.y,
            pageWidthPx = page.width.coerceAtLeast(1f),
            pageAspectRatio = aspect,
            tapSlopPx = sharedPdfSelectionDispatchSlopPx(touchSlopPx),
        )
        if (hit != null) {
            runTapOrMoveSession(
                page = page,
                hitId = hit.id,
                startNorm = startNorm,
                downId = down.id,
                penInputPolicy = penInputPolicy,
                touchSlopPx = touchSlopPx,
                cameraProvider = cameraProvider,
                onTapResult = onTapResult,
                onTransformStart = onTransformStart,
                onTransformUpdate = onTransformUpdate,
                onTransformEnd = onTransformEnd,
            )
            return@awaitEachPdfInkDown
        }

        // 2b. Inside the selection box but not on a stroke: drag moves the
        // selection, tap keeps it (standard tldraw behavior — only tapping
        // outside the box clears).
        if (selectionBounds != null &&
            selectionBounds.contains(Offset(startNorm.x, startNorm.y))
        ) {
            runTapOrMoveSession(
                page = page,
                hitId = "",
                startNorm = startNorm,
                downId = down.id,
                penInputPolicy = penInputPolicy,
                touchSlopPx = touchSlopPx,
                cameraProvider = cameraProvider,
                onTapResult = { _, _ -> },
                onTransformStart = onTransformStart,
                onTransformUpdate = onTransformUpdate,
                onTransformEnd = onTransformEnd,
            )
            return@awaitEachPdfInkDown
        }

        // 3. Empty space: tap clears, drag lassos.
        runLassoSession(
            page = page,
            downId = down.id,
            penInputPolicy = penInputPolicy,
            touchSlopPx = touchSlopPx,
            pageAspectRatio = aspect,
            cameraProvider = cameraProvider,
            layoutInfo = layoutInfo,
            pageAnnotations = pageAnnotations,
            onTapResult = onTapResult,
            onLassoResult = onLassoResult,
            onLassoProgress = onLassoProgress,
        )
    }
}

private fun hitsSelectionHandle(
    page: PdfPageLayout,
    camera: PdfSelectionCamera,
    position: Offset,
    handleSlopPx: Float,
    selected: List<PdfAnnotation>,
): Boolean {
    val bounds = pdfSelectionUnionBounds(selected) ?: return false
    val handles = pdfSelectionHandlePositions(bounds).mapValues { (_, norm) -> camera.toScreen(normToDoc(page, norm)) }
    return findPdfSelectionHandleHit(handles, position, handleSlopPx) != null
}

/** A finger session ends for a second finger, or for the pen when the finger was the palm. */
internal fun PdfPenInputPolicy.endsSelectionSession(event: PointerEvent, downId: PointerId): Boolean {
    if (isPenPressed(downId.value)) return false
    if (!ownsStroke(downId.value)) return true
    return event.changes.any { it.id != downId && it.pressed && !isTouchRejected(it.id.value) }
}

private suspend fun AwaitPointerEventScope.runSelectionTransformSession(
    page: PdfPageLayout,
    handle: PdfSelectionHandle,
    selectionBounds: androidx.compose.ui.geometry.Rect,
    startNorm: PdfPoint,
    downId: PointerId,
    penInputPolicy: PdfPenInputPolicy,
    cameraProvider: () -> PdfSelectionCamera,
    pageAspectProvider: (pageIndex: Int) -> Float,
    onTransformStart: (pageIndex: Int) -> Unit,
    onTransformUpdate: (pageIndex: Int, transform: PdfSelectionTransform) -> Unit,
    onTransformEnd: (commit: Boolean) -> Unit,
) {
    val pivotNorm = pdfPivotForHandle(handle, selectionBounds).let { PdfPoint(it.x, it.y) }
    val aspect = pageAspectProvider(page.index)
    var cancelled = false
    var started = false
    try {
        do {
            val event = awaitPointerEvent()
            // Cancel only on a real second pressed finger (pinch intent). A
            // stale lift batch reporting unpressed must not kill the session.
            // Deliberately not consumed (unlike the shared engine): this is a
            // single document-level stream sharing arbitration with pinch-zoom,
            // so the second finger must still reach the zoom handler.
            if (penInputPolicy.endsSelectionSession(event, downId)) {
                cancelled = true
                break
            }
            val change = event.changes.firstOrNull { it.id == downId }
            if (change == null && penInputPolicy.isPenPressed(downId.value)) continue
            if (change == null || !change.pressed) break
            if (change.positionChanged()) {
                val doc = cameraProvider().toDoc(change.position)
                val currentNorm = docToNorm(page, doc)
                if (!started) {
                    started = true
                    onTransformStart(page.index)
                }
                val transform = if (handle == PdfSelectionHandle.ROTATE) {
                    PdfSelectionTransform.Rotate(
                        centerX = pivotNorm.x,
                        centerY = pivotNorm.y,
                        angleDegrees = pdfRotationForDrag(
                            pivotNorm.x, pivotNorm.y, startNorm, currentNorm, aspect
                        ),
                    )
                } else if (handle.isEdgeHandle) {
                    val (scaleX, scaleY) = pdfScaleXYForEdgeDrag(
                        handle, pivotNorm, startNorm, currentNorm
                    )
                    PdfSelectionTransform.ScaleNonUniform(
                        pivotX = pivotNorm.x,
                        pivotY = pivotNorm.y,
                        scaleX = scaleX,
                        scaleY = scaleY,
                    )
                } else {
                    PdfSelectionTransform.Scale(
                        pivotX = pivotNorm.x,
                        pivotY = pivotNorm.y,
                        scale = pdfScaleForCornerDrag(pivotNorm, startNorm, currentNorm, aspect),
                    )
                }
                onTransformUpdate(page.index, transform)
                change.consume()
            }
        } while (true)
    } finally {
        if (started) {
            onTransformEnd(!cancelled)
        }
    }
}

private suspend fun AwaitPointerEventScope.runTapOrMoveSession(
    page: PdfPageLayout,
    hitId: String,
    startNorm: PdfPoint,
    downId: PointerId,
    penInputPolicy: PdfPenInputPolicy,
    touchSlopPx: Float,
    cameraProvider: () -> PdfSelectionCamera,
    onTapResult: (pageIndex: Int, annotationId: String?) -> Unit,
    onTransformStart: (pageIndex: Int) -> Unit,
    onTransformUpdate: (pageIndex: Int, transform: PdfSelectionTransform) -> Unit,
    onTransformEnd: (commit: Boolean) -> Unit,
) {
    var moved = false
    var cancelled = false
    try {
        do {
            val event = awaitPointerEvent()
            // Pressed-only pinch cancellation (see the transform session above
            // for why the rival finger is not consumed here).
            if (penInputPolicy.endsSelectionSession(event, downId)) {
                cancelled = true
                break
            }
            val change = event.changes.firstOrNull { it.id == downId }
            if (change == null && penInputPolicy.isPenPressed(downId.value)) continue
            if (change == null || !change.pressed) break
            if (change.positionChanged()) {
                val doc = cameraProvider().toDoc(change.position)
                val currentNorm = docToNorm(page, doc)
                // Slop is measured in screen px; convert via page width * zoom.
                val camera = cameraProvider()
                val slopNorm = if (page.width > 0f) {
                    touchSlopPx / (page.width * camera.zoom.coerceAtLeast(0.01f))
                } else {
                    0.02f
                }
                val dx = currentNorm.x - startNorm.x
                val dy = currentNorm.y - startNorm.y
                if (!moved && (kotlin.math.abs(dx) > slopNorm || kotlin.math.abs(dy) > slopNorm)) {
                    moved = true
                    onTransformStart(page.index)
                }
                if (moved) {
                    onTransformUpdate(
                        page.index,
                        PdfSelectionTransform.Move(totalDx = dx, totalDy = dy),
                    )
                }
                change.consume()
            }
        } while (true)
    } finally {
        if (cancelled) {
            if (moved) onTransformEnd(false)
        } else if (moved) {
            onTransformEnd(true)
        } else {
            onTapResult(page.index, hitId)
        }
    }
}

private suspend fun AwaitPointerEventScope.runLassoSession(
    page: PdfPageLayout,
    downId: PointerId,
    penInputPolicy: PdfPenInputPolicy,
    touchSlopPx: Float,
    pageAspectRatio: Float,
    cameraProvider: () -> PdfSelectionCamera,
    layoutInfo: List<PdfPageLayout>,
    pageAnnotations: List<PdfAnnotation>,
    onTapResult: (pageIndex: Int, annotationId: String?) -> Unit,
    onLassoResult: (pageIndex: Int, annotationIds: Set<String>) -> Unit,
    onLassoProgress: (docPoints: List<Offset>?) -> Unit,
) {
    val trail = mutableListOf<Offset>()
    var isLasso = false
    var cancelled = false
    var startScreen = Offset.Zero
    var hasStart = false
    // Pinch cancels the session, so zoom is fixed: the start camera gives a
    // stable screen-px -> normalized tolerance for the touch rule.
    val startCamera = cameraProvider()
    val touchToleranceNorm =
        14f / (page.width.coerceAtLeast(1f) * startCamera.zoom.coerceAtLeast(0.01f))
    try {
        do {
            val event = awaitPointerEvent()
            // Pressed-only pinch cancellation (see the transform session above
            // for why the rival finger is not consumed here).
            if (penInputPolicy.endsSelectionSession(event, downId)) {
                cancelled = true
                break
            }
            val change = event.changes.firstOrNull { it.id == downId }
            if (change == null && penInputPolicy.isPenPressed(downId.value)) continue
            if (change == null || !change.pressed) break
            if (!hasStart) {
                startScreen = change.position
                trail.add(cameraProvider().toDoc(change.position))
                hasStart = true
            }
            if (change.positionChanged()) {
                val camera = cameraProvider()
                val totalDx = change.position.x - startScreen.x
                val totalDy = change.position.y - startScreen.y
                if (!isLasso &&
                    (kotlin.math.abs(totalDx) > touchSlopPx || kotlin.math.abs(totalDy) > touchSlopPx)
                ) {
                    isLasso = true
                }
                if (isLasso) {
                    val doc = camera.toDoc(change.position)
                    val last = trail.lastOrNull()
                    // Throttle: keep points ~4 screen px apart for cheap hit tests.
                    if (last == null || (doc - last).getDistance() * camera.zoom > 4f) {
                        trail.add(doc)
                        onLassoProgress(trail.toList())
                    }
                }
                change.consume()
            }
        } while (true)
    } finally {
        onLassoProgress(null)
        if (!cancelled) {
            if (isLasso && trail.size >= 2) {
                val lassoNorm = trail.map { docToNorm(page, it) }
                    .map { PdfPoint(it.x, it.y) }
                val ids = findPdfLassoSelectionHits(
                    pageAnnotations, lassoNorm, touchToleranceNorm
                )
                onLassoResult(page.index, ids)
            } else if (!isLasso) {
                // Tap without a lasso: re-hit generously at the down point
                // (the dispatch hit above is tight so lassos can start near
                // ink). A near miss still selects a small stroke; only a true
                // empty tap clears.
                val downNorm = trail.firstOrNull()?.let { docToNorm(page, it) }
                val tapHit = downNorm?.let {
                    findPdfTopmostSelectionHit(
                        annotations = pageAnnotations,
                        normX = it.x,
                        normY = it.y,
                        pageWidthPx = page.width.coerceAtLeast(1f),
                        pageAspectRatio = pageAspectRatio,
                        tapSlopPx = touchSlopPx,
                    )
                }
                onTapResult(page.index, tapHit?.id)
            }
        }
    }
}
