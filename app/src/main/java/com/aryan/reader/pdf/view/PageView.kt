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
package com.aryan.reader.pdf.view

import android.content.Context
import android.content.SharedPreferences
import com.aryan.reader.shared.reader.ReaderPageSpreadMode

/** From this smallest width on a device is a tablet. */
private const val TABLET_WIDTH_DP = 600

/** Two pages side by side on a tablet held wide, one page everywhere else. */
internal fun automaticPageSpread(smallestScreenWidthDp: Int, areaWidth: Float, areaHeight: Float): ReaderPageSpreadMode =
    if (smallestScreenWidthDp >= TABLET_WIDTH_DP && areaWidth > areaHeight) ReaderPageSpreadMode.TWO_PAGE else ReaderPageSpreadMode.SINGLE

/**
 * Whether the reader chose how pages are shown, in which case nothing is automatic.
 *
 * Earlier versions saved the scrolling view for everybody, chosen or not, so that alone says
 * nothing. Page view or a page spread in the old settings can only have been chosen.
 */
internal fun wasPageViewChosen(marker: Boolean?, hadSpreadChoice: Boolean, oldViewWasPages: Boolean): Boolean =
    marker ?: (hadSpreadChoice || oldViewWasPages)

private const val CHOSEN_KEY = "pdf_page_view_chosen"

/** Reads the choice, and writes it down the first time, before automatic values are saved over the old ones. */
internal fun loadPageViewChosen(prefs: SharedPreferences, spreadKey: String, viewKey: String, pagesName: String): Boolean {
    val marker = if (prefs.contains(CHOSEN_KEY)) prefs.getBoolean(CHOSEN_KEY, false) else null
    val isChosen = wasPageViewChosen(marker, prefs.contains(spreadKey), prefs.getString(viewKey, null) == pagesName)
    if (marker == null) prefs.edit().putBoolean(CHOSEN_KEY, isChosen).apply()
    return isChosen
}

internal fun savePageViewChosen(context: Context, prefsName: String) =
    context.getSharedPreferences(prefsName, Context.MODE_PRIVATE).edit().putBoolean(CHOSEN_KEY, true).apply()
