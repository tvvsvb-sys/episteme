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
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.aryan.reader.R
import com.aryan.reader.ThemeBuilderView
import com.aryan.reader.shared.ReaderPaperPreset
import com.aryan.reader.shared.ReaderTheme
import com.aryan.reader.shared.pdf.SharedPagePaper

/** The own colours being made: null [theme] starts a new one. */
private class OwnColors(val theme: ReaderTheme?)

/**
 * Paper and page colours of the book, in one place. They apply while choosing, so the page behind
 * is the preview. [paper] comes from [SharedPagePaper.fromThemeId]; null is no paper.
 */
@Composable
fun BookPaperPopover(
    isOpen: Boolean,
    anchor: Rect,
    paper: SharedPagePaper?,
    colors: PageColors,
    onChange: (SharedPagePaper?) -> Unit,
    onDismiss: () -> Unit,
) {
    var editing by remember(isOpen) { mutableStateOf<OwnColors?>(null) }
    PagePanelPopover(isOpen, stringResource(R.string.paper_title), maxWidth = 760, anchor, onDismiss) { isSmall ->
        val own = editing
        if (own == null) {
            BookPaperPanel(paper, colors, isSmall, onChange) { editing = OwnColors(it) }
        } else {
            Box(Modifier.weight(1f, fill = false)) {
                ThemeBuilderView(
                    initialTheme = own.theme,
                    isTexturedMode = own.theme?.textureId != null,
                    globalTextureAlpha = 1f,
                    onSave = { saved ->
                        colors.onOwnThemes(colors.ownThemes.filterNot { it.id == saved.id } + saved)
                        colors.onPick(saved.id)
                        editing = null
                    },
                    onCancel = { editing = null },
                )
            }
        }
    }
}

@Composable
private fun ColumnScope.BookPaperPanel(
    paper: SharedPagePaper?,
    colors: PageColors,
    isSmall: Boolean,
    onChange: (SharedPagePaper?) -> Unit,
    onEdit: (ReaderTheme?) -> Unit,
) {
    val scrolls = Modifier.weight(1f, fill = false)
    if (isSmall) {
        Column(scrolls.verticalScroll(rememberScrollState())) {
            PaperOptions(paper ?: SharedPagePaper(), isChosen = paper != null, onChange)
            Spacer(Modifier.height(20.dp))
            ReadyMadePapers(paper, colors, onChange)
            Spacer(Modifier.height(20.dp))
            PageColorOptions(colors, onEdit)
        }
    } else {
        Row(scrolls, horizontalArrangement = Arrangement.spacedBy(28.dp)) {
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                PaperOptions(paper ?: SharedPagePaper(), isChosen = paper != null, onChange)
            }
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                ReadyMadePapers(paper, colors, onChange)
                Spacer(Modifier.height(20.dp))
                PageColorOptions(colors, onEdit)
            }
        }
    }
}

@Composable
private fun ReadyMadePapers(paper: SharedPagePaper?, colors: PageColors, onChange: (SharedPagePaper?) -> Unit) {
    PanelHeading(stringResource(R.string.paper_ready))
    val isAsPrinted = paper == null && pageColorThemes.none { it.id == colors.themeId } && colors.ownThemes.none { it.id == colors.themeId }
    // The first one takes the paper away again.
    TileGrid(listOf<ReaderPaperPreset?>(null) + ReaderPaperPreset.entries, columns = 4) { preset, modifier ->
        val name = preset?.label ?: stringResource(R.string.paper_as_printed)
        val isChosen = if (preset == null) isAsPrinted else preset.paper == paper
        PaperSampleTile(name, preset?.paper, isChosen, modifier) { onChange(preset?.paper) }
    }
}
