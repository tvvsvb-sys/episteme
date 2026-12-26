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

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.aryan.reader.R
import com.aryan.reader.pdf.PdfTapeColors
import com.aryan.reader.pdf.PdfTapeHeights
import com.aryan.reader.pdf.PdfTapeLook
import kotlin.math.roundToInt

internal val tapeColors = PdfTapeColors.zip(
    listOf(
        R.string.writing_color_light_orange, R.string.writing_color_light_green, R.string.writing_color_light_blue,
        R.string.writing_color_yellow, R.string.writing_color_lilac, R.string.writing_color_grey,
    )
) { color, label -> WritingColor(color, label) }

@Composable
internal fun RulerPanel(angle: Float, onTurn: (Float) -> Unit, onPutAway: () -> Unit) {
    PanelHeading(stringResource(R.string.writing_ruler))
    WritingHint(stringResource(R.string.writing_ruler_hint), Modifier.padding(bottom = 6.dp))
    val degrees = angle.roundToInt()
    SliderRow(stringResource(R.string.writing_ruler_angle), degrees.toFloat(), -90f..90f, 1f, "$degrees\u00B0", onTurn)
    Spacer(Modifier.height(8.dp))
    WideButton(stringResource(R.string.writing_ruler_put_away), onClick = onPutAway)
}

@Composable
internal fun TapePanel(look: PdfTapeLook, onChange: (PdfTapeLook) -> Unit) {
    PanelHeading(stringResource(R.string.writing_tape))
    WritingHint(stringResource(R.string.writing_tape_hint), Modifier.padding(bottom = 6.dp))
    val units = look.height * WIDTH_UNITS_PER_PAGE
    SliderRow(
        stringResource(R.string.writing_tape_height), units,
        PdfTapeHeights.start * WIDTH_UNITS_PER_PAGE..PdfTapeHeights.endInclusive * WIDTH_UNITS_PER_PAGE, 2f,
        units.roundToInt().toString(),
    ) { onChange(look.copy(height = it / WIDTH_UNITS_PER_PAGE)) }
    ColorGrid(tapeColors, look.color) { onChange(look.copy(color = it.copy(alpha = 1f))) }
}
