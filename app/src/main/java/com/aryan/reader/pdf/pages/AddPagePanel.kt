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

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.aryan.reader.R
import com.aryan.reader.pdf.writing.ChoiceBar
import com.aryan.reader.pdf.writing.WideButton
import com.aryan.reader.pdf.writing.WritingHint
import com.aryan.reader.pdf.writing.WritingText
import com.aryan.reader.pdf.writing.softClick
import com.aryan.reader.shared.ReaderPaperPreset
import com.aryan.reader.shared.pdf.SharedPagePaper
import com.aryan.reader.shared.pdf.SharedPagePattern
import com.aryan.reader.shared.pdf.SharedPagePatternSpacing
import com.aryan.reader.shared.pdf.SharedPagePatternSpec
import com.aryan.reader.shared.pdf.SharedPageStyle
import com.aryan.reader.ui.theme.EpistemeDesign
import com.aryan.reader.ui.theme.EpistemeShapes

/**
 * Chooses and adds a page. [onAdd] gets the finished choice, which is also remembered for next time;
 * close the panel there. [lastStyle] is the look of the page added before, see [lastAddedPageStyle].
 */
@Composable
fun AddPagePopover(
    isOpen: Boolean,
    anchor: Rect,
    pageAspect: Float,
    lastStyle: SharedPageStyle?,
    onAdd: (AddPageChoice) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    var choice by remember { mutableStateOf(loadAddPageChoice(context)) }
    PagePanelPopover(isOpen, stringResource(R.string.page_add_title), maxWidth = 900, anchor, onDismiss) { isSmall ->
        AddPagePanel(choice, lastStyle, pageAspect, isSmall, onChange = { choice = it }) {
            choice = it
            saveAddPageChoice(context, it)
            onAdd(it)
        }
    }
}

@Composable
internal fun ColumnScope.AddPagePanel(
    choice: AddPageChoice,
    lastStyle: SharedPageStyle?,
    pageAspect: Float,
    isSmall: Boolean,
    onChange: (AddPageChoice) -> Unit,
    onAdd: (AddPageChoice) -> Unit,
) {
    val changeStyle = { style: SharedPageStyle -> onChange(choice.copy(style = style)) }
    val scrolls = Modifier.weight(1f, fill = false)
    if (isSmall) {
        Column(scrolls.verticalScroll(rememberScrollState())) {
            PlaceChoice(choice, onChange)
            ReadyMadePages(choice, columns = 4, onAdd)
            Spacer(Modifier.height(20.dp))
            OwnPage(choice.style, columns = 4, changeStyle)
        }
    } else {
        Row(scrolls, horizontalArrangement = Arrangement.spacedBy(28.dp)) {
            Column(Modifier.weight(0.44f).verticalScroll(rememberScrollState())) {
                PlaceChoice(choice, onChange)
                ReadyMadePages(choice, columns = 4, onAdd)
            }
            Column(Modifier.weight(0.56f).verticalScroll(rememberScrollState())) { OwnPage(choice.style, columns = 7, changeStyle) }
        }
    }
    Spacer(Modifier.height(12.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        LivePreview(choice.style, pageAspect)
        if (lastStyle != null) {
            WideButton(stringResource(R.string.page_add_like_last), Modifier.weight(1f)) { onAdd(choice.copy(style = lastStyle)) }
        }
        AddButton(Modifier.weight(1f)) { onAdd(choice) }
    }
}

@Composable
private fun PlaceChoice(choice: AddPageChoice, onChange: (AddPageChoice) -> Unit) {
    PanelHeading(stringResource(R.string.page_place))
    ChoiceBar(AddPagePlace.entries, choice.place, { it.label }) { onChange(choice.copy(place = it)) }
    Spacer(Modifier.height(16.dp))
}

private val AddPagePlace.label: Int
    get() = when (this) {
        AddPagePlace.BEFORE -> R.string.page_place_before
        AddPagePlace.AFTER -> R.string.page_place_after
        AddPagePlace.END -> R.string.page_place_end
    }

@Composable
private fun ReadyMadePages(choice: AddPageChoice, columns: Int, onAdd: (AddPageChoice) -> Unit) {
    PanelHeading(stringResource(R.string.page_add_ready), Modifier.padding(bottom = 0.dp))
    WritingHint(stringResource(R.string.page_add_ready_hint), Modifier.padding(bottom = 8.dp))
    TileGrid(ReaderPaperPreset.entries, columns) { preset, modifier ->
        PageStyleTile(preset.label, preset.style, isSelected = false, modifier) { onAdd(choice.copy(style = preset.style)) }
    }
}

@Composable
private fun OwnPage(style: SharedPageStyle, columns: Int, onChange: (SharedPageStyle) -> Unit) {
    val paper = style.paper ?: SharedPagePaper()
    PanelHeading(stringResource(R.string.page_add_own))
    TileGrid(SharedPagePattern.entries, columns) { pattern, modifier ->
        val template = style.template.copy(pattern = pattern)
        PageStyleTile(pattern.label, SharedPageStyle(template, paper), pattern == style.template.pattern, modifier) {
            onChange(SharedPageStyle(template, paper))
        }
    }
    Spacer(Modifier.height(12.dp))
    PanelHeading(stringResource(R.string.page_line_spacing))
    ChoiceBar(SharedPagePatternSpacing.entries, style.template.spacing, { it.labelRes }) {
        onChange(SharedPageStyle(SharedPagePatternSpec(style.template.pattern, it), paper))
    }
    Spacer(Modifier.height(16.dp))
    PaperOptions(paper, isChosen = true) { onChange(SharedPageStyle(style.template, it)) }
}

/** The whole page at the shape it will have, kept in view while the options scroll. */
@Composable
private fun LivePreview(style: SharedPageStyle, pageAspect: Float) {
    val paper = style.paper ?: SharedPagePaper()
    val description = stringResource(
        R.string.page_add_preview, style.template.pattern.label, paper.surface.surfaceLabel, paper.color.label,
    )
    val aspect = pageAspect.coerceIn(0.4f, 2.2f)
    val box = if (aspect < 1f) Modifier.height(112.dp).aspectRatio(aspect, matchHeightConstraintsFirst = true) else Modifier.size(112.dp, (112 / aspect).dp)
    PageMiniature(
        SharedPageStyle(style.template, paper),
        aspect,
        box
            .semantics { contentDescription = description }
            .clip(EpistemeShapes.page)
            .border(1.dp, EpistemeDesign.colors.edge, EpistemeShapes.page),
    )
}

@Composable
private fun AddButton(modifier: Modifier, onClick: () -> Unit) {
    val colors = EpistemeDesign.colors
    Box(
        modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .softClick(14.dp, onClick = onClick)
            .background(colors.accent, EpistemeShapes.button)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        WritingText(stringResource(R.string.page_add_confirm), style = EpistemeDesign.type.heading, color = colors.onAccent, align = TextAlign.Center)
    }
}
