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
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.aryan.reader.R
import com.aryan.reader.pdf.writing.WideButton
import com.aryan.reader.shared.ReaderPaperPreset
import com.aryan.reader.shared.pdf.SharedPagePaper

/**
 * The paper of the book's own pages. It applies while choosing, so the page behind is the preview.
 * [paper] comes from [SharedPagePaper.fromThemeId]; null is the book as printed.
 */
@Composable
fun BookPaperPopover(
    isOpen: Boolean,
    anchor: Rect,
    paper: SharedPagePaper?,
    onChange: (SharedPagePaper?) -> Unit,
    onMoreColors: () -> Unit,
    onDismiss: () -> Unit,
) {
    PagePanelPopover(isOpen, stringResource(R.string.paper_title), maxWidth = 760, anchor, onDismiss) { isSmall ->
        BookPaperPanel(paper, isSmall, onChange, onMoreColors)
    }
}

@Composable
internal fun ColumnScope.BookPaperPanel(paper: SharedPagePaper?, isSmall: Boolean, onChange: (SharedPagePaper?) -> Unit, onMoreColors: () -> Unit) {
    val scrolls = Modifier.weight(1f, fill = false)
    if (isSmall) {
        Column(scrolls.verticalScroll(rememberScrollState())) {
            PaperOptions(paper ?: SharedPagePaper(), isChosen = paper != null, onChange)
            Spacer(Modifier.height(20.dp))
            ReadyMadePapers(paper, onChange, onMoreColors)
        }
    } else {
        Row(scrolls, horizontalArrangement = Arrangement.spacedBy(28.dp)) {
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) { ReadyMadePapers(paper, onChange, onMoreColors) }
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                PaperOptions(paper ?: SharedPagePaper(), isChosen = paper != null, onChange)
            }
        }
    }
}

@Composable
private fun ReadyMadePapers(paper: SharedPagePaper?, onChange: (SharedPagePaper?) -> Unit, onMoreColors: () -> Unit) {
    PanelHeading(stringResource(R.string.paper_ready))
    // The first one takes the paper away again.
    TileGrid(listOf<ReaderPaperPreset?>(null) + ReaderPaperPreset.entries, columns = 4) { preset, modifier ->
        val name = preset?.label ?: stringResource(R.string.paper_as_printed)
        PaperSampleTile(name, preset?.paper, preset?.paper == paper, modifier) { onChange(preset?.paper) }
    }
    WideButton(stringResource(R.string.paper_more_colors), Modifier.padding(top = 12.dp), onMoreColors)
}
