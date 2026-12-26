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

import com.aryan.reader.pdf.data.VirtualPage
import com.aryan.reader.shared.ReaderTheme
import com.aryan.reader.shared.pdf.SharedPagePaper
import com.aryan.reader.shared.pdf.SharedPagePatternSpec

/** How one page is drawn: its colours, its texture and, for added pages, its template. */
data class PdfPageLook(
    val theme: ReaderTheme,
    val textureAlpha: Float,
    val template: SharedPagePatternSpec? = null,
)

/**
 * An added page keeps the paper it was made with; every other page follows the book. A paper sets
 * its own texture strength, so the older transparency setting only applies to the older themes.
 */
fun resolvePdfPageLook(page: VirtualPage?, bookTheme: ReaderTheme, bookTextureAlpha: Float): PdfPageLook {
    val style = (page as? VirtualPage.BlankPage)?.style
    val paper = style?.paper ?: SharedPagePaper.fromPaperThemeId(bookTheme.id)
    return if (paper == null) {
        PdfPageLook(bookTheme, bookTextureAlpha, style?.template)
    } else {
        PdfPageLook(paper.theme, paper.textureAlpha, style?.template)
    }
}

/** The theme for [themeId] when it is a paper chosen in the Paper panel. */
fun bookPaperTheme(themeId: String?): ReaderTheme? = SharedPagePaper.fromPaperThemeId(themeId)?.theme
