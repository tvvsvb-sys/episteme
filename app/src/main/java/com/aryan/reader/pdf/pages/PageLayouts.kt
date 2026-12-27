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
import android.graphics.Bitmap
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.layout.layout
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.font.createFontFamilyResolver
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import com.aryan.reader.R
import com.aryan.reader.androidSharedStringResolver
import com.aryan.reader.pdf.SETTINGS_PREFS_NAME
import com.aryan.reader.pdf.data.VirtualPage
import com.aryan.reader.pdf.pictures.pageKey
import com.aryan.reader.pdf.writing.ChoiceBar
import com.aryan.reader.pdf.writing.WideButton
import com.aryan.reader.shared.pdf.SharedPagePaper
import com.aryan.reader.shared.pdf.SharedPagePattern
import com.aryan.reader.shared.pdf.SharedPagePatternSpacing
import com.aryan.reader.shared.pdf.SharedPagePatternSpec
import com.aryan.reader.shared.ui.readerString
import com.aryan.reader.shared.ui.sharedPagePattern
import com.aryan.reader.shared.ui.sharedPagePatternDrawing
import kotlin.math.roundToInt
import org.json.JSONObject

private const val LAYOUTS_KEY = "pdf_page_layouts_"

/** The layout of each page that has one, by the page's own key, so that it follows the page. */
internal fun loadPageLayouts(context: Context, bookId: String): Map<String, String> {
    val json = context.getSharedPreferences(SETTINGS_PREFS_NAME, Context.MODE_PRIVATE).getString(LAYOUTS_KEY + bookId, null) ?: return emptyMap()
    return runCatching { JSONObject(json).let { all -> all.keys().asSequence().associateWith { all.getString(it) } } }.getOrDefault(emptyMap())
}

/** What a page without an entry of its own looks like: as the page before it, for pages just added to a note. */
internal fun layoutsWithNewPages(layouts: Map<String, String>, pages: List<String>): Map<String, String> {
    val result = layouts.toMutableMap()
    pages.forEachIndexed { index, page ->
        if (page !in result && index > 0 && page.startsWith("blank:")) result[pages[index - 1]]?.let { result[page] = it }
    }
    return result
}

@Stable
class PageLayouts(private val context: Context, private val bookId: String) {
    private var byPage: Map<String, String> by mutableStateOf(loadPageLayouts(context, bookId))

    fun of(page: String): SharedPagePatternSpec? = byPage[page]?.let { SharedPagePatternSpec.fromStorageId(it) }

    fun change(pages: List<String>, layout: SharedPagePatternSpec) =
        save(byPage + pages.associateWith { layout.toStorageId() ?: SharedPagePattern.BLANK.id })

    fun includeNewPages(pages: List<String>) {
        val next = layoutsWithNewPages(byPage, pages)
        if (next != byPage) save(next)
    }

    private fun save(next: Map<String, String>) {
        byPage = next
        context.getSharedPreferences(SETTINGS_PREFS_NAME, Context.MODE_PRIVATE).edit { putString(LAYOUTS_KEY + bookId, JSONObject(next).toString()) }
    }
}

val LocalPageLayouts = staticCompositionLocalOf<PageLayouts?> { null }

/** The layout to export for [page], or null for an empty one. */
internal fun exportLayout(layouts: Map<String, String>, page: VirtualPage?, pageIndex: Int): SharedPagePatternSpec? {
    val chosen = layouts[pageKey(page, pageIndex)] ?: (page as? VirtualPage.BlankPage)?.patternId
    return SharedPagePatternSpec.fromStorageId(chosen).takeIf { it.pattern != SharedPagePattern.BLANK }
}

/** Draws [layout] over the whole of [bitmap], as it looks on the page. */
internal fun drawLayout(context: Context, bitmap: Bitmap, layout: SharedPagePatternSpec, isDarkPaper: Boolean) {
    val density = Density(1f)
    val size = Size(bitmap.width.toFloat(), bitmap.height.toFloat())
    val measurer = TextMeasurer(createFontFamilyResolver(context), density, LayoutDirection.Ltr, 0)
    val drawing = sharedPagePatternDrawing(layout, isDarkPaper, size, density, measurer, androidSharedStringResolver(context))
    CanvasDrawScope().draw(density, LayoutDirection.Ltr, Canvas(bitmap.asImageBitmap()), size) { drawing.draw(this) }
}

private val SharedPagePatternSpacing.label: Int
    get() = when (this) {
        SharedPagePatternSpacing.NARROW -> R.string.page_layout_small
        SharedPagePatternSpacing.MEDIUM -> R.string.page_layout_medium
        SharedPagePatternSpacing.WIDE -> R.string.page_layout_large
    }

/** Lines that fill a page are shown enlarged, tables and planners as a whole. */
private val SharedPagePattern.previewZoom: Float
    get() = when (this) {
        SharedPagePattern.BLANK, SharedPagePattern.CORNELL, SharedPagePattern.VOCABULARY, SharedPagePattern.VOCABULARY_EXAMPLES,
        SharedPagePattern.VERB_TABLE, SharedPagePattern.DAY_PLAN, SharedPagePattern.WEEK_PLAN -> 1f
        else -> 2.4f
    }

/** Choose the lines of the page in view. It changes at once, behind the panel. */
@Composable
internal fun PageLayoutPopover(
    isOpen: Boolean,
    anchor: Rect,
    layout: SharedPagePatternSpec,
    paper: SharedPagePaper?,
    onChange: (SharedPagePatternSpec) -> Unit,
    onAllPages: () -> Unit,
    onDismiss: () -> Unit,
) {
    PagePanelPopover(isOpen, stringResource(R.string.page_layout), maxWidth = 560, anchor, onDismiss) { isSmall ->
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
            PanelHeading(stringResource(R.string.page_layout))
            ChoiceBar(SharedPagePatternSpacing.entries, layout.spacing, { it.label }) { onChange(layout.copy(spacing = it)) }
            Spacer(Modifier.height(14.dp))
            TileGrid(SharedPagePattern.entries, columns = if (isSmall) 3 else 5) { pattern, modifier ->
                PreviewTile(
                    readerString("page_template_${pattern.id}", pattern.displayName), pattern == layout.pattern, modifier, aspect = 0.84f,
                    { onChange(layout.copy(pattern = pattern)) },
                ) { LayoutSample(SharedPagePatternSpec(pattern, layout.spacing), paper, pattern.previewZoom) }
            }
            WideButton(stringResource(R.string.page_layout_all), Modifier.padding(top = 14.dp), onAllPages)
        }
    }
}

/** With [zoom] above 1 only the top left part shows, so that lines do not merge into grey. */
@Composable
private fun LayoutSample(layout: SharedPagePatternSpec, paper: SharedPagePaper?, zoom: Float) {
    Spacer(
        Modifier.fillMaxSize().clipToBounds().pagePaper(paper)
            .layout { measurable, constraints ->
                val width = (constraints.maxWidth * zoom).roundToInt()
                val page = measurable.measure(Constraints.fixed(width, (width / 0.84f).roundToInt()))
                layout(constraints.maxWidth, constraints.maxHeight) { page.place(0, 0) }
            }
            .sharedPagePattern(layout, isDarkPaper = paper?.color?.isDark == true)
    )
}
