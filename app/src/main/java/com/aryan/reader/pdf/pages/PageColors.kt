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

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.background
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.aryan.reader.R
import com.aryan.reader.pdf.writing.ChoiceBar
import com.aryan.reader.pdf.writing.SwitchRow
import com.aryan.reader.pdf.writing.WideButton
import com.aryan.reader.pdf.writing.WritingText
import com.aryan.reader.shared.BuiltInPdfReaderThemes
import com.aryan.reader.shared.ReaderPaperPreset
import com.aryan.reader.shared.ReaderTheme
import com.aryan.reader.shared.pdf.PdfReverseColorMode
import com.aryan.reader.shared.pdf.SharedPagePaper

/** Colours that redraw the page, next to the papers: dark, sepia, reversed and the reader's own. */
class PageColors(
    val themeId: String,
    val ownThemes: List<ReaderTheme>,
    val reverseMode: PdfReverseColorMode,
    val keepsPictures: Boolean,
    val isForThisBook: Boolean,
    val onPick: (String) -> Unit,
    val onReverseMode: (PdfReverseColorMode) -> Unit,
    val onKeepPictures: (Boolean) -> Unit,
    val onForThisBook: (Boolean) -> Unit,
    val onOwnThemes: (List<ReaderTheme>) -> Unit,
)

/** Without those that the papers already offer, and without "no theme", which is "As printed". */
internal val pageColorThemes: List<ReaderTheme> =
    BuiltInPdfReaderThemes.filter { it.id != "no_theme" && it.id != "light" && ReaderPaperPreset.forThemeId(it.id) == null }

private val PdfReverseColorMode.label: Int
    get() = when (this) {
        PdfReverseColorMode.RGB -> R.string.pdf_reverse_rgb
        PdfReverseColorMode.LIGHTNESS -> R.string.pdf_reverse_lightness
        PdfReverseColorMode.LUMA_SRGB_LINEAR -> R.string.pdf_reverse_luma_srgb
        PdfReverseColorMode.LUMA_SYMMETRIC -> R.string.pdf_reverse_luma_symmetric
    }

@Composable
internal fun PageColorOptions(colors: PageColors, onEdit: (ReaderTheme?) -> Unit) {
    PanelHeading(stringResource(R.string.paper_page_colors))
    TileGrid(pageColorThemes + colors.ownThemes, columns = 4) { theme, modifier ->
        PreviewTile(theme.name, theme.id == colors.themeId, modifier, aspect = 1.24f, { colors.onPick(theme.id) }) {
            Spacer(Modifier.fillMaxSize().background(if (theme.backgroundColor.isSpecified) theme.backgroundColor else Color.White))
            WritingText(
                stringResource(R.string.paper_sample),
                Modifier.padding(start = 9.dp, top = 5.dp),
                color = if (theme.textColor.isSpecified) theme.textColor else Color.Black,
            )
        }
    }
    if (colors.themeId == "reverse") {
        Column(Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            PdfReverseColorMode.entries.chunked(2).forEach { pair ->
                ChoiceBar(pair, colors.reverseMode, { it.label }, onSelect = colors.onReverseMode)
            }
        }
    }
    val own = colors.ownThemes.firstOrNull { it.id == colors.themeId }
    if (own != null) {
        Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            WideButton(stringResource(R.string.action_edit), Modifier.weight(1f)) { onEdit(own) }
            WideButton(stringResource(R.string.action_delete), Modifier.weight(1f)) {
                colors.onOwnThemes(colors.ownThemes - own)
                colors.onPick(DefaultBookPaper.theme.id)
            }
        }
    }
    WideButton(stringResource(R.string.paper_own_colors), Modifier.padding(top = 12.dp)) { onEdit(null) }
    Spacer(Modifier.height(8.dp))
    if (SharedPagePaper.fromPaperThemeId(colors.themeId)?.color?.isDark != false) {
        SwitchRow(R.string.theme_preserve_image_colors, colors.keepsPictures, colors.onKeepPictures)
    }
    SwitchRow(R.string.paper_only_this_book, colors.isForThisBook, colors.onForThisBook)
}
