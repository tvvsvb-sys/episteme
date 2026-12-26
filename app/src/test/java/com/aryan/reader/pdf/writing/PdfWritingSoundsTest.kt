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
import com.aryan.reader.pdf.InkType
import com.aryan.reader.pdf.PdfDrawingState
import com.aryan.reader.pdf.PdfPoint
import com.aryan.reader.pdf.PdfStrokeListener
import com.aryan.reader.pdf.data.AnnotationToolSettings
import com.aryan.reader.pdf.sound.PEN_SOUND_DEFAULT_VOLUME
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class PdfWritingSoundsTest {
    private class Log : PdfStrokeListener {
        val entries = mutableListOf<String>()
        override fun onStrokeStart(tool: InkType) { entries += "start $tool" }
        override fun onStrokeMove(xPx: Float, yPx: Float, eventTimeMillis: Long) { entries += "move $xPx $yPx $eventTimeMillis" }
        override fun onStrokeEnd() { entries += "end" }
        override fun onStrokeCancel() { entries += "cancel" }
    }

    private val log = Log()
    private val state = PdfDrawingState().apply { strokeListener = log }

    @Test
    fun `full volume is the loudness of the approved design`() {
        assertThat(shownSoundVolume(PEN_SOUND_DEFAULT_VOLUME)).isEqualTo(1f)
        assertThat(storedSoundVolume(1f)).isEqualTo(PEN_SOUND_DEFAULT_VOLUME)
        assertThat(shownSoundVolume(storedSoundVolume(0.35f))).isWithin(0.0001f).of(0.35f)
    }

    @Test
    fun `a pen stroke is reported from landing to lifting`() {
        state.onDrawStart(0, PdfPoint(0.1f, 0.1f), InkType.PENCIL, Color.Black, 0.004f)
        state.onStrokeMove(5f, 6f, 7L)
        state.onDrawEnd()

        assertThat(log.entries).containsExactly("start PENCIL", "move 5.0 6.0 7", "end").inOrder()
    }

    @Test
    fun `eraser and cancelled strokes are reported too`() {
        state.onEraserStrokeStart()
        state.onDrawEnd()
        state.onDrawStart(0, PdfPoint(0.1f, 0.1f), InkType.PEN, Color.Black, 0.004f)
        state.onDrawCancel()

        assertThat(log.entries).containsExactly("start ERASER", "end", "start PEN", "cancel").inOrder()
    }

    @Test
    fun `a document opens with the last pen and never with the eraser or text tool`() {
        val brush = AnnotationToolSettings().withSelectedTool(InkType.BRUSH)
        for (tool in listOf(InkType.ERASER, InkType.SELECT, InkType.TEXT)) {
            assertThat(brush.withSelectedTool(tool).withPenInHand().getActiveTool()).isEqualTo(InkType.BRUSH)
        }
        val highlighter = brush.withSelectedTool(InkType.HIGHLIGHTER)
        assertThat(highlighter.withPenInHand()).isEqualTo(highlighter)
    }
}
