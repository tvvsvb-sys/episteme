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
package com.aryan.reader.pdf.writing

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import com.aryan.reader.pdf.InkType
import com.aryan.reader.shared.pdf.SharedPdfPenPreset
import com.aryan.reader.shared.pdf.SharedPdfEraserMode
import com.aryan.reader.shared.pdf.SharedPdfPressureSensitivity

/** Everything the tray shows. */
@Immutable
internal data class WritingTrayModel(
    val tool: InkType,
    val looks: Map<InkType, ToolLook>,
    val favourites: List<SharedPdfPenPreset>,
    val canUndo: Boolean,
    val canRedo: Boolean,
    val edge: TrayEdge,
    val isFolded: Boolean,
    val eraserMode: SharedPdfEraserMode = SharedPdfEraserMode.PART,
    val keepsHighlighterStraight: Boolean = false,
    val settings: WritingSettings = WritingSettings(),
    val hiddenTools: Set<InkType> = emptySet(),
) {
    val look: ToolLook get() = looks.getValue(tool)
}

@Immutable
internal data class WritingSettings(
    val soundsOn: Boolean = true,
    /** 0..1 */
    val volume: Float = 1f,
    val fingersWrite: Boolean = false,
    val pressure: SharedPdfPressureSensitivity = SharedPdfPressureSensitivity.NORMAL,
)

internal interface WritingTrayActions {
    fun pickTool(tool: InkType)
    fun changeLook(tool: InkType, look: ToolLook)
    fun changeEraser(mode: SharedPdfEraserMode)
    fun changeStraightHighlighter(isStraight: Boolean)
    fun pickFavourite(favourite: SharedPdfPenPreset)

    /** Adds the pen in hand to the favourites, or takes it out. */
    fun toggleFavourite(name: String)
    fun undo()
    fun redo()
    fun moveTo(edge: TrayEdge)
    fun fold(isFolded: Boolean)
    fun changeSettings(settings: WritingSettings)
}

internal enum class WritingPanel { TOOL, ALL_PENS, SETTINGS }

/**
 * What the tray remembers by itself: the open panel, and how it keeps out of the way of writing.
 *
 * The reader reports the pen here. Positions are only compared, never stored as Compose state, so
 * that a moving pen costs nothing.
 */
@Stable
internal class WritingTrayState {
    var panel: WritingPanel? by mutableStateOf(null)

    /** From the first stroke until a moment after the last one. */
    var isWriting: Boolean by mutableStateOf(false)
        internal set

    /** The pen came close, so the tray is gone and does not take touches. */
    var isAside: Boolean by mutableStateOf(false)
        internal set

    /** Where the folded tray was dragged to. */
    var penSpot: PenSpot? by mutableStateOf(null)
    internal var onPenSpot: (PenSpot) -> Unit = {}

    /** The pen that shares the tray's free place. */
    internal var guest: InkType? by mutableStateOf(null)

    /** Where the tray and the pen button are, in the pixels of the reader area. */
    internal var occupied: Rect = Rect.Zero

    /** Where the open panel is, in dp like [occupied]. */
    internal var panelBounds: Rect = Rect.Zero
    internal var isNear: (Offset, Rect) -> Boolean = { _, _ -> false }
    private var pen = Offset.Unspecified
    internal var isStroking: Boolean by mutableStateOf(false)
        private set

    /** Every sample of a pointer that may write, before the page sees it. */
    fun onPointerAt(position: Offset) {
        pen = position
        if (isStroking) yieldToPen()
    }

    fun onStrokeActive(isActive: Boolean) {
        isStroking = isActive
        if (!isActive) return
        panel = null
        isWriting = true
        yieldToPen()
    }

    private fun yieldToPen() {
        if (!isAside && pen != Offset.Unspecified && isNear(pen, occupied)) isAside = true
    }

    /** Called once nothing was written for a while. */
    internal fun comeBack() {
        isWriting = false
        isAside = false
    }

    /** A tap beside the open panel and the tray closes it. [position] is in dp. True if it did. */
    fun closePanelFrom(position: Offset): Boolean {
        if (panel == null || panelBounds.contains(position) || occupied.contains(position)) return false
        panel = null
        return true
    }

    fun toggle(which: WritingPanel) {
        panel = if (panel == which) null else which
    }
}
