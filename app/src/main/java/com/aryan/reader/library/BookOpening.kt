package com.aryan.reader.library

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.aryan.reader.data.RecentFileItem
import com.aryan.reader.ui.theme.EpistemeDesign
import com.aryan.reader.ui.theme.EpistemeMotion
import kotlin.math.min
import kotlinx.coroutines.delay

/**
 * A book growing out of the library and shrinking back into its own place.
 *
 * It covers the time the reader needs to load and never adds to it: the file starts opening on
 * the same tap, and the reader appears as soon as it is ready.
 */
@Stable
internal class BookOpening(private val saved: MutableState<String?>) {
    private val places = HashMap<String, LayoutCoordinates>()
    private val key: String? get() = saved.value
    val bookId: String? get() = key?.removePrefix(ContinueKey)
    /** Opened from the open pages at the top of home rather than from a cover. */
    val fromOpenPages: Boolean get() = key?.startsWith(ContinueKey) == true
    /** True once the book has been opened and the library is showing again. */
    var returning by mutableStateOf(saved.value != null)
        private set
    /** The tile leaves its place empty while its cover is in the air. */
    private var inFlight by mutableStateOf(saved.value != null)

    fun place(id: String, coordinates: LayoutCoordinates) {
        places[id] = coordinates
    }

    fun hides(id: String): Boolean = inFlight && id == key

    fun hidesContinued(id: String): Boolean = hides(ContinueKey + id)

    fun placeContinued(id: String, coordinates: LayoutCoordinates) = place(ContinueKey + id, coordinates)

    fun place(): Rect? = places[key]?.takeIf { it.isAttached }?.boundsInRoot()?.takeIf { it.width > 1f && it.height > 1f }

    fun start(id: String, continued: Boolean = false) {
        saved.value = if (continued) ContinueKey + id else id
        returning = false
        inFlight = true
    }

    fun giveUp() {
        returning = true
    }

    fun finish() {
        inFlight = false
        returning = false
        saved.value = null
    }

    private companion object {
        const val ContinueKey = "continue|"
    }
}

@Composable
internal fun rememberBookOpening(): BookOpening {
    val saved = rememberSaveable { mutableStateOf<String?>(null) }
    return remember { BookOpening(saved) }
}

/** Draws the cover in flight above the library. Put it last in the screen's root Box. */
@Composable
internal fun BookOpeningLayer(
    opening: BookOpening,
    books: List<RecentFileItem>,
    openPages: OpenPages?,
    isLoading: Boolean,
) {
    val id = opening.bookId ?: return
    val item = remember(id, books) { books.firstOrNull { it.bookId == id } }
    if (item == null) {
        LaunchedEffect(id) { opening.finish() }
        return
    }
    val motion = EpistemeDesign.motion
    val progress = remember(id) { Animatable(if (opening.returning) 1f else 0f) }
    var root by remember { mutableStateOf(IntSize.Zero) }
    var origin by remember { mutableStateOf(Offset.Zero) }
    var from by remember(id) { mutableStateOf<Rect?>(null) }
    var waiting by remember(id) { mutableStateOf(false) }

    LaunchedEffect(id, opening.returning, root) {
        if (root == IntSize.Zero) return@LaunchedEffect
        if (opening.returning) {
            // The grid needs a moment to be laid out again before the cover knows where to land.
            var tries = 0
            while (opening.place() == null && tries++ < 12) withFrameNanos { }
            from = opening.place() ?: from
            progress.animateTo(0f, motion.spring(EpistemeMotion.Move, 0.001f))
            opening.finish()
        } else {
            from = opening.place()
            progress.animateTo(1f, motion.spring(EpistemeMotion.Move, 0.001f))
        }
    }
    // A file that cannot be opened reports its own error; the book then goes back to its place.
    var sawLoading by remember(id) { mutableStateOf(false) }
    LaunchedEffect(id, isLoading) {
        if (isLoading) {
            sawLoading = true
            delay(700)
            waiting = true
        } else {
            waiting = false
            delay(if (sawLoading) 900 else 1_800)
            if (!opening.returning) opening.giveUp()
        }
    }

    Box(
        Modifier.fillMaxSize()
            .onGloballyPositioned {
                root = it.size
                origin = it.boundsInRoot().topLeft
            }
            // Nothing underneath may be tapped while a book is on its way.
            .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent().changes.forEach { it.consume() } } },
    ) {
        if (root == IntSize.Zero) return@Box
        val start = from?.translate(-origin.x, -origin.y)
        val spread = opening.fromOpenPages
        val target = openTarget(root, if (spread && start != null) start.width / start.height else BookCoverRatio)
        Box(Modifier.fillMaxSize().graphicsLayer { alpha = (progress.value * 1.6f).coerceIn(0f, 1f) }.libraryDesk())
        if (!spread || (openPages != null && start != null)) Box(
            Modifier.graphicsLayer {
                val p = progress.value
                val a = start ?: target
                // Same shape at both ends, so one scale fits and the artwork is never stretched.
                val scale = (a.width + (target.width - a.width) * p) / target.width
                transformOrigin = TransformOrigin(0f, 0f)
                translationX = a.left + (target.left - a.left) * p
                translationY = a.top + (target.top - a.top) * p
                scaleX = scale
                scaleY = scale
                if (start == null) alpha = p.coerceIn(0f, 1f)
            },
        ) {
            val density = LocalDensity.current
            val size = Modifier.size(with(density) { target.width.toDp() }, with(density) { target.height.toDp() })
            if (spread && openPages != null) OpenPagesPreview(openPages, size) else BookCover(item, size)
        }
        if (waiting && !opening.returning) {
            CircularProgressIndicator(
                Modifier.align(Alignment.BottomCenter).offset(y = (-28).dp).size(28.dp),
                color = libraryColors.accent,
            )
        }
    }
}

/** Where the page will be: as tall as the window allows, in the middle. */
internal fun openTarget(window: IntSize, ratio: Float): Rect {
    val height = min(window.height * 0.86f, window.width * 0.94f / ratio)
    val width = height * ratio
    return Rect(Offset((window.width - width) / 2f, (window.height - height) / 2f), Size(width, height))
}
