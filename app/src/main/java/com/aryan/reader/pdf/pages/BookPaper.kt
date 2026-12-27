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

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import com.aryan.reader.shared.pdf.pdfPaginatedViewerBackgroundColor
import com.aryan.reader.shared.ReaderTheme
import com.aryan.reader.shared.pdf.SharedPagePaper

/** What a book looks like until the reader chooses: white paper with a fine grain that can be seen. */
val DefaultBookPaper = SharedPagePaper()

/** Stored when the reader wants no paper. Any id that names no theme shows the page as printed. */
const val AS_PRINTED_THEME_ID = "as_printed"

/** The theme for [themeId] when it is a paper chosen in the Paper panel. */
fun bookPaperTheme(themeId: String?): ReaderTheme? = SharedPagePaper.fromPaperThemeId(themeId)?.theme

/** A paper has its own strength; the older transparency setting belongs to the older themes. */
fun bookTextureAlpha(theme: ReaderTheme, globalTransparency: Float): Float =
    SharedPagePaper.fromPaperThemeId(theme.id)?.textureAlpha ?: (1f - globalTransparency)

/**
 * Themes redraw the page in two colours, which turns every picture grey. A light paper shines
 * through the print instead, so figures keep their colours. False for all other themes.
 */
fun ReaderTheme.isTintingPaper(): Boolean = !isDark && SharedPagePaper.fromPaperThemeId(id) != null

/**
 * Light pages lie on the app's own desk, [desk], which is dark in dark mode. Without this white
 * paper would light up the whole screen. Themes that colour the screen on purpose still do.
 */
fun ReaderTheme.colorAroundPage(desk: Color): Color =
    if (isTintingPaper() || id == "no_theme" || id == "system") desk else pdfPaginatedViewerBackgroundColor(this)

/** Null on white, where there is nothing to tint. */
fun ReaderTheme.paperTintFilter(): ColorFilter? {
    val paper = backgroundColor
    if (paper == Color.White) return null
    return ColorFilter.colorMatrix(
        ColorMatrix(
            floatArrayOf(
                paper.red, 0f, 0f, 0f, 0f,
                0f, paper.green, 0f, 0f, 0f,
                0f, 0f, paper.blue, 0f, 0f,
                0f, 0f, 0f, 1f, 0f,
            )
        )
    )
}

/**
 * Earlier versions stored "no_theme" for everybody who opened the theme menu, so it says nothing
 * about paper. It gives way to the default paper once; [isPaperKnown] is true from then on.
 */
fun initialBookThemeId(stored: String?, isPaperKnown: Boolean): String =
    if (stored == null || (!isPaperKnown && stored == "no_theme")) DefaultBookPaper.theme.id else stored
