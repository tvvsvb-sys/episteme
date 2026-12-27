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

/**
 * The writing sounds: noise through a band-pass filter at [centreHz].
 *
 * Much lower than in the first design, whose high tones the owner found harsh.
 *
 * [ids] are the names a tool goes by: the design's short id first, then the
 * [InkType] names, including pens that are only being added now.
 */
enum class PenSoundTool(
    internal val centreHz: Float,
    internal val q: Float,
    internal val level: Float,
    internal vararg val ids: String
) {
    BALLPOINT(750f, 0.8f, 0.34f, "ball", "PEN"),
    GEL(650f, 0.8f, 0.24f, "gel", "GEL_PEN"),
    FOUNTAIN_PEN(1200f, 1.1f, 0.30f, "fountain", "FOUNTAIN_PEN"),
    CALLIGRAPHY(1070f, 1.2f, 0.36f, "calli", "CALLIGRAPHY_PEN", "CALLIGRAPHY"),
    BRUSH(420f, 0.6f, 0.40f, "brush"),
    PENCIL(1530f, 0.6f, 0.62f, "pencil"),
    MARKER(510f, 1.8f, 0.50f, "marker"),
    FLAT_HIGHLIGHTER(530f, 1.6f, 0.42f, "high", "HIGHLIGHTER"),
    ROUND_HIGHLIGHTER(530f, 1.4f, 0.40f, "round", "HIGHLIGHTER_ROUND"),
    ERASER(420f, 0.7f, 0.80f, "eraser");

    companion object {
        /** The sound for a tool id in any letter case, or null if that tool is silent or unknown. */
        fun forId(id: String): PenSoundTool? =
            entries.firstOrNull { tool -> tool.ids.any { it.equals(id, ignoreCase = true) } }
    }
}

/** The sound of an ink tool, or null for tools that never touch the paper. */
fun InkType.penSoundTool(): PenSoundTool? = PenSoundTool.forId(name)

/** Single sounds that are not strokes: a noise sweep from [fromHz] to [toHz]. */
enum class PenSoundEffect(
    internal val fromHz: Float,
    internal val toHz: Float,
    internal val seconds: Float,
    internal val level: Float
) {
    PAGE_TURN(700f, 2600f, 0.40f, 0.50f),
    TAPE_PEEL(1500f, 4200f, 0.30f, 0.55f),
    TAPE_STICK(900f, 500f, 0.10f, 0.50f)
}

/**
 * How much louder a paper texture makes the pen; 1 for smooth or unknown papers.
 * Takes the design's ids and stored ones, such as "paper_kraft_dark@1.2".
 */
fun penSoundRoughness(textureId: String?): Float = when (
    textureId?.substringBefore('@')?.removePrefix("paper_")?.removeSuffix("_dark")
) {
    "laid" -> 1.1f
    "recycled" -> 1.25f
    "linen" -> 1.3f
    "fibre", "kraft" -> 1.4f
    "cold", "cold_press" -> 1.5f
    else -> 1f
}
