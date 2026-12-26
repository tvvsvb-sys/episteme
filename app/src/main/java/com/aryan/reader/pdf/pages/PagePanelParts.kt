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

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.aryan.reader.R
import com.aryan.reader.pdf.writing.SliderRow
import com.aryan.reader.pdf.writing.WritingText
import com.aryan.reader.pdf.writing.favouriteScribble
import com.aryan.reader.pdf.writing.softClick
import com.aryan.reader.shared.ReaderPaperColor
import com.aryan.reader.shared.ReaderPaperPreset
import com.aryan.reader.shared.ReaderPaperSurfaces
import com.aryan.reader.shared.ReaderTexture
import com.aryan.reader.shared.pdf.SharedPagePaper
import com.aryan.reader.shared.pdf.SharedPagePattern
import com.aryan.reader.shared.pdf.SharedPagePatternSpacing
import com.aryan.reader.shared.pdf.SharedPageStyle
import com.aryan.reader.shared.ui.readerString
import com.aryan.reader.ui.theme.EpistemeDesign
import com.aryan.reader.ui.theme.EpistemeShapes

/** Parts shared by the "Add page" and "Paper" panels. */

internal val SharedPagePattern.label: String @Composable get() = readerString("page_template_$id", displayName)
internal val ReaderPaperColor.label: String @Composable get() = readerString("paper_color_$id", displayName)
internal val ReaderPaperPreset.label: String @Composable get() = readerString("paper_preset_$id", displayName)
internal val ReaderTexture.surfaceLabel: String
    @Composable get() = readerString("paper_surface_${id.removePrefix("paper_")}", displayName)

internal val SharedPagePatternSpacing.labelRes: Int
    get() = when (this) {
        SharedPagePatternSpacing.NARROW -> R.string.page_spacing_narrow
        SharedPagePatternSpacing.MEDIUM -> R.string.page_spacing_medium
        SharedPagePatternSpacing.WIDE -> R.string.page_spacing_wide
    }

@Composable
internal fun PanelHeading(text: String, modifier: Modifier = Modifier) {
    WritingText(text, modifier.padding(bottom = 10.dp).semantics { heading() }, EpistemeDesign.type.heading)
}

/** Equal columns; the last row keeps its tiles the same width as the others. */
@Composable
internal fun <T> TileGrid(items: List<T>, columns: Int, modifier: Modifier = Modifier, tile: @Composable (T, Modifier) -> Unit) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items.chunked(columns).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { tile(it, Modifier.weight(1f)) }
                repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

/** A preview with its name underneath and a ring while it is chosen. */
@Composable
internal fun PreviewTile(
    name: String,
    isSelected: Boolean,
    modifier: Modifier,
    aspect: Float,
    onClick: () -> Unit,
    preview: @Composable BoxScope.() -> Unit,
) {
    val colors = EpistemeDesign.colors
    Column(
        modifier
            .semantics(mergeDescendants = true) { selected = isSelected }
            .softClick(14.dp, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier
                .padding(4.dp)
                .fillMaxWidth()
                .aspectRatio(aspect)
                .drawBehind {
                    if (!isSelected) return@drawBehind
                    val gap = 4.5.dp.toPx()
                    drawRoundRect(
                        colors.accent, Offset(-gap, -gap), Size(size.width + 2 * gap, size.height + 2 * gap),
                        CornerRadius(12.dp.toPx() + gap), Stroke(3.dp.toPx()),
                    )
                }
                .clip(EpistemeShapes.preview)
                .border(1.dp, colors.edge, EpistemeShapes.preview),
            content = preview,
        )
        Box(Modifier.heightIn(min = 22.dp).padding(top = 4.dp), contentAlignment = Alignment.TopCenter) {
            WritingText(name, style = EpistemeDesign.type.hint, align = TextAlign.Center, maxLines = 2)
        }
    }
}

/** Lines that fill a whole page are shown enlarged; tables and planners as a whole. */
private val SharedPagePattern.previewZoom: Float
    get() = when (this) {
        SharedPagePattern.BLANK, SharedPagePattern.CORNELL, SharedPagePattern.VOCABULARY,
        SharedPagePattern.VOCABULARY_EXAMPLES, SharedPagePattern.VERB_TABLE, SharedPagePattern.DAY_PLAN,
        SharedPagePattern.WEEK_PLAN -> 1f
        else -> 2.4f
    }

@Composable
internal fun PageStyleTile(name: String, style: SharedPageStyle, isSelected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    PreviewTile(name, isSelected, modifier, aspect = 0.84f, onClick) {
        PageMiniature(style, pageAspect = 0.84f, Modifier.fillMaxSize(), style.template.pattern.previewZoom)
    }
}

/** Printed and handwritten samples on a paper, because that is what it has to suit. */
@Composable
internal fun PaperSampleTile(name: String, paper: SharedPagePaper?, isSelected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val text = paper?.color?.text ?: Color(0xFF171C1F)
    val pen = if (paper?.color?.isDark == true) Color(0xFF9CC0F6) else Color(0xFF23408E)
    PreviewTile(name, isSelected, modifier, aspect = 1.24f, onClick) {
        Spacer(Modifier.fillMaxSize().pagePaper(paper))
        WritingText(stringResource(R.string.paper_sample), Modifier.padding(start = 9.dp, top = 5.dp), color = text)
        Canvas(Modifier.align(Alignment.BottomEnd).offset(x = (-8).dp, y = (-3).dp).size(28.dp)) {
            drawContext.transform.scale(size.width / 32f, size.width / 32f, Offset.Zero)
            drawPath(favouriteScribble, pen, style = Stroke(2.4f, cap = StrokeCap.Round))
        }
    }
}

@Composable
internal fun PaperOptions(paper: SharedPagePaper, isChosen: Boolean, onChange: (SharedPagePaper) -> Unit) {
    PanelHeading(stringResource(R.string.paper_texture))
    TileGrid(ReaderPaperSurfaces, columns = 5) { surface, modifier ->
        PreviewTile(surface.surfaceLabel, isChosen && surface == paper.surface, modifier, aspect = 1.3f, { onChange(paper.copy(surface = surface)) }) {
            Spacer(Modifier.fillMaxSize().pagePaper(paper.copy(surface = surface)))
        }
    }
    SliderRow(
        label = stringResource(R.string.paper_strength),
        value = paper.strength.toFloat(),
        range = 0f..SharedPagePaper.MaxStrength.toFloat(),
        step = 10f,
        valueText = "${paper.strength}%",
    ) { onChange(paper.copy(strength = it.toInt())) }
    Spacer(Modifier.height(8.dp))
    PanelHeading(stringResource(R.string.paper_color, paper.color.label), Modifier)
    Column(Modifier.fillMaxWidth()) {
        ReaderPaperColor.entries.chunked(6).forEach { row ->
            Row {
                row.forEach { color ->
                    Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                        PaperSwatch(color, isChosen && color == paper.color) { onChange(paper.copy(color = color)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun PaperSwatch(paper: ReaderPaperColor, isSelected: Boolean, onClick: () -> Unit) {
    val colors = EpistemeDesign.colors
    val name = paper.label
    Canvas(
        Modifier
            .size(48.dp)
            .semantics {
                contentDescription = name
                selected = isSelected
            }
            .softClick(24.dp, onClick = onClick),
    ) {
        val radius = 17.dp.toPx()
        drawCircle(paper.background, radius)
        drawCircle(colors.line, radius - 0.75.dp.toPx(), style = Stroke(1.5.dp.toPx()))
        if (isSelected) drawCircle(colors.accent, 21.dp.toPx(), style = Stroke(3.dp.toPx()))
    }
}
