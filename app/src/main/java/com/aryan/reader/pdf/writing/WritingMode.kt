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

/*
 * How the tray maps to the reader's edit mode.
 *
 * Edit mode is no longer something to switch on. It is on exactly while the tool in hand has to
 * take touches away from reading: eraser, lasso and text always, pens only when fingers write.
 * A stylus writes without it. The page code keeps its meaning of edit mode unchanged.
 */

/** Tools that work on what is already on the page, or on text, rather than drawing. */
private val InkType.takesPageOver: Boolean
    get() = this == InkType.ERASER || this == InkType.SELECT || this == InkType.TEXT

internal fun writingNeedsEditMode(tool: InkType, fingersWrite: Boolean): Boolean =
    fingersWrite || tool.takesPageOver

/**
 * What the pages get as edit mode. While the tray is folded fingers always read, so a pen needs
 * no edit mode then; an eraser or lasso stays in hand.
 */
internal fun pagesAreEdited(isEditMode: Boolean, isTrayFolded: Boolean, tool: InkType): Boolean =
    isEditMode && (!isTrayFolded || tool.takesPageOver)

/** The text tool has a bar of its own and the keyboard, so the reader's bars make room. */
internal fun writingHidesBars(isEditMode: Boolean, tool: InkType): Boolean =
    isEditMode && tool == InkType.TEXT
