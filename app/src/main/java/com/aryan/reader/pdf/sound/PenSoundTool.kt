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
package com.aryan.reader.pdf.sound

import com.aryan.reader.pdf.InkType

/** The distinct writing sounds. Both highlighter tips share the felt sound. */
enum class PenSoundTool {
    PENCIL, PEN, FOUNTAIN_PEN, HIGHLIGHTER, ERASER
}

/** The sound of an ink tool, or null for tools that never touch the paper. */
fun InkType.penSoundTool(): PenSoundTool? = when (this) {
    InkType.PENCIL -> PenSoundTool.PENCIL
    InkType.PEN -> PenSoundTool.PEN
    InkType.FOUNTAIN_PEN -> PenSoundTool.FOUNTAIN_PEN
    InkType.HIGHLIGHTER, InkType.HIGHLIGHTER_ROUND -> PenSoundTool.HIGHLIGHTER
    InkType.ERASER -> PenSoundTool.ERASER
    InkType.TEXT, InkType.SELECT -> null
}
