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
    RULER("M3.5 15.5 15.5 3.5 20.5 8.5 8.5 20.5zM7 12l2 2M10 9l2.6 2.6M13 6l2 2"),
    TAPE("M3 8.5h13.5l4.5 7H3zM7.5 8.5v7M12 8.5v7"),
    TURN("M19.5 12a7.5 7.5 0 1 1-2.2-5.3M19.5 3.5v4h-4"),
    COPY("M9 9h10.5v10.5H9zM5.5 15H4.5V4.5H15v1"),
    DUPLICATE("M9 9h10.5v10.5H9zM5.5 15H4.5V4.5H15v1M14.2 11.8v5M11.7 14.3h5"),
    DELETE("M4.5 7h15M9.5 7V4.5h5V7M6.5 7l1 13h9l1-13M10.2 11v5M13.8 11v5"),
    COLOR("M12 3.5c3.5 4 6 6.8 6 10a6 6 0 0 1-12 0c0-3.2 2.5-6 6-10z"),
    THICKNESS("M4 6.5h16M4 12h16M4 18h16", 2.4f);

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
