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

import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.aryan.reader.R
import com.aryan.reader.pdf.InkType
import com.aryan.reader.pdf.data.PdfAnnotation
import com.aryan.reader.shared.pdf.SharedPdfPenPreset
import com.aryan.reader.shared.pdf.SharedPdfPenPresets

/** Colour (with opacity) and width of a tool. [width] is a fraction of the page width. */
@Immutable
internal data class ToolLook(val color: Color, val width: Float)

internal val InkType.isHighlighter: Boolean
    get() = this == InkType.HIGHLIGHTER || this == InkType.HIGHLIGHTER_ROUND

internal val InkType.isPen: Boolean get() = this in writingPens

@get:StringRes
internal val InkType.label: Int
    get() = when (this) {
        InkType.PEN -> R.string.writing_tool_ballpoint
        InkType.GEL_PEN -> R.string.writing_tool_gel
        InkType.FOUNTAIN_PEN -> R.string.desktop_fountain_pen
        InkType.CALLIGRAPHY_PEN -> R.string.writing_tool_calligraphy
        InkType.BRUSH -> R.string.writing_tool_brush
        InkType.PENCIL -> R.string.desktop_pencil
        InkType.MARKER -> R.string.writing_tool_marker
        InkType.HIGHLIGHTER -> R.string.writing_tool_flat_highlighter
        InkType.HIGHLIGHTER_ROUND -> R.string.desktop_round_highlighter
        InkType.ERASER -> R.string.content_desc_eraser
        InkType.SELECT -> R.string.writing_tool_lasso
        InkType.TEXT -> R.string.content_desc_text
    }

/** Thickness is shown as on a page 600 units wide, which gives familiar pen sizes. */
internal const val WIDTH_UNITS_PER_PAGE = 600f

internal class WritingColor(val color: Color, @param:StringRes val label: Int)

internal val penColors = listOf(
    WritingColor(Color(0xFF1D1F24), R.string.writing_color_black),
    WritingColor(Color(0xFF23408E), R.string.writing_color_dark_blue),
    WritingColor(Color(0xFF2F7DD1), R.string.writing_color_blue),
    WritingColor(Color(0xFF1F7A55), R.string.writing_color_green),
    WritingColor(Color(0xFFC8372D), R.string.writing_color_red),
    WritingColor(Color(0xFFD9702B), R.string.writing_color_orange),
    WritingColor(Color(0xFF7A4FB5), R.string.writing_color_purple),
    WritingColor(Color(0xFF8A5A3C), R.string.writing_color_brown),
    WritingColor(Color(0xFFC2417F), R.string.writing_color_pink),
    WritingColor(Color(0xFF5D6B64), R.string.writing_color_grey),
    WritingColor(Color(0xFF0F8A93), R.string.writing_color_teal),
)

internal val highlighterColors = listOf(
    WritingColor(Color(0xFFFFE27A), R.string.writing_color_yellow),
    WritingColor(Color(0xFFBDECA8), R.string.writing_color_light_green),
    WritingColor(Color(0xFFA8DCF6), R.string.writing_color_light_blue),
    WritingColor(Color(0xFFF9BDD2), R.string.writing_color_light_pink),
    WritingColor(Color(0xFFFFCB9C), R.string.writing_color_light_orange),
    WritingColor(Color(0xFFDAC8F6), R.string.writing_color_lilac),
)

internal fun InkType.colorChoices(): List<WritingColor> = if (isHighlighter) highlighterColors else penColors

/** Exports cap highlighters at this alpha, so it is what "100%" means for them. */
private const val HIGHLIGHTER_FULL_ALPHA = 0x8C / 255f

private val InkType.fullAlpha: Float get() = if (isHighlighter) HIGHLIGHTER_FULL_ALPHA else 1f

internal fun Color.inkOpacity(tool: InkType): Float = (alpha / tool.fullAlpha).coerceIn(0f, 1f)

internal fun Color.withInkOpacity(tool: InkType, opacity: Float): Color = copy(alpha = tool.fullAlpha * opacity)

internal fun favouriteMatching(
    favourites: List<SharedPdfPenPreset>,
    tool: InkType,
    look: ToolLook,
): SharedPdfPenPreset? = SharedPdfPenPresets.matching(favourites, tool.name, look.color.toArgb(), look.width)

/** Adds this pen, or removes it if it is a favourite already. A full list gives up its oldest pen. */
internal fun toggleFavourite(
    favourites: List<SharedPdfPenPreset>,
    tool: InkType,
    look: ToolLook,
    name: String,
    newId: String,
): List<SharedPdfPenPreset> {
    val existing = favouriteMatching(favourites, tool, look)
    if (existing != null) return SharedPdfPenPresets.remove(favourites, existing.id)
    val room = if (favourites.size >= SharedPdfPenPresets.MaxPresets) favourites.drop(1) else favourites
    return SharedPdfPenPresets.save(room, SharedPdfPenPreset(newId, name, tool.name, look.color.toArgb(), look.width))
}

/** What the eraser takes away. Erasing part of a stroke joins this list with the shared split code. */
internal enum class EraserMode(@param:StringRes val label: Int) {
    WHOLE(R.string.writing_eraser_whole),
    HIGHLIGHTER(R.string.writing_eraser_highlighter);

    fun mayErase(annotation: PdfAnnotation): Boolean = this == WHOLE || annotation.inkType.isHighlighter

    companion object {
        fun fromName(name: String?): EraserMode = entries.firstOrNull { it.name == name } ?: WHOLE
    }
}
