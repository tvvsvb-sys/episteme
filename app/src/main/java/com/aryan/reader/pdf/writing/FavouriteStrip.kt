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

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.aryan.reader.R
import com.aryan.reader.pdf.InkType
import com.aryan.reader.shared.pdf.SharedPdfPenPreset
import com.aryan.reader.ui.theme.EpistemeDesign
import java.util.Locale

internal val SharedPdfPenPreset.inkType: InkType? get() = InkType.entries.firstOrNull { it.name == toolId }

@Composable
internal fun FavouriteStrip(
    model: WritingTrayModel,
    isColumn: Boolean,
    takesTouch: Boolean,
    onPick: (SharedPdfPenPreset) -> Unit,
) {
    val active = favouriteMatching(model.favourites, model.tool, model.look)
    val scroll = rememberScrollState()
    ShowNewFavourite(model.favourites.size, scroll)
    if (isColumn) {
        Column(Modifier.fillMaxSize().fadingEnds(scroll, isColumn = true).verticalScroll(scroll, takesTouch)) {
            model.favourites.chunked(2).forEach { pair ->
                Row { pair.forEach { FavouriteButton(it, it.id == active?.id, takesTouch) { onPick(it) } } }
            }
        }
    } else {
        Row(Modifier.fillMaxSize().fadingEnds(scroll, isColumn = false).horizontalScroll(scroll, takesTouch)) {
            model.favourites.forEach { FavouriteButton(it, it.id == active?.id, takesTouch) { onPick(it) } }
        }
    }
}

/** A pen that was just saved goes to the end of the list, which may be out of sight. */
@Composable
private fun ShowNewFavourite(count: Int, scroll: ScrollState) {
    var known by remember { mutableIntStateOf(count) }
    val motion = EpistemeDesign.motion
    LaunchedEffect(count) {
        if (count > known) scroll.animateScrollTo(scroll.maxValue, motion.eased(280))
        known = count
    }
}

/** Fades the edge behind which there is more. */
private fun Modifier.fadingEnds(scroll: ScrollState, isColumn: Boolean): Modifier =
    graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
        drawContent()
        val fade = 20.dp.toPx()
        val length = if (isColumn) size.height else size.width
        fun mask(from: Float, to: Float) {
            val colors = listOf(Color.Transparent, Color.Black)
            val start = minOf(from, to)
            val topLeft = if (isColumn) Offset(0f, start) else Offset(start, 0f)
            val area = if (isColumn) Size(size.width, fade) else Size(fade, size.height)
            val brush = if (isColumn) Brush.verticalGradient(colors, from, to) else Brush.horizontalGradient(colors, from, to)
            drawRect(brush, topLeft, area, blendMode = BlendMode.DstIn)
        }
        if (scroll.canScrollBackward) mask(0f, fade)
        if (scroll.canScrollForward) mask(length, length - fade)
    }

@Composable
private fun FavouriteButton(favourite: SharedPdfPenPreset, isActive: Boolean, takesTouch: Boolean, onClick: () -> Unit) {
    val colors = EpistemeDesign.colors
    val tool = favourite.inkType ?: return
    val ink = Color(favourite.colorArgb)
    val units = favourite.strokeWidth * WIDTH_UNITS_PER_PAGE
    val description = stringResource(
        R.string.writing_favourite_format, stringResource(tool.label), colorName(tool, ink), formatThickness(units),
    )
    Canvas(
        Modifier
            .size(48.dp)
            .semantics {
                contentDescription = description
                selected = isActive
            }
            .then(if (takesTouch) Modifier.softClick(24.dp, onClick = onClick) else Modifier),
    ) {
        if (isActive) drawCircle(colors.accent, 22.5.dp.toPx(), style = Stroke(3.dp.toPx()))
        val width = if (tool.isHighlighter) 9f else (units * 1.2f).coerceIn(2.2f, 6f)
        val color = if (tool.isHighlighter) ink.copy(alpha = 1f) else ink.readableOn(colors.isDark)
        scale(density, Offset.Zero) {
            translate(left = 8f, top = 8f) {
                drawPath(favouriteScribble, color, style = Stroke(width, cap = StrokeCap.Round))
            }
        }
    }
}

@Composable
internal fun colorName(tool: InkType, color: Color): String {
    val known = tool.colorChoices().firstOrNull { it.color.toArgb() == color.copy(alpha = 1f).toArgb() }
    return stringResource(known?.label ?: R.string.writing_color_own)
}

internal fun formatThickness(units: Float): String =
    if (units >= 10f) String.format(Locale.getDefault(), "%.0f", units) else String.format(Locale.getDefault(), "%.1f", units)
