package com.aryan.reader.library

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.aryan.reader.LibraryContentSearchResultRow
import com.aryan.reader.R
import com.aryan.reader.UnifiedLibraryFilter
import com.aryan.reader.data.RecentFileItem
import com.aryan.reader.labelRes
import com.aryan.reader.shared.SortOrder
import com.aryan.reader.shared.search.SharedGlobalSearchBookResult
import com.aryan.reader.shared.search.SharedGlobalSearchHit
import com.aryan.reader.shared.ui.SharedWinterFrosted
import com.aryan.reader.shared.ui.SharedWinterHomeContainer
import com.aryan.reader.shared.ui.sharedWinterCardFrostIntensity
import com.aryan.reader.shared.ui.sharedWinterHeroFrostIntensity
import com.aryan.reader.ui.theme.EpistemeShapes

/** What home shows. [visible] is already filtered, searched and sorted by the screen. */
internal data class LibraryHomeState(
    val visible: List<RecentFileItem>,
    val libraryIsEmpty: Boolean,
    val isLoading: Boolean,
    val continued: RecentFileItem?,
    val openPages: OpenPagesState,
    val recent: RecentBooks,
    val filter: UnifiedLibraryFilter,
    val sort: SortOrder,
    val filterCount: Int,
    val asList: Boolean,
    val query: String,
    val insideBooks: Boolean,
    val found: List<SharedGlobalSearchBookResult>,
    val pinned: Set<String>,
    val downloading: Set<String>,
    val chosen: Set<String>,
    val choosing: Boolean,
    val useFileName: Boolean,
    val winter: Boolean = false,
    val stillWinter: Boolean = false,
)

internal class LibraryHomeActions(
    val onFilter: (UnifiedLibraryFilter) -> Unit,
    val onSort: (SortOrder) -> Unit,
    val onMoreFilters: () -> Unit,
    val onAsList: (Boolean) -> Unit,
    val onChoose: () -> Unit,
    val onClear: () -> Unit,
    val onChooseFiles: () -> Unit,
    val onAddFolder: () -> Unit,
    val onBook: (RecentFileItem) -> Unit,
    val onContinue: (RecentFileItem) -> Unit,
    val onHold: (RecentFileItem) -> Unit,
    val onHit: (RecentFileItem, SharedGlobalSearchHit) -> Unit,
    val book: BookActions,
)

private val LibraryLayout.gutter get() = if (this == LibraryLayout.COMPACT) 16.dp else 8.dp

@Composable
internal fun libraryPadding(layout: LibraryLayout, floating: PaddingValues): PaddingValues = PaddingValues(
    start = layout.gutter,
    end = if (layout == LibraryLayout.COMPACT) 16.dp else 24.dp,
    top = 14.dp,
    bottom = floating.calculateBottomPadding(),
)

internal fun bookGridCells(layout: LibraryLayout, asList: Boolean): GridCells = when {
    asList -> GridCells.Fixed(if (layout == LibraryLayout.WIDE) 2 else 1)
    layout == LibraryLayout.COMPACT -> GridCells.Fixed(3)
    else -> GridCells.Adaptive(142.dp)
}

@Composable
internal fun LibraryHome(
    state: LibraryHomeState,
    actions: LibraryHomeActions,
    layout: LibraryLayout,
    floating: PaddingValues,
    opening: BookOpening?,
    modifier: Modifier = Modifier,
    grid: LazyGridState = rememberLazyGridState(),
) {
    if (state.libraryIsEmpty && !state.isLoading && state.query.isBlank()) {
        EmptyLibrary(actions.onChooseFiles, actions.onAddFolder, modifier.padding(bottom = floating.calculateBottomPadding()))
        return
    }
    SharedWinterHomeContainer(state.winter, modifier.fillMaxSize(), state.stillWinter) {
        if (state.query.isNotBlank()) {
            SearchResults(state, actions, layout, floating, opening)
        } else {
            HomeGrid(state, actions, layout, floating, opening, grid)
        }
    }
}

@Composable
private fun HomeGrid(
    state: LibraryHomeState,
    actions: LibraryHomeActions,
    layout: LibraryLayout,
    floating: PaddingValues,
    opening: BookOpening?,
    grid: LazyGridState,
) {
    val narrow = layout == LibraryLayout.COMPACT
    val direction = LocalLayoutDirection.current
    val padding = libraryPadding(layout, floating)
    LazyVerticalGrid(
        columns = bookGridCells(layout, state.asList),
        state = grid,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = padding.calculateStartPadding(direction),
            end = padding.calculateEndPadding(direction),
            top = 14.dp,
            bottom = padding.calculateBottomPadding(),
        ),
        horizontalArrangement = Arrangement.spacedBy(if (narrow) 14.dp else 24.dp),
        verticalArrangement = Arrangement.spacedBy(if (state.asList) 6.dp else 20.dp),
    ) {
        val showsLead = state.filter == UnifiedLibraryFilter.ALL && state.filterCount == 0 &&
            (state.continued != null || state.recent.books.isNotEmpty())
        if (showsLead) {
            item(key = "lead", span = { GridItemSpan(maxLineSpan) }) {
                HomeLead(
                    state.continued, state.openPages, state.recent, layout, state.useFileName,
                    onOpen = { if (!state.choosing) actions.onBook(it) },
                    onContinue = { if (!state.choosing) actions.onContinue(it) },
                    opening = opening,
                    modifier = Modifier.alpha(if (state.choosing) 0.35f else 1f),
                    continueFrame = { card ->
                        SharedWinterFrosted(sharedWinterHeroFrostIntensity(), seed = 0, shape = EpistemeShapes.panel, forceHeroCorners = true) { card() }
                    },
                )
            }
        }
        item(key = "books", span = { GridItemSpan(maxLineSpan) }) { BooksHeader(state, actions, narrow) }
        if (state.isLoading && state.visible.isEmpty()) {
            items(6, key = { "waiting-$it" }) { WaitingBook() }
        } else if (state.visible.isEmpty()) {
            item(key = "nothing", span = { GridItemSpan(maxLineSpan) }) {
                Column(
                    Modifier.fillMaxWidth().padding(vertical = 34.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Text(stringResource(R.string.unified_library_no_books), style = MaterialTheme.typography.titleLarge, color = libraryColors.ink)
                    LibraryPill(stringResource(R.string.library_show_all_books), actions.onClear)
                }
            }
        }
        itemsIndexed(state.visible, key = { _, item -> item.bookId }) { index, item ->
            SharedWinterFrosted(sharedWinterCardFrostIntensity(), seed = index + 1, shape = BookCoverShape) {
                HomeBook(item, state, actions, opening, asRow = state.asList)
            }
        }
    }
}

@Composable
private fun HomeBook(item: RecentFileItem, state: LibraryHomeState, actions: LibraryHomeActions, opening: BookOpening?, asRow: Boolean) {
    val pinned = item.bookId in state.pinned
    BookTile(
        item = item,
        state = BookTileState(state.choosing, item.bookId in state.chosen, pinned, item.bookId in state.downloading, state.useFileName),
        onClick = { actions.onBook(item) },
        onLongClick = { actions.onHold(item) },
        asRow = asRow,
        opening = opening,
    ) { expanded, onDismiss ->
        BookActionsPopover(item, pinned, inShelf = false, state.useFileName, actions.book, expanded, onDismiss)
    }
}

@Composable
private fun BooksHeader(state: LibraryHomeState, actions: LibraryHomeActions, narrow: Boolean) {
    val title: @Composable (Modifier) -> Unit = {
        Text(
            stringResource(R.string.unified_library_your_books),
            it.semantics { heading() }.testTag("UnifiedLibraryHomeSectionTitle"),
            style = MaterialTheme.typography.titleMedium,
            color = libraryColors.ink,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
    val filters: @Composable (Modifier, Boolean) -> Unit = { space, fill ->
        LibrarySegments(UnifiedLibraryFilter.entries, state.filter, { stringResource(it.labelRes) }, actions.onFilter, space, fill)
    }
    if (narrow) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                title(Modifier.weight(1f))
                ViewControls(state, actions, narrow = true)
            }
            filters(Modifier.fillMaxWidth(), true)
        }
    } else {
        Row(verticalAlignment = Alignment.CenterVertically) {
            title(Modifier.padding(end = 18.dp))
            filters(Modifier, false)
            Spacer(Modifier.weight(1f))
            ViewControls(state, actions, narrow = false)
        }
    }
}

@Composable
private fun ViewControls(state: LibraryHomeState, actions: LibraryHomeActions, narrow: Boolean) {
    var sorting by remember { mutableStateOf(false) }
    if (!state.choosing) {
        QuietButton(stringResource(R.string.action_select), actions.onChoose, leading = LibraryIcons.Select.takeUnless { narrow })
    }
    Box {
        QuietButton(stringResource(state.sort.labelRes), { sorting = true }, Modifier.testTag("UnifiedLibraryHomeSort"), trailing = LibraryIcons.Down)
        LibraryPopover(sorting, { sorting = false }, width = 220.dp) {
            SortOrder.entries.forEach { order ->
                PopoverRow(stringResource(order.labelRes), { sorting = false; actions.onSort(order) }, chosen = order == state.sort)
            }
        }
    }
    Box {
        LibraryIconButton(LibraryIcons.Filter, stringResource(R.string.content_desc_filter), actions.onMoreFilters)
        if (state.filterCount > 0) {
            Text(
                state.filterCount.toString(),
                Modifier.align(Alignment.TopEnd).padding(3.dp).clip(CircleShape).background(libraryColors.accent).widthIn(min = 19.dp).padding(horizontal = 4.dp),
                style = MaterialTheme.typography.labelSmall,
                color = libraryColors.onAccent,
            )
        }
    }
    LibraryIconButton(
        if (state.asList) LibraryIcons.Grid else LibraryIcons.List,
        stringResource(if (state.asList) R.string.unified_library_grid_view else R.string.unified_library_list_view),
        { actions.onAsList(!state.asList) },
        Modifier.testTag("UnifiedLibraryHomeViewToggle"),
    )
}

@Composable
private fun WaitingBook() {
    val fill = libraryColors.fill
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.fillMaxWidth().aspectRatio(BookCoverRatio).clip(BookCoverShape).background(fill))
        Box(Modifier.fillMaxWidth(0.8f).height(12.dp).clip(CircleShape).background(fill))
        Box(Modifier.fillMaxWidth(0.5f).height(10.dp).clip(CircleShape).background(fill))
    }
}

/** Books whose own details match, then the places inside books where the words were found. */
@Composable
private fun SearchResults(
    state: LibraryHomeState,
    actions: LibraryHomeActions,
    layout: LibraryLayout,
    floating: PaddingValues,
    opening: BookOpening?,
) {
    val found = remember(state.found) { state.found.associateBy { it.bookId } }
    val (byName, inside) = remember(state.visible, found, state.query, state.insideBooks) {
        splitSearchResults(state.visible, found.keys.takeIf { state.insideBooks }.orEmpty(), state.query)
    }
    val expanded = remember(state.query) { mutableStateMapOf<String, Boolean>() }
    val narrow = layout == LibraryLayout.COMPACT
    // Covers need more, narrower columns than quotations; both divide the same grid.
    val columns = if (narrow) 3 else 6
    LazyVerticalGrid(
        columns = GridCells.Fixed(columns),
        modifier = Modifier.fillMaxSize(),
        contentPadding = libraryPadding(layout, floating),
        horizontalArrangement = Arrangement.spacedBy(if (narrow) 14.dp else 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        if (byName.isNotEmpty()) {
            item(key = "by-name", span = { GridItemSpan(maxLineSpan) }) { ResultsTitle(R.string.library_results_books) }
            itemsIndexed(byName, key = { _, item -> item.bookId }) { _, item -> HomeBook(item, state, actions, opening, asRow = false) }
        }
        if (inside.isNotEmpty()) {
            item(key = "inside", span = { GridItemSpan(maxLineSpan) }) { ResultsTitle(R.string.library_results_inside) }
            itemsIndexed(
                inside,
                key = { _, item -> "inside-${item.bookId}" },
                span = { _, _ -> GridItemSpan(if (narrow) maxLineSpan else maxLineSpan / 2) },
            ) { _, item ->
                val result = found.getValue(item.bookId)
                LibraryContentSearchResultRow(
                    item = item,
                    result = result,
                    expanded = expanded[item.bookId] == true,
                    onToggleExpanded = { expanded[item.bookId] = expanded[item.bookId] != true },
                    onClick = { actions.onBook(item) },
                    onLongClick = { actions.onHold(item) },
                    onHitClick = { actions.onHit(item, it) },
                    usePdfFileNameAsDisplayName = state.useFileName,
                )
            }
        }
        if (byName.isEmpty() && inside.isEmpty()) {
            item(key = "nothing", span = { GridItemSpan(maxLineSpan) }) {
                Text(
                    stringResource(if (state.insideBooks) R.string.library_content_search_no_results else R.string.unified_library_no_books),
                    Modifier.fillMaxWidth().padding(vertical = 34.dp).testTag("UnifiedLibraryHomeEmpty"),
                    style = MaterialTheme.typography.titleLarge,
                    color = libraryColors.ink,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
            }
        }
    }
}

/** A book can be in both lists: found by its name, and by what is written inside it. */
internal fun splitSearchResults(
    visible: List<RecentFileItem>,
    foundInside: Set<String>,
    query: String,
): Pair<List<RecentFileItem>, List<RecentFileItem>> {
    val words = query.trim()
    val inside = visible.filter { it.bookId in foundInside }
    val byName = visible.filter { item ->
        item.bookId !in foundInside ||
            listOfNotNull(item.customName, item.title, item.displayName, item.author).any { it.contains(words, ignoreCase = true) }
    }
    return byName to inside
}

@Composable
private fun ResultsTitle(text: Int) {
    Text(stringResource(text), Modifier.padding(top = 4.dp).semantics { heading() }, style = MaterialTheme.typography.titleMedium, color = libraryColors.ink)
}
