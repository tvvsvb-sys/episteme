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

import android.content.Context
import androidx.core.content.edit
import com.aryan.reader.pdf.SETTINGS_PREFS_NAME
import com.aryan.reader.pdf.data.VirtualPage
import com.aryan.reader.shared.ReaderPaperPreset
import com.aryan.reader.shared.pdf.SharedPageStyle

/** Where a new page goes, seen from the page being read. */
enum class AddPagePlace {
    BEFORE, AFTER, END;

    fun insertIndex(currentPage: Int, pageCount: Int): Int = when (this) {
        BEFORE -> currentPage
        AFTER -> currentPage + 1
        END -> pageCount
    }.coerceIn(0, pageCount)
}

data class AddPageChoice(
    val style: SharedPageStyle = ReaderPaperPreset.NOTEBOOK.style,
    val place: AddPagePlace = AddPagePlace.AFTER,
)

/** The style of the last page the reader added to this book, for "same as the last page". */
fun List<VirtualPage>.lastAddedPageStyle(): SharedPageStyle? =
    filterIsInstance<VirtualPage.BlankPage>().lastOrNull { it.wasManuallyAdded }?.style

private const val ADD_PAGE_STYLE_KEY = "pdf_add_page_style"
private const val ADD_PAGE_PLACE_KEY = "pdf_add_page_place"

fun loadAddPageChoice(context: Context): AddPageChoice {
    val prefs = context.getSharedPreferences(SETTINGS_PREFS_NAME, Context.MODE_PRIVATE)
    val default = AddPageChoice()
    return AddPageChoice(
        style = prefs.getString(ADD_PAGE_STYLE_KEY, null)?.let(SharedPageStyle::fromStorageId) ?: default.style,
        place = AddPagePlace.entries.firstOrNull { it.name == prefs.getString(ADD_PAGE_PLACE_KEY, null) } ?: default.place,
    )
}

fun saveAddPageChoice(context: Context, choice: AddPageChoice) {
    context.getSharedPreferences(SETTINGS_PREFS_NAME, Context.MODE_PRIVATE).edit {
        putString(ADD_PAGE_STYLE_KEY, choice.style.toStorageId())
        putString(ADD_PAGE_PLACE_KEY, choice.place.name)
    }
}
