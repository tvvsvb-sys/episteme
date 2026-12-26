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

import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.aryan.reader.pdf.PdfPenInputPolicy
import com.aryan.reader.pdf.isPdfPen

/** How far a page gives way past its edge. */
private val GiveWay = 90.dp

/**
 * Zooms, moves and turns the page or spread under [camera] with the fingers.
 *
 * Two fingers are taken before anything on the page sees them. One finger is only used when nothing
 * on the page wanted it, so text boxes, selection handles and links keep working on a zoomed page.
 */
internal fun Modifier.pageGestures(
    camera: PageCamera,
    policy: PdfPenInputPolicy,
    rules: () -> PageGestureRules,
    onSwipe: (direction: Int) -> Unit,
    onZoomIsLocked: () -> Unit,
): Modifier = pointerInput(camera, policy) {
    val navigator = PageNavigator(density, viewConfiguration.touchSlop)

    fun apply(steps: List<PageGestureStep>) = steps.forEach { step ->
        when (step) {
            is PageGestureStep.Begin -> camera.beginDrag()
            is PageGestureStep.Move -> camera.drag(step.stretch, step.from, step.to, GiveWay.toPx())
            is PageGestureStep.End -> camera.endDrag(step.at, step.velocity)
            is PageGestureStep.Swipe -> onSwipe(step.direction)
            PageGestureStep.ZoomIsLocked -> onZoomIsLocked()
        }
    }

    try {
        awaitPointerEventScope {
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                if (event.changes.any { it.type.isPdfPen && it.pressed }) {
                    apply(navigator.cancel())
                    camera.stopForPen()
                    continue
                }
                val touches = event.touchesOf(policy)
                val millis = event.changes.firstOrNull()?.uptimeMillis ?: continue
                if (touches.size >= 2 || navigator.ownsFingers) {
                    apply(navigator.onTouches(touches, millis, rules()))
                    event.consumeTouches()
                } else {
                    // The same event again, after the page had its turn.
                    val after = awaitPointerEvent(PointerEventPass.Main)
                    val isTaken = after.changes.any { it.isConsumed }
                    apply(navigator.onTouches(touches, millis, rules(), isTaken))
                    if (navigator.ownsFingers && !isTaken) after.consumeTouches()
                }
            }
        }
    } finally {
        apply(navigator.cancel())
    }
}

private fun PointerEvent.touchesOf(policy: PdfPenInputPolicy): List<PageTouch> = changes
    .filter { it.type == PointerType.Touch && it.pressed && !policy.isTouchBlocked(it.id.value) }
    .map { PageTouch(it.id.value, it.position) }

private fun PointerEvent.consumeTouches() = changes.forEach { if (it.type == PointerType.Touch) it.consume() }
