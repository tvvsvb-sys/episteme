/*
 * Episteme Reader - A native Android document reader.
 * Copyright (C) 2026 Episteme
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as
 * published by the Free Software Foundation, either version 3 of the
 * License, or (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU Affero General Public License for more details.
 *
 * You should have received a copy of the GNU Affero General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 *
 * mail: epistemereader@gmail.com
 */
package com.aryan.reader.pdf.view

import androidx.compose.animation.core.animate
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import com.aryan.reader.ui.theme.EpistemeMotion
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** What a double tap zooms to. */
private const val DOUBLE_TAP_ZOOM = 2.2f

/** A flick carries the page on for about this long. */
private const val GLIDE_MILLIS = 130f

/**
 * The camera of the page views. All pages share it, so a locked zoom stays through page turns.
 *
 * The rest of the reader is told about a new view only when it has come to rest ([onRest]), and
 * about the zoom it is heading for as soon as that is known. While it moves nothing recomposes.
 */
@Stable
internal class PageCamera(private val scope: CoroutineScope) {
    var space by mutableStateOf(PageSpace(Size.Zero, Size.Zero, PageInsets()))
        private set
    var state by mutableStateOf(PageZoom())
        private set

    /** A gesture or an animation is changing the view; sharp rendering waits for its end. */
    var isMoving by mutableStateOf(false)
        private set

    var motion = EpistemeMotion(animationsEnabled = true)
    var onRest: (PageTransform, zoom: Float) -> Unit = { _, _ -> }

    private var settling: Job? = null
    private var growing: Job? = null
    private var pending: PageTransform? = null
    private var dragStart = PageZoom()

    val transform: PageTransform get() = space.transform(state)
    val isZoomed: Boolean get() = state.zoom > 1.01f

    /** A page of another size keeps its own fit but shares zoom and pan. */
    fun transformFor(content: Size): PageTransform = space.copy(content = content).transform(state)

    fun place(area: Size, content: Size, insets: PageInsets) {
        val before = space
        if (area == before.area && content == before.content && insets == before.insets) return
        space = before.copy(area = area, content = content, insets = insets)
        val saved = pending
        if (saved != null) {
            pending = null
            state = space.stateFor(saved)
        } else if (area != before.area) {
            // The screen was turned: what was in the middle has no meaning any more.
            settling?.cancel()
            state = PageZoom(state.zoom, space.panRange(state.zoom).limit(state.pan))
        }
        rest()
    }

    /** Shows a view that was saved earlier, once there is a page to show it on. */
    fun show(view: PageTransform) {
        settling?.cancel()
        if (space.area == Size.Zero || space.content == Size.Zero) {
            pending = view
        } else {
            state = space.stateFor(view)
            rest()
        }
    }

    fun beginDrag() {
        hold()
        isMoving = true
        dragStart = state
    }

    fun drag(stretch: Float, from: Offset, to: Offset, giveWay: Float) {
        state = space.dragged(dragStart, stretch, from, to, giveWay)
    }

    /** [velocity] in pixels per millisecond. */
    fun endDrag(at: Offset, velocity: Offset) =
        settle(space.zoomedTo(state, state.zoom, at, velocity * GLIDE_MILLIS), velocity * 1000f)

    fun doubleTap(at: Offset) = settle(space.zoomedTo(state, if (state.zoom > 1.05f) 1f else DOUBLE_TAP_ZOOM, at))

    fun fitPage() {
        if (state != PageZoom()) settle(PageZoom())
    }

    /** The pen landed: the page stops here, unless it is still outside its limits. */
    fun stopForPen() {
        if (settling?.isActive != true) return
        val isInside = state.zoom in 1f..PageSpace.MAX_PAGE_ZOOM && space.panRange(state.zoom).limit(state.pan) == state.pan
        if (isInside) {
            hold()
            rest()
        }
    }

    fun growTo(fullness: Float) {
        if (fullness == space.fullness && growing?.isActive != true) return
        growing?.cancel()
        // A zoomed page also finds its place within the new limits.
        if (isZoomed) {
            val target = space.copy(fullness = fullness)
            settle(target.zoomedTo(state, state.zoom, Offset(target.area.width / 2f, target.area.height / 2f)))
        }
        growing = scope.launch {
            isMoving = true
            try {
                animate(space.fullness, fullness, animationSpec = motion.eased(EpistemeMotion.FoldMillis)) { value, _ ->
                    space = space.copy(fullness = value)
                }
            } finally {
                growing = null
                if (settling?.isActive != true) rest()
            }
        }
    }

    private fun hold() {
        settling?.cancel()
        settling = null
    }

    private fun rest() {
        isMoving = false
        onRest(transform, state.zoom)
    }

    private fun settle(target: PageZoom, velocity: Offset = Offset.Zero) {
        hold()
        if (!motion.animationsEnabled || space.area == Size.Zero) {
            state = target
            rest()
            return
        }
        isMoving = true
        settling = scope.launch {
            val zoom = CalmSpring(state.zoom, EpistemeMotion.Move).apply { aim(target.zoom) }
            val x = CalmSpring(state.pan.x, EpistemeMotion.Move).apply { aim(target.pan.x, velocity.x) }
            val y = CalmSpring(state.pan.y, EpistemeMotion.Move).apply { aim(target.pan.y, velocity.y) }
            var last = withFrameNanos { it }
            while (!(zoom.isNearTarget(0.0004f) && x.isNearTarget(0.1f) && y.isNearTarget(0.1f))) {
                withFrameNanos { now ->
                    val seconds = ((now - last) / 1e9f).coerceIn(0f, 0.05f)
                    last = now
                    listOf(zoom, x, y).forEach { it.step(seconds) }
                    state = PageZoom(zoom.value, Offset(x.value, y.value))
                }
            }
            state = target
            settling = null
            if (growing?.isActive != true) rest()
        }
    }
}

/** The room between the reader's bars. It does not follow them when they hide, so a tap never moves the page. */
@Composable
internal fun PlacePage(camera: PageCamera, area: Size, content: Size, insets: PageInsets, isFullScreen: Boolean, motion: EpistemeMotion) {
    SideEffect {
        camera.motion = motion
        camera.place(area, content, insets)
    }
    LaunchedEffect(isFullScreen) { camera.growTo(if (isFullScreen) 1f else 0f) }
}

/** The tray is meant to lie a little over the page, as in the approved design; it moves aside for the pen. */
private const val TRAY_OVERLAP = 32f

/** In dp. A bar the reader switched off takes no room; one that is only hidden for now does. */
internal fun restInsets(statusBar: Float, topBar: Float, bottomBar: Float, navigationBar: Float, tray: Float) = PageInsets(
    top = statusBar + topBar + 8f,
    bottom = navigationBar + bottomBar + (tray - TRAY_OVERLAP).coerceAtLeast(8f),
    side = 8f,
)
