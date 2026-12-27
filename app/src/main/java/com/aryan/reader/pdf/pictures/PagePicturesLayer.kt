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
package com.aryan.reader.pdf.pictures

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.changedToDown
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.aryan.reader.R
import com.aryan.reader.pdf.writing.WritingIcon
import com.aryan.reader.pdf.writing.WritingIconImage
import com.aryan.reader.ui.theme.EpistemeDesign
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * The pictures of one page, under the ink. A finger taps one to arrange it; the pen writes over it
 * as if it were part of the page. [zoom] keeps the handles the same size at any zoom.
 */
@Composable
internal fun PagePicturesLayer(page: String, left: Float, top: Float, width: Int, height: Int, zoom: Float) {
    val pictures = LocalPagePictures.current ?: return
    if (width <= 0 || height <= 0) return
    val onPage = pictures.all.filter { it.page == page }
    if (onPage.isEmpty()) return
    EpistemeDesign {
        Box(Modifier.fillMaxSize()) {
            onPage.forEach { picture ->
                key(picture.id) { PictureOnPage(picture, pictures, left, top, width, height, zoom.coerceAtLeast(0.1f)) }
            }
        }
    }
}

@Composable
private fun PictureOnPage(picture: PagePicture, pictures: PagePictures, left: Float, top: Float, width: Int, height: Int, zoom: Float) {
    val density = LocalDensity.current
    val isSelected = pictures.selected == picture.id
    val image by produceState<ImageBitmap?>(null, picture.id) {
        value = withContext(Dispatchers.IO) { pictures.store.bitmap(picture.id)?.asImageBitmap() }
    }
    val w = picture.width * width
    val h = w / picture.aspect
    val current by rememberUpdatedState(isSelected)
    val colors = EpistemeDesign.colors
    with(density) {
        // Room around the picture, so that its handles can be hit where they stick out.
        val margin = 24.dp.toPx() / zoom
        val grip = 30.dp.toPx() / zoom
        Box(
            Modifier
                .offset { IntOffset((left + picture.x * width - margin).roundToInt(), (top + picture.y * height - margin).roundToInt()) }
                .size((w + 2 * margin).toDp(), (h + 2 * margin).toDp())
                .pointerInput(picture.id, width, height, w, h, margin) {
                    val inside = Rect(Offset(margin, margin), androidx.compose.ui.geometry.Size(w, h))
                    val resize = Rect(inside.bottomRight, grip)
                    val delete = Rect(inside.topRight, grip)
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent()
                            val down = event.changes.singleOrNull()?.takeIf { it.type == PointerType.Touch && it.changedToDown() } ?: continue
                            val start = down.position
                            if (!current) {
                                if (inside.contains(start) && awaitTap(down, viewConfiguration.touchSlop)) pictures.selected = picture.id
                                continue
                            }
                            val isResizing = resize.contains(start)
                            if (!isResizing && !delete.contains(start) && !inside.contains(start)) continue
                            down.consume()
                            var moved = 0f
                            while (true) {
                                val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                                val step = change.positionChange()
                                change.consume()
                                if (!change.pressed) break
                                moved += step.getDistance()
                                if (delete.contains(start) && moved < viewConfiguration.touchSlop) continue
                                pictures.change(picture.id) {
                                    if (isResizing) it.resizedBy(step.x / width) else it.movedBy(step.x / width, step.y / height)
                                }
                            }
                            if (delete.contains(start) && moved < viewConfiguration.touchSlop) pictures.delete(picture.id)
                        }
                    }
                },
        ) {
            val description = stringResource(R.string.picture)
            Box(Modifier.align(Alignment.Center).size(w.toDp(), h.toDp()).semantics { contentDescription = description }) {
                val shown = image
                if (shown != null) {
                    Image(shown, contentDescription = null, Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds)
                } else {
                    Box(Modifier.fillMaxSize().background(Color.Gray.copy(alpha = 0.15f)))
                }
                if (isSelected) Box(Modifier.fillMaxSize().border((2.dp / zoom), colors.accent))
            }
            if (isSelected) {
                val size = 28.dp / zoom
                val out = (margin - size.toPx() / 2f).roundToInt()
                Box(
                    Modifier.align(Alignment.TopEnd).offset { IntOffset(-out, out) }.size(size).background(colors.solid, CircleShape).border(1.dp / zoom, colors.edge, CircleShape),
                    contentAlignment = Alignment.Center,
                ) { WritingIconImage(WritingIcon.CLOSE, Modifier.size(size * 0.5f)) }
                Box(
                    Modifier.align(Alignment.BottomEnd).offset { IntOffset(-out, -out) }.size(size).background(colors.accent, CircleShape),
                    contentAlignment = Alignment.Center,
                ) { WritingIconImage(WritingIcon.RESIZE, Modifier.size(size * 0.55f), colors.onAccent) }
            }
        }
    }
}

/** True for a short touch in one place. Until it lifts nothing is claimed, so the page can still be moved from here. */
private suspend fun androidx.compose.ui.input.pointer.AwaitPointerEventScope.awaitTap(down: PointerInputChange, slop: Float): Boolean {
    while (true) {
        val event = awaitPointerEvent()
        val change = event.changes.firstOrNull { it.id == down.id } ?: return false
        if (event.changes.size > 1 || change.isConsumed) return false
        if ((change.position - down.position).getDistance() > slop || change.uptimeMillis - down.uptimeMillis > 400) return false
        if (!change.pressed) {
            change.consume()
            return true
        }
    }
}
