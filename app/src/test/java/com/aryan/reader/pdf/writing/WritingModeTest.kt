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

import com.aryan.reader.pdf.InkType
import com.google.common.truth.Truth.assertThat
import org.junit.Test

class WritingModeTest {
    @Test
    fun `a pen needs no edit mode while fingers read`() {
        assertThat(writingNeedsEditMode(InkType.PEN, fingersWrite = false)).isFalse()
        assertThat(writingNeedsEditMode(InkType.HIGHLIGHTER, fingersWrite = false)).isFalse()
        assertThat(writingNeedsEditMode(InkType.PEN, fingersWrite = true)).isTrue()
    }

    @Test
    fun `eraser lasso and text always take the page over`() {
        for (tool in listOf(InkType.ERASER, InkType.SELECT, InkType.TEXT)) {
            assertThat(writingNeedsEditMode(tool, fingersWrite = false)).isTrue()
        }
    }

    @Test
    fun `folding the tray gives fingers back to reading but keeps the tool in hand`() {
        assertThat(pagesAreEdited(isEditMode = true, isTrayFolded = true, tool = InkType.PEN)).isFalse()
        assertThat(pagesAreEdited(isEditMode = true, isTrayFolded = true, tool = InkType.ERASER)).isTrue()
        assertThat(pagesAreEdited(isEditMode = true, isTrayFolded = false, tool = InkType.PEN)).isTrue()
        assertThat(pagesAreEdited(isEditMode = false, isTrayFolded = false, tool = InkType.ERASER)).isFalse()
    }

    @Test
    fun `only the text tool hides the reader bars`() {
        assertThat(writingHidesBars(isEditMode = true, tool = InkType.TEXT)).isTrue()
        assertThat(writingHidesBars(isEditMode = true, tool = InkType.ERASER)).isFalse()
        assertThat(writingHidesBars(isEditMode = false, tool = InkType.TEXT)).isFalse()
    }
}
