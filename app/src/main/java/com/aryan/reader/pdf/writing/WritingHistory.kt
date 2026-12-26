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

import com.aryan.reader.pdf.HistoryAction
import com.aryan.reader.pdf.data.PdfAnnotation
import com.aryan.reader.pdf.restorePdfAnnotationsById

private typealias PageInk = Map<Int, List<PdfAnnotation>>

private fun PageInk.edit(page: Int, change: (List<PdfAnnotation>) -> List<PdfAnnotation>): PageInk =
    this + (page to change(this[page].orEmpty()))

/** The writing as it was before this action. */
internal fun HistoryAction.undoOn(ink: PageInk): PageInk = when (this) {
    is HistoryAction.Add -> ink.edit(pageIndex) { it - annotation }
    is HistoryAction.AddMany -> {
        val ids = annotations.map { it.id }.toSet()
        ink.edit(pageIndex) { page -> page.filterNot { it.id in ids } }
    }
    is HistoryAction.Remove -> items.entries.fold(ink) { all, (page, erased) -> all.edit(page) { it + erased } }
    is HistoryAction.Erase -> erasure.undo(ink)
    is HistoryAction.Transform -> ink.edit(pageIndex) { restorePdfAnnotationsById(it, before) }
    is HistoryAction.StyleChange -> ink.edit(pageIndex) { restorePdfAnnotationsById(it, before) }
}

/** The writing with this action applied again. */
internal fun HistoryAction.redoOn(ink: PageInk): PageInk = when (this) {
    is HistoryAction.Add -> ink.edit(pageIndex) { it + annotation }
    is HistoryAction.AddMany -> ink.edit(pageIndex) { it + annotations }
    is HistoryAction.Remove -> items.entries.fold(ink) { all, (page, erased) -> all.edit(page) { it - erased.toSet() } }
    is HistoryAction.Erase -> erasure.redo(ink)
    is HistoryAction.Transform -> ink.edit(pageIndex) { restorePdfAnnotationsById(it, after) }
    is HistoryAction.StyleChange -> ink.edit(pageIndex) { restorePdfAnnotationsById(it, after) }
}
