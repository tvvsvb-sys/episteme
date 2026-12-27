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

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import com.aryan.reader.ui.theme.EpistemeDesign

/** Line icons on a 24 unit grid. */
internal enum class WritingIcon(data: String, val width: Float = 2f) {
    UNDO("M8.5 5 4 9.5 8.5 14M4.5 9.5H14a5 5 0 0 1 0 10h-3"),
    REDO("M15.5 5 20 9.5 15.5 14M19.5 9.5H10a5 5 0 0 0 0 10h3"),
    ALL_PENS("m4 20 1-4.5L14.5 6l3.5 3.5L8.5 19zM12.5 8l3.5 3.5M18.5 14.5v6M15.5 17.5h6"),
    SETTINGS("M4 8h9M19 8h1M4 16h1M11 16h9M13.4 8a2.6 2.6 0 1 0 5.2 0a2.6 2.6 0 1 0 -5.2 0zM5.4 16a2.6 2.6 0 1 0 5.2 0a2.6 2.6 0 1 0 -5.2 0z"),
    GRIP("M9 6h.01M15 6h.01M9 12h.01M15 12h.01M9 18h.01M15 18h.01", 3f),
    FOLD("M6 9.5 12 15.5 18 9.5"),
    FULL_SCREEN("M4 9V4h5M15 4h5v5M20 15v5h-5M9 20H4v-5"),
    LEAVE_FULL_SCREEN("M9 4v5H4M20 9h-5V4M15 20v-5h5M4 15h5v5"),
    TWO_PAGES("M12 6.5C10 5 7 4.5 3.5 4.5v14c3.5 0 6.5 .5 8.500 2 2-1.500 5-2 8.500-2v-14C17 4.500 14 5 12 6.500zM12 6.500v14"),
    SPLIT("M4.500 4h15v6.500h-15zM4.500 13.500h15V20h-15z"),
    BOOKMARK("M7 4h10v16.500l-5-4-5 4z"),
    ADD_PAGE("M12 5v14M5 12h14"),
    EXPORT("M12 15V4M7.500 8 12 3.500 16.500 8M5 12v7.500h14V12"),
    CLOSE("M6 6l12 12M18 6 6 18", 2.6f),
    RESIZE("M9 19h10V9M19 19 5 5M5 13V5h8", 2.4f),
    PICTURE("M4 5h16v14H4zM4 16l5-5 4 4 2.500-2.500L20 17M15.500 9h.01"),
    LINES("M5 3.500h14v17H5zM8.500 9h7M8.500 13h7M8.500 17h4"),
    MORE("M12 5.500h.01M12 12h.01M12 18.500h.01", 3.4f),
    BACK("M10.5 5 4 12l6.5 7M4.5 12H20"),
    PAGE_LEFT("M14.5 5.5 8 12l6.5 6.5"),
    PAGE_RIGHT("M9.5 5.5 16 12l-6.5 6.5"),
    PAPER("M6 3.5h8.5L19 8v12.5H6zM14 3.5V8.5h5M9 12.5h7M9 16h5"),
    LOCKED("M8 11h8a2.5 2.5 0 0 1 2.5 2.5v4a2.5 2.5 0 0 1-2.5 2.5h-8a2.5 2.5 0 0 1-2.5-2.5v-4A2.5 2.5 0 0 1 8 11zM8.5 11V8a3.5 3.5 0 0 1 7 0v3"),
    UNLOCKED("M8 11h8a2.5 2.5 0 0 1 2.5 2.5v4a2.5 2.5 0 0 1-2.5 2.5h-8a2.5 2.5 0 0 1-2.5-2.5v-4A2.5 2.5 0 0 1 8 11zM8.5 11V7.5a3.5 3.5 0 0 1 6.7-1.4");

    val path: Path = PathParser().parsePathString(data).toPath()
}

@Composable
internal fun WritingIconImage(icon: WritingIcon, modifier: Modifier = Modifier, tint: Color = EpistemeDesign.colors.ink) {
    Canvas(modifier) {
        scale(size.minDimension / 24f, Offset.Zero) {
            drawPath(icon.path, tint, style = Stroke(icon.width, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}
