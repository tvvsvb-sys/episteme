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

import androidx.compose.ui.graphics.Color
import com.aryan.reader.pdf.AnnotationType
import com.aryan.reader.pdf.InkType
import com.aryan.reader.pdf.data.PdfAnnotation
import com.aryan.reader.shared.pdf.SharedPdfPenPreset
import com.aryan.reader.shared.pdf.SharedPdfPenPresets
import com.google.common.truth.Truth.assertThat
import org.junit.Test

class WritingToolSettingsTest {
    private val blue = ToolLook(Color(0xFF23408E), 0.0036f)

    @Test
    fun `saving a pen twice toggles it`() {
        val saved = toggleFavourite(emptyList(), InkType.PEN, blue, name = "Ballpoint pen", newId = "x")

        assertThat(saved).hasSize(1)
        assertThat(favouriteMatching(saved, InkType.PEN, blue)?.id).isEqualTo("x")
        assertThat(toggleFavourite(saved, InkType.PEN, blue, "Ballpoint pen", "y")).isEmpty()
    }

    @Test
    fun `another colour or width is another favourite`() {
        val saved = toggleFavourite(emptyList(), InkType.PEN, blue, "Ballpoint pen", "x")

        assertThat(favouriteMatching(saved, InkType.PEN, blue.copy(color = Color.Red))).isNull()
        assertThat(favouriteMatching(saved, InkType.PEN, blue.copy(width = 0.006f))).isNull()
        assertThat(favouriteMatching(saved, InkType.GEL_PEN, blue)).isNull()
    }

    @Test
    fun `a full list gives up its oldest favourite`() {
        val full = List(SharedPdfPenPresets.MaxPresets) {
            SharedPdfPenPreset("id$it", "", "PEN", 0xFF000000.toInt() + it, 0.004f)
        }

        val saved = toggleFavourite(full, InkType.BRUSH, blue, "Brush", "new")

        assertThat(saved).hasSize(SharedPdfPenPresets.MaxPresets)
        assertThat(saved.first().id).isEqualTo("id1")
        assertThat(saved.last().id).isEqualTo("new")
    }

    @Test
    fun `highlighter opacity is a share of the strongest one the page allows`() {
        val yellow = Color(0xFFFFE27A)
        val strongest = yellow.withInkOpacity(InkType.HIGHLIGHTER, 1f)

        assertThat(strongest.alpha).isWithin(0.003f).of(0x8C / 255f)
        assertThat(strongest.inkOpacity(InkType.HIGHLIGHTER)).isWithin(0.01f).of(1f)
        val half = strongest.withInkOpacity(InkType.HIGHLIGHTER, 0.5f)
        assertThat(half.inkOpacity(InkType.HIGHLIGHTER)).isWithin(0.01f).of(0.5f)
        assertThat(half.copy(alpha = 1f)).isEqualTo(yellow)
    }

    @Test
    fun `highlighter only eraser leaves pen writing`() {
        val pen = ink(InkType.PEN)
        val flat = ink(InkType.HIGHLIGHTER)
        val round = ink(InkType.HIGHLIGHTER_ROUND)

        assertThat(listOf(pen, flat, round).filter { EraserMode.HIGHLIGHTER.mayErase(it) }).containsExactly(flat, round)
        assertThat(listOf(pen, flat, round).all { EraserMode.WHOLE.mayErase(it) }).isTrue()
        assertThat(EraserMode.fromName("nonsense")).isEqualTo(EraserMode.WHOLE)
    }

    private fun ink(type: InkType) =
        PdfAnnotation(type = AnnotationType.INK, inkType = type, pageIndex = 0, points = emptyList(), color = Color.Black, strokeWidth = 0.01f)
}
