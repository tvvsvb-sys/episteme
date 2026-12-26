package com.aryan.reader

import android.view.View
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.aryan.reader.data.RecentFileItem
import com.aryan.reader.library.BookActions
import com.aryan.reader.library.BookActionsPopover
import com.aryan.reader.library.BookOpening
import com.aryan.reader.library.BookTile
import com.aryan.reader.library.BookTileState
import com.aryan.reader.library.CardGrowth
import com.aryan.reader.library.GrowingCard
import com.aryan.reader.library.LibraryLayout
import com.aryan.reader.library.ShelfGrid
import com.aryan.reader.shared.CloudFolderSyncSelection
import com.aryan.reader.shared.SortOrder
import com.aryan.reader.shared.search.SharedGlobalSearchBookResult
import com.aryan.reader.shared.search.SharedGlobalSearchHit
import com.aryan.reader.shared.ui.AppIcon
import kotlin.math.roundToInt

/**
 * Section-level composables for Library Beta.
 *
 * Split out of [UnifiedLibraryScreen] so the screen owns destination wiring while these
 * own their own layout. Every shared collaborator is injected, so the Android
 * implementation stays the benchmark for iOS parity.
 */

@Composable
internal fun unifiedShelfCountLabel(shelf: Shelf): String {
    val isFolder = shelf.type == ShelfType.FOLDER
    val folderCount = pluralStringResource(R.plurals.folder_count, shelf.childShelfCount, shelf.childShelfCount)
    val directCount = pluralStringResource(R.plurals.book_count, shelf.directBookCount, shelf.directBookCount)
    return when {
        isFolder && shelf.childShelfCount > 0 && shelf.directBookCount > 0 -> "$folderCount · $directCount"
        isFolder && shelf.childShelfCount > 0 -> folderCount
        isFolder -> directCount
        else -> pluralStringResource(R.plurals.book_count, shelf.bookCount, shelf.bookCount)
    }
}

@Composable
internal fun UnifiedFoldersSection(
    modifier: Modifier,
    folders: List<SyncedFolder>,
    allRecentFiles: List<RecentFileItem>,
    isLoading: Boolean,
    onAddFolder: () -> Unit,
    onScan: () -> Unit,
    onSyncMetadata: () -> Unit,
    onToggleLocalSync: (SyncedFolder, Boolean, Boolean) -> Unit,
    onEditFolderFilters: (SyncedFolder, Set<FileType>) -> Unit,
    onRemove: (SyncedFolder) -> Unit,
    cloudFolderSelection: CloudFolderSyncSelection? = null,
    cloudSyncEnabled: Boolean = false,
    isProUser: Boolean = false,
    onCloudFolderSettings: (() -> Unit)? = null,
    onIncomingCloudFolder: ((String) -> Unit)? = null,
) {
    Box(modifier = modifier.fillMaxSize()) {
        FolderSyncScreen(
            syncedFolders = folders,
            allRecentFiles = allRecentFiles,
            onAddFolderClick = onAddFolder,
            onRemoveFolderClick = onRemove,
            onFolderLocalSyncChange = onToggleLocalSync,
            onEditFolderFiltersClick = onEditFolderFilters,
            onScanNowClick = onScan,
            onSyncMetadataClick = onSyncMetadata,
            isLoading = isLoading,
            cloudFolderSelection = cloudFolderSelection,
            cloudSyncEnabled = cloudSyncEnabled,
            isProUser = isProUser,
            onCloudFolderSettingsClick = onCloudFolderSettings,
            onIncomingCloudFolderClick = onIncomingCloudFolder,
        )
    }
}

@Composable
internal fun UnifiedCreateShelfDialog(onConfirm: (String) -> Unit, onDismiss: () -> Unit) {
    com.aryan.reader.shared.ui.SharedAndroidUnifiedCreateShelfDialog(
        title = stringResource(R.string.create_new_shelf),
        nameLabel = stringResource(R.string.shelf_name_hint),
        createLabel = stringResource(R.string.action_create),
        cancelLabel = stringResource(R.string.action_cancel),
        onConfirm = onConfirm,
        onDismiss = onDismiss,
    )
}

/** Books kept open in tabs. Nothing is drawn while there are none. */
@Composable
internal fun OpenTabsButton(
    uiState: ReaderScreenState,
    openTabs: List<com.aryan.reader.shared.ui.SharedOpenTab>,
    onTabSelected: (bookId: String) -> Unit,
    onTabClosed: (bookId: String) -> Unit,
    onTabOrderCommitted: ((kind: com.aryan.reader.shared.ReaderTabKind, orderedBookIds: List<String>) -> Unit)?,
    onCloseAllTabs: (() -> Unit)?,
) {
    if (openTabs.isNotEmpty()) {
        val context = LocalContext.current
        val booksById = remember(uiState.textOpenTabs, uiState.openTabs) {
            (uiState.textOpenTabs + uiState.openTabs).associateBy { it.bookId }
        }
        com.aryan.reader.shared.ui.SharedTabsMenuButton(
            tabs = openTabs,
            label = stringResource(R.string.home_tabs_title),
            openTabsDescription = stringResource(R.string.content_desc_open_tabs),
            closeTabDescription = stringResource(R.string.close_tab),
            dragToReorderDescription = stringResource(R.string.content_desc_drag_to_reorder),
            openCountLabel = stringResource(R.string.home_tabs_open_count, openTabs.size),
            epubLabel = stringResource(R.string.home_tabs_epub),
            pdfLabel = stringResource(R.string.home_tabs_pdf),
            chapterLabel = { number -> context.getString(R.string.home_tabs_chapter, number) },
            pageLabel = { number -> context.getString(R.string.home_tabs_page, number) },
            percentLabel = { percent -> context.getString(R.string.home_tabs_percent, percent) },
            closeAllLabel = onCloseAllTabs?.let { stringResource(R.string.home_tabs_close_all) },
            onCloseAllTabs = onCloseAllTabs,
            onTabSelected = { tab -> onTabSelected(tab.bookId) },
            onTabClosed = { tab -> onTabClosed(tab.bookId) },
            onTabOrderCommitted = onTabOrderCommitted,
            cover = { tab, coverModifier ->
                val item = booksById[tab.bookId]
                if (item != null) {
                    ThemedBookCover(
                        item = item,
                        modifier = coverModifier,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                    )
                } else {
                    Box(coverModifier.background(MaterialTheme.colorScheme.surfaceVariant))
                }
            },
            modifier = Modifier.padding(end = 2.dp),
        )
    }
}

@Composable
internal fun UnifiedProfileAvatar(uiState: ReaderScreenState) {
    val user = uiState.currentUser
    when {
        BuildConfig.FLAVOR != "pro" -> AppIcon(
            contentDescription = stringResource(R.string.content_desc_app_icon),
            size = 32.dp,
            shape = CircleShape,
        )
        user != null -> AndroidAccountAvatar(
            user = user,
            modifier = Modifier.size(32.dp),
            contentDescription = stringResource(R.string.content_desc_profile_picture),
        )
        else -> Icon(
            Icons.Outlined.AccountCircle,
            contentDescription = stringResource(R.string.content_desc_profile),
            modifier = Modifier.size(32.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
internal fun UnifiedShelvesSection(
    modifier: Modifier,
    shelves: List<Shelf>,
    selectedShelfId: String?,
    selectedBookIds: Set<String>,
    downloadingBookIds: Set<String>,
    usePdfFileNameAsDisplayName: Boolean,
    widthSizeClass: WindowWidthSizeClass,
    sortOrder: SortOrder,
    useListView: Boolean,
    onListViewChange: (Boolean) -> Unit,
    onShelfSelected: (Shelf) -> Unit,
    onBreadcrumbNavigate: (String?) -> Unit,
    onSortOrderChange: (SortOrder) -> Unit,
    onRenameShelf: (String) -> Unit,
    onDeleteShelf: (String) -> Unit,
    onAddBooks: (String) -> Unit,
    onBookClick: (RecentFileItem) -> Unit,
    onBookLongClick: (RecentFileItem) -> Unit,
    choosing: Boolean,
    pinnedBookIds: Set<String>,
    layout: LibraryLayout,
    floating: PaddingValues,
    growth: CardGrowth,
    opening: BookOpening,
    bookActions: BookActions,
) {
    val selectedShelf = shelves.find { it.id == selectedShelfId }
    // Generated tag shelves belong to the Tags destination, not the shelf tree.
    val visibleShelves = remember(shelves) { shelves.filter { it.type != ShelfType.TAG && it.parentShelfId == null } }
    val childShelves = remember(shelves, selectedShelf) {
        selectedShelf?.childShelfIds?.mapNotNull { childId -> shelves.find { it.id == childId } } ?: emptyList()
    }
    val breadcrumbEntries = remember(shelves, selectedShelfId) {
        com.aryan.reader.shared.ui.genericShelfBreadcrumbPath(
            currentShelfId = selectedShelfId,
            lookup = { id -> shelves.find { it.id == id } },
            idOf = { it.id },
            nameOf = { it.name },
            parentIdOf = { it.parentShelfId },
        )
    }
    // While a shelf shrinks back into its card it still shows its books.
    val lastShelf = remember { mutableStateOf(selectedShelf) }
    if (selectedShelf != null) lastShelf.value = selectedShelf
    val shownShelf = selectedShelf ?: lastShelf.value
    GrowingCard(
        isOpen = selectedShelf != null,
        growth = growth,
        modifier = modifier,
        closed = { ShelfGrid(visibleShelves, { unifiedShelfCountLabel(it) }, layout, floating, growth, onShelfSelected) },
        opened = {
                com.aryan.reader.shared.ui.SharedAndroidUnifiedShelves(
                    visibleShelves = emptyList(),
                    selectedShelf = shownShelf,
                    selectedBooks = shownShelf?.directBooks.orEmpty(),
                    noShelvesLabel = stringResource(R.string.unified_library_no_shelves),
                    shelfKey = { it.id },
                    shelfName = { it.name },
                    shelfBookCountLabel = { unifiedShelfCountLabel(it) },
                    bookKey = { it.bookId },
                    onShelfSelected = onShelfSelected,
                    widthClass = when (widthSizeClass) {
                        WindowWidthSizeClass.Compact -> com.aryan.reader.shared.ui.SharedAndroidHomeWidthClass.COMPACT
                        WindowWidthSizeClass.Medium -> com.aryan.reader.shared.ui.SharedAndroidHomeWidthClass.MEDIUM
                        else -> com.aryan.reader.shared.ui.SharedAndroidHomeWidthClass.EXPANDED
                    },
                    modifier = Modifier.padding(floating),
                    childShelves = childShelves,
                    onChildShelfSelected = onShelfSelected,
                    selectedShelfActions = { shelf ->
                        UnifiedShelfActionsMenu(
                            canMutate = shelf.type == ShelfType.MANUAL &&
                                com.aryan.reader.shared.SharedLibraryEditor.canMutateShelf(shelf.id),
                            onAddBooks = { onAddBooks(shelf.id) },
                            onRename = { onRenameShelf(shelf.id) },
                            onDelete = { onDeleteShelf(shelf.id) },
                        )
                    },
                    foldersSectionLabel = stringResource(R.string.section_folders),
                    filesSectionLabel = stringResource(R.string.section_files),
                    emptyShelfLabel = stringResource(R.string.shelf_empty),
                    breadcrumbContent = {
                        if (shownShelf != null) {
                            com.aryan.reader.shared.ui.SharedMobileShelfBreadcrumb(
                                entries = breadcrumbEntries,
                                onNavigate = { entry -> onBreadcrumbNavigate(entry.id) },
                                homeContentDescription = stringResource(R.string.tab_shelves),
                                modifier = Modifier.padding(horizontal = 20.dp).padding(top = 12.dp),
                            )
                        }
                    },
                    bookCard = { item ->
                        SectionBook(item, item.bookId in selectedBookIds, choosing, item.bookId in pinnedBookIds, item.bookId in downloadingBookIds, usePdfFileNameAsDisplayName, inShelf = true, asRow = false, opening, bookActions, onBookClick, onBookLongClick)
                    },
                    bookListItem = { item ->
                        SectionBook(item, item.bookId in selectedBookIds, choosing, item.bookId in pinnedBookIds, item.bookId in downloadingBookIds, usePdfFileNameAsDisplayName, inShelf = true, asRow = true, opening, bookActions, onBookClick, onBookLongClick)
                    },
                    useListView = useListView,
                    onListViewChange = onListViewChange,
                    listViewDescription = stringResource(R.string.unified_library_list_view),
                    gridViewDescription = stringResource(R.string.unified_library_grid_view),
                    sortOrder = sortOrder,
                    sortLabels = SortOrder.entries.associateWith { stringResource(it.labelRes) },
                    sortDescription = stringResource(R.string.content_desc_sort),
                    selectedSortDescription = stringResource(R.string.content_desc_selected),
                    onSortOrderChange = onSortOrderChange,
                )
        },
    )
}

@Composable
private fun SectionBook(
    item: RecentFileItem,
    chosen: Boolean,
    choosing: Boolean,
    pinned: Boolean,
    downloading: Boolean,
    useFileName: Boolean,
    inShelf: Boolean,
    asRow: Boolean,
    opening: BookOpening,
    actions: BookActions,
    onClick: (RecentFileItem) -> Unit,
    onLongClick: (RecentFileItem) -> Unit,
) {
    BookTile(
        item = item,
        state = BookTileState(choosing, chosen, pinned, downloading, useFileName),
        onClick = { onClick(item) },
        onLongClick = { onLongClick(item) },
        modifier = Modifier.fillMaxWidth(),
        asRow = asRow,
        opening = opening,
    ) { expanded, onDismiss ->
        BookActionsPopover(item, pinned, inShelf, useFileName, actions, expanded, onDismiss)
    }
}

/**
 * Tags destination for Library Beta.
 *
 * Before this section existed, tags were only reachable from the book info sheet and the
 * filter sheet: the generated `tag_*` shelves were filtered out of every shelf surface and
 * tag chips only rendered on list rows. Reading [tags] directly keeps empty tags visible too.
 */
@Composable
internal fun UnifiedTagsSection(
    modifier: Modifier,
    tags: List<com.aryan.reader.data.TagEntity>,
    books: List<RecentFileItem>,
    selectedTagId: String?,
    selectedBookIds: Set<String>,
    downloadingBookIds: Set<String>,
    usePdfFileNameAsDisplayName: Boolean,
    useListView: Boolean,
    widthSizeClass: WindowWidthSizeClass,
    sortOrder: SortOrder,
    onTagSelected: (String) -> Unit,
    onListViewChange: (Boolean) -> Unit,
    onSortOrderChange: (SortOrder) -> Unit,
    onBookClick: (RecentFileItem) -> Unit,
    onBookLongClick: (RecentFileItem) -> Unit,
    choosing: Boolean,
    pinnedBookIds: Set<String>,
    opening: BookOpening,
    bookActions: BookActions,
) {
    val selectedTag = selectedTagId?.let { id -> tags.find { it.id == id } }
    if (selectedTag == null) {
        com.aryan.reader.shared.ui.SharedAndroidUnifiedTags(
            tags = tags.map { it.toSharedTag() },
            bookCountLabel = { tag ->
                val count = books.count { book -> book.tags.any { it.id == tag.id } }
                pluralStringResource(R.plurals.book_count, count, count)
            },
            noTagsLabel = stringResource(R.string.desktop_no_tags_yet),
            onTagSelected = { tag -> onTagSelected(tag.id) },
            modifier = modifier,
        )
        return
    }

    val tagBooks = remember(books, selectedTag.id, sortOrder) {
        sortFiles(
            files = books.filter { book -> book.tags.any { it.id == selectedTag.id } },
            sortOrder = sortOrder,
        )
    }
    val tagShelf = remember(selectedTag, tagBooks) {
        Shelf(
            id = "tag_${selectedTag.id}",
            name = selectedTag.name,
            type = ShelfType.TAG,
            books = tagBooks,
            directBooks = tagBooks,
        )
    }

    com.aryan.reader.shared.ui.SharedAndroidUnifiedShelves(
        visibleShelves = emptyList(),
        selectedShelf = tagShelf,
        selectedBooks = tagBooks,
        noShelvesLabel = stringResource(R.string.desktop_no_tags_yet),
        shelfKey = { it.id },
        shelfName = { it.name },
        shelfBookCountLabel = { shelf ->
            pluralStringResource(R.plurals.book_count, shelf.bookCount, shelf.bookCount)
        },
        bookKey = { it.bookId },
        onShelfSelected = {},
        widthClass = when (widthSizeClass) {
            WindowWidthSizeClass.Compact -> com.aryan.reader.shared.ui.SharedAndroidHomeWidthClass.COMPACT
            WindowWidthSizeClass.Medium -> com.aryan.reader.shared.ui.SharedAndroidHomeWidthClass.MEDIUM
            else -> com.aryan.reader.shared.ui.SharedAndroidHomeWidthClass.EXPANDED
        },
        modifier = modifier,
        emptyShelfLabel = stringResource(R.string.shelf_empty),
        bookCard = { item ->
            SectionBook(item, item.bookId in selectedBookIds, choosing, item.bookId in pinnedBookIds, item.bookId in downloadingBookIds, usePdfFileNameAsDisplayName, inShelf = false, asRow = false, opening, bookActions, onBookClick, onBookLongClick)
        },
        bookListItem = { item ->
            SectionBook(item, item.bookId in selectedBookIds, choosing, item.bookId in pinnedBookIds, item.bookId in downloadingBookIds, usePdfFileNameAsDisplayName, inShelf = false, asRow = true, opening, bookActions, onBookClick, onBookLongClick)
        },
        useListView = useListView,
        onListViewChange = onListViewChange,
        listViewDescription = stringResource(R.string.unified_library_list_view),
        gridViewDescription = stringResource(R.string.unified_library_grid_view),
        sortOrder = sortOrder,
        sortLabels = SortOrder.entries.associateWith { stringResource(it.labelRes) },
        sortDescription = stringResource(R.string.content_desc_sort),
        selectedSortDescription = stringResource(R.string.content_desc_selected),
        onSortOrderChange = onSortOrderChange,
    )
}

/**
 * Shelf-scoped actions for the shelf currently open in Library Beta.
 *
 * Add books is always offered; rename and delete apply only to manual shelves, since
 * folder-derived shelves are owned by their synced folder.
 */
@Composable
internal fun UnifiedShelfActionsMenu(
    canMutate: Boolean,
    onAddBooks: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        IconButton(
            onClick = { expanded = true },
            modifier = Modifier.testTag("UnifiedShelfActions"),
        ) { Icon(Icons.Default.MoreVert, stringResource(R.string.content_desc_more_options)) }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.fab_add_books)) },
                onClick = { expanded = false; onAddBooks() },
            )
            if (canMutate) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.menu_rename_shelf)) },
                    onClick = { expanded = false; onRename() },
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.menu_delete_shelf)) },
                    onClick = { expanded = false; onDelete() },
                )
            }
        }
    }
}
