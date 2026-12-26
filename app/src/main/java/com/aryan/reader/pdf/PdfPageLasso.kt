package com.aryan.reader.pdf

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

/** Width the lasso gives a page to work in, whatever its size on the screen; its height follows. */
private const val LASSO_PAGE_WIDTH = 500f
private const val LASSO_HANDLE_SLOP_DP = 20

/**
 * Where one page is in the pixels of its own pointer input: [left], [top] and [width] as shown,
 * zoomed and moved. [outerScale] is a zoom around the whole page, as with two pages side by side.
 */
internal data class PdfPageView(
    val left: Float,
    val top: Float,
    val width: Float,
    val aspectRatio: Float,
    val outerScale: Float = 1f,
) {
    val height: Float get() = width / aspectRatio
    val camera: PdfSelectionCamera get() = PdfSelectionCamera(width / LASSO_PAGE_WIDTH, left, top)

    fun toPage(position: Offset) = PdfPoint(
        x = ((position.x - left) / width).coerceIn(0f, 1f),
        y = ((position.y - top) / height).coerceIn(0f, 1f),
    )

    companion object {
        /**
         * From the page's own way of turning a position on the screen into one on its bitmap.
         * Null until the page has a size.
         */
        fun of(bitmapWidth: Int, bitmapHeight: Int, outerScale: Float, screenToContent: (Offset) -> Offset): PdfPageView? {
            if (bitmapWidth <= 0 || bitmapHeight <= 0) return null
            val origin = screenToContent(Offset.Zero)
            val scale = PROBE / (screenToContent(Offset(PROBE, 0f)).x - origin.x)
            if (!scale.isFinite() || scale <= 0f) return null
            return PdfPageView(
                -origin.x * scale, -origin.y * scale, bitmapWidth * scale, bitmapWidth.toFloat() / bitmapHeight, outerScale,
            )
        }

        private const val PROBE = 1_000f
    }
}

/** The lasso's line while it is drawn, on the page it began on. */
@Stable
internal class PdfLassoTrail {
    var pageIndex: Int by mutableIntStateOf(-1)
        private set
    var points: List<Offset> by mutableStateOf(emptyList())
        private set

    fun show(pageIndex: Int, points: List<Offset>?) {
        this.pageIndex = pageIndex
        this.points = points.orEmpty()
    }
}

/**
 * The lasso on one page of the single-page and two-page views: the gestures of the vertical reader,
 * with this page as the whole document. Restart it when the selection or the page's shape changes.
 */
internal suspend fun PointerInputScope.detectPdfPageLasso(
    pageIndex: Int,
    pageAspectRatio: Float,
    view: () -> PdfPageView?,
    policy: PdfPenInputPolicy,
    isStylusOnlyMode: Boolean,
    selection: PdfInkSelectionEditor,
    trail: PdfLassoTrail,
) {
    val height = (LASSO_PAGE_WIDTH / pageAspectRatio).roundToInt()
    val outerScale = view()?.outerScale ?: 1f
    var lastDown: PdfPoint? = null
    detectPdfInkSelectionGestures(
        layoutInfo = listOf(PdfPageLayout(pageIndex, 0, height, LASSO_PAGE_WIDTH.toInt(), 0.dp, 0.dp)),
        cameraProvider = { view()?.camera ?: PdfSelectionCamera(1f, 0f, 0f) },
        // The page is zoomed from outside, but a finger is not.
        touchSlopPx = viewConfiguration.touchSlop / outerScale,
        handleSlopPx = LASSO_HANDLE_SLOP_DP.dp.toPx() / outerScale,
        isStylusOnlyMode = isStylusOnlyMode,
        penInputPolicy = policy,
        selection = selection.selection,
        annotationsProvider = selection::selectable,
        pageAspectProvider = { pageAspectRatio },
        onTapResult = { page, id -> selection.onTap(page, id, lastDown) },
        onLassoResult = selection::select,
        onLassoProgress = { trail.show(pageIndex, it) },
        onTransformStart = selection::startTransform,
        onTransformUpdate = selection::transform,
        onTransformEnd = { selection.endTransform(it) },
        onDown = { lastDown = it },
    )
}

/** The selection's box and handles, and the lasso's line, over one page. Takes no touches. */
@Composable
internal fun PdfPageLassoOverlay(
    pageIndex: Int,
    view: () -> PdfPageView?,
    selection: PdfInkSelectionEditor,
    trail: PdfLassoTrail,
    modifier: Modifier = Modifier,
) {
    val isSelected = selection.selection.pageIndex == pageIndex && !selection.selection.isEmpty
    val isDrawn = trail.pageIndex == pageIndex && trail.points.isNotEmpty()
    if (!isSelected && !isDrawn) return
    val now = view() ?: return
    val height = LASSO_PAGE_WIDTH / now.aspectRatio
    Box(
        modifier.fillMaxSize().graphicsLayer {
            val shown = view() ?: return@graphicsLayer
            transformOrigin = TransformOrigin(0f, 0f)
            translationX = shown.left
            translationY = shown.top
            scaleX = shown.camera.zoom
            scaleY = shown.camera.zoom
        }
    ) {
        PdfInkSelectionCanvas(
            selectedAnnotations = if (isSelected) selection.selected else emptyList(),
            selectionPage = PdfSelectionPageLayout(pageIndex, 0f, LASSO_PAGE_WIDTH, height),
            pageWidthDoc = LASSO_PAGE_WIDTH.toInt(),
            pageHeightDoc = height.roundToInt(),
            lassoDocPoints = if (isDrawn) trail.points else emptyList(),
            cameraZoom = now.camera.zoom * now.outerScale,
            activeRotationDegrees = selection.activeRotation,
            modifier = Modifier.fillMaxSize(),
        )
    }
}

/**
 * Where the pages are in the reader area, for what floats over it and belongs to a place on a page.
 *
 * Every page reports itself; reading a place here follows the page as it is zoomed or turned.
 */
@Stable
internal class PdfPageFrames {
    private class Entry(val coordinates: LayoutCoordinates, val view: () -> PdfPageView?)

    private val pages = mutableStateMapOf<Int, Entry>()

    // Layout coordinates keep their identity while they move, so moving is told separately.
    private var moves by mutableIntStateOf(0)
    var area: LayoutCoordinates? = null

    fun onPlaced(pageIndex: Int, coordinates: LayoutCoordinates, view: () -> PdfPageView?) {
        if (pages[pageIndex]?.coordinates !== coordinates) pages[pageIndex] = Entry(coordinates, view)
        moves++
    }

    fun onGone(pageIndex: Int) {
        pages.remove(pageIndex)
    }

    /** A rectangle of a page, in the pixels of the reader area; null while the page is not on screen. */
    fun onScreen(pageIndex: Int, area: Rect): Rect? {
        if (moves < 0) return null
        val page = pages[pageIndex] ?: return null
        val root = this.area?.takeIf { it.isAttached } ?: return null
        val view = page.view()?.takeIf { page.coordinates.isAttached } ?: return null
        fun place(x: Float, y: Float) =
            root.localPositionOf(page.coordinates, Offset(view.left + x * view.width, view.top + y * view.height))
        return Rect(place(area.left, area.top), place(area.right, area.bottom))
    }
}
