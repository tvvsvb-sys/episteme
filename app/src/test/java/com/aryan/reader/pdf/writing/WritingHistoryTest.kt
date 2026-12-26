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
import com.aryan.reader.pdf.HistoryAction
import com.aryan.reader.pdf.InkType
import com.aryan.reader.pdf.data.PdfAnnotation
import com.aryan.reader.pdf.PdfPoint
import com.google.common.truth.Truth.assertThat
import org.junit.Test

class WritingHistoryTest {
    private fun stroke(x: Float, color: Color = Color.Black, id: String = "s$x") = PdfAnnotation(
        type = AnnotationType.INK, inkType = InkType.PEN, pageIndex = 0,
        points = listOf(PdfPoint(x, 0.1f), PdfPoint(x, 0.2f)), color = color, strokeWidth = 0.004f, id = id,
    )

    private val a = stroke(0.1f)
    private val b = stroke(0.2f)

    @Test
    fun `undo then redo of every action gives the same page back`() {
        val recoloured = a.copy(color = Color.Red)
        val cases = listOf(
            HistoryAction.Add(0, b) to mapOf(0 to listOf(a, b)),
            HistoryAction.Remove(mapOf(0 to listOf(b))) to mapOf(0 to listOf(a)),
            HistoryAction.AddMany(0, listOf(a, b)) to mapOf(0 to listOf(a, b)),
            HistoryAction.StyleChange(0, before = listOf(a), after = listOf(recoloured)) to mapOf(0 to listOf(recoloured, b)),
            HistoryAction.Transform(0, before = listOf(a), after = listOf(recoloured)) to mapOf(0 to listOf(recoloured, b)),
        )
        for ((action, page) in cases) {
            val undone = action.undoOn(page)
            assertThat(undone).isNotEqualTo(page)
            assertThat(action.redoOn(undone)).isEqualTo(page)
        }
    }

    @Test
    fun `undo restores what was erased and leaves other pages alone`() {
        val other = mapOf(3 to listOf(stroke(0.5f)))

        val undone = HistoryAction.Remove(mapOf(0 to listOf(b))).undoOn(other + (0 to listOf(a)))

        assertThat(undone[0]).containsExactly(a, b)
        assertThat(undone[3]).isEqualTo(other[3])
    }
}
