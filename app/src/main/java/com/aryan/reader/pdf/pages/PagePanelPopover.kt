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
package com.aryan.reader.pdf.pages

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import com.aryan.reader.pdf.writing.floatingPanel
import com.aryan.reader.ui.theme.EpistemeDesign
import com.aryan.reader.ui.theme.EpistemeMotion
import kotlin.math.roundToInt

private val Margin = 8.dp

/**
 * A panel that grows out of [anchor], the button that opened it, in pixels of the area this fills.
 * A tap anywhere else, or Back, closes it. The content learns whether the screen is small.
 */
@Composable
internal fun PagePanelPopover(
    isOpen: Boolean,
    title: String,
    maxWidth: Int,
    anchor: Rect,
    onDismiss: () -> Unit,
    onClosed: () -> Unit = {},
    content: @Composable ColumnScope.(isSmall: Boolean) -> Unit,
) {
    EpistemeDesign {
        val motion = EpistemeDesign.motion
        val progress = remember { Animatable(0f) }
        var isShown by remember { mutableStateOf(false) }
        LaunchedEffect(isOpen) {
            if (isOpen) {
                isShown = true
                progress.animateTo(1f, motion.eased(EpistemeMotion.PopoverOpenMillis))
            } else {
                progress.animateTo(0f, motion.eased(EpistemeMotion.PopoverCloseMillis))
                if (isShown) onClosed()
                isShown = false
            }
        }
        if (!isShown) return@EpistemeDesign
        val currentDismiss by rememberUpdatedState(onDismiss)
        BackHandler(isOpen) { currentDismiss() }
        BoxWithConstraints(
            if (isOpen) Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { currentDismiss() } } else Modifier.fillMaxSize()
        ) {
            val isSmall = this.maxWidth < 700.dp
            Box(Modifier.popoverPlacement(maxWidth, anchor) { progress.value }) {
                Column(
                    Modifier
                        .semantics { paneTitle = title }
                        // Taps between the controls belong to the panel, not to the area around it.
                        .pointerInput(Unit) { detectTapGestures { } }
                        .floatingPanel(24.dp) { it.solid }
                        .padding(16.dp),
                ) { content(isSmall) }
            }
        }
    }
}

private fun Modifier.popoverPlacement(maxWidth: Int, anchor: Rect, progress: () -> Float): Modifier =
    layout { measurable, area ->
        val margin = Margin.roundToPx()
        val gap = 10.dp.roundToPx()
        // On whichever side of the button there is more room.
        val isBelow = anchor.center.y < area.maxHeight / 2f
        val room = if (isBelow) area.maxHeight - anchor.bottom else anchor.top
        val panel = measurable.measure(
            Constraints(
                maxWidth = minOf(maxWidth.dp.roundToPx(), area.maxWidth - 2 * margin),
                maxHeight = (room.roundToInt() - gap - margin).coerceAtLeast(area.maxHeight / 2 - margin),
            )
        )
        val x = (anchor.center.x - panel.width / 2f).roundToInt()
            .coerceIn(margin, (area.maxWidth - margin - panel.width).coerceAtLeast(margin))
        val y = (if (isBelow) anchor.bottom.roundToInt() + gap else anchor.top.roundToInt() - gap - panel.height)
            .coerceIn(margin, (area.maxHeight - margin - panel.height).coerceAtLeast(margin))
        layout(area.maxWidth, area.maxHeight) {
            panel.placeWithLayer(x, y) {
                val shown = progress()
                alpha = (shown * 6f).coerceIn(0f, 1f)
                scaleX = EpistemeMotion.PopoverFromScale + (1f - EpistemeMotion.PopoverFromScale) * shown
                scaleY = scaleX
                transformOrigin = TransformOrigin(
                    ((anchor.center.x - x) / panel.width).coerceIn(0f, 1f),
                    if (isBelow) 0f else 1f,
                )
            }
        }
    }
