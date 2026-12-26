package com.aryan.reader

import android.app.Activity
import android.content.ActivityNotFoundException
import android.net.Uri
import android.view.View
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.LibraryBooks
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Tag
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDrawerState
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.util.UnstableApi
import androidx.navigation.NavHostController
import coil.request.ImageRequest
import com.aryan.reader.data.RecentFileItem
import com.aryan.reader.library.BookActions
import com.aryan.reader.library.BookOpeningLayer
import com.aryan.reader.library.CardGrowth
import com.aryan.reader.library.ChoosingBar
import com.aryan.reader.library.ChoosingTray
import com.aryan.reader.library.isSettingsPlace
import com.aryan.reader.library.librarySectionLabel
import com.aryan.reader.library.LibraryHome
import com.aryan.reader.library.LibraryHomeActions
import com.aryan.reader.library.LibraryHomeState
import com.aryan.reader.library.LibraryIcons
import com.aryan.reader.library.LibraryLayout
import com.aryan.reader.library.LibraryPill
import com.aryan.reader.library.LibraryPopover
import com.aryan.reader.library.LibrarySearch
import com.aryan.reader.library.LibraryShell
import com.aryan.reader.library.LibraryTopBar
import com.aryan.reader.library.PopoverRow
import com.aryan.reader.library.rememberBookOpening
import com.aryan.reader.library.rememberOpenPages
import com.aryan.reader.library.rememberRecentBooks
import com.aryan.reader.data.AppDatabase
import com.aryan.reader.data.AudiobookImporter
import com.aryan.reader.audiobook.AudiobookController
import com.aryan.reader.audiobook.BookTtsAudiobookController
import com.aryan.reader.audiobook.ListenOverlayHost
import com.aryan.reader.shared.ui.readerString
import com.aryan.reader.shared.AnnotationExportFormat
import com.aryan.reader.shared.CloudFolderSyncSelection
import com.aryan.reader.shared.search.SharedGlobalSearchBookResult
import com.aryan.reader.shared.ui.AppIcon
import com.aryan.reader.shared.ui.MobileUnifiedLibraryDrawerAppearance
import com.aryan.reader.shared.ui.rememberReaderMotionPolicy
import com.aryan.reader.shared.ui.MobileUnifiedLibraryDrawerCapabilities
import com.aryan.reader.shared.ui.MobileUnifiedLibraryDrawerDestination
import com.aryan.reader.shared.ui.mobileUnifiedLibraryDrawerModel
import com.aryan.reader.shared.ui.SharedAnnotationExportFormatDialog
import com.aryan.reader.shared.ui.sharedAnnotationExportFormatOptions
import com.aryan.reader.shared.ui.activeFilterCount
import com.aryan.reader.shared.ui.matchesMobileUnifiedLibraryFilter
import com.aryan.reader.shared.ui.mobileUnifiedContinueReadingBook
import com.aryan.reader.shared.withPinnedFirst
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import timber.log.Timber

internal typealias UnifiedLibrarySection = com.aryan.reader.shared.ui.MobileUnifiedLibrarySection
internal typealias UnifiedLibraryFilter = com.aryan.reader.shared.ui.MobileUnifiedLibraryFilter

/** Home imports accept both reader books and audiobook files; audio lands in Listen. */
private val UNIFIED_IMPORT_MIME_TYPES: Array<String> =
    MainViewModel.SUPPORTED_MIME_TYPES + arrayOf("audio/*")

@androidx.annotation.OptIn(UnstableApi::class)
internal fun shouldAutoStartTtsAudiobook(
    requestedBookId: String?,
    playback: com.aryan.reader.tts.TtsPlaybackManager.TtsState
): Boolean = requestedBookId == null ||
    playback.playbackSource != "AUDIOBOOK_TTS" ||
    playback.bookId != requestedBookId

/** Android-only successor experiment for the separate Home and Library destinations. */
@androidx.annotation.OptIn(UnstableApi::class)
@OptIn(
    ExperimentalMaterial3Api::class,
    ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
fun UnifiedLibraryScreen(
    viewModel: MainViewModel,
    navController: NavHostController,
    widthSizeClass: WindowWidthSizeClass,
    /**
     * The app-scoped controller, when there is one. Passing it in keeps a single poller for the
     * process and ensures leaving the library does not drop the session the reader is using.
     * Null falls back to a screen-scoped controller for previews and tests.
     */
    audiobookController: AudiobookController? = null,
    /** The app-wide Listen TTS controller, so a session started from a sheet stays observable. */
    listenTtsController: BookTtsAudiobookController? = null,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val accountDrawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val audiobookImporter = remember(context) { AudiobookImporter(context.applicationContext) }
    val importedAudiobooks by remember(context) { AppDatabase.getDatabase(context).audiobookDao().observeAll() }
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val bookTtsProgress by remember(context) { AppDatabase.getDatabase(context).bookTtsListeningProgressDao().observeAll() }
        .collectAsStateWithLifecycle(initialValue = emptyList())
    // Only build a fallback when no host supplied one; the host's controller must be the only
    // extra MediaController the library opens, or two pollers disagree for half a second after
    // every command.
    val screenAudiobookController = remember(context, audiobookController) {
        audiobookController ?: AudiobookController(context)
    }
    val globalAudiobookController = screenAudiobookController
    val importedPlayback by globalAudiobookController.state.collectAsStateWithLifecycle()
    val ttsPlayback by viewModel.ttsController.ttsState.collectAsStateWithLifecycle()
    // Publisher narration outlives the player sheet by design (ListenOverlayHost
    // is process-wide), so the mini player observes it directly: collapsing the
    // sheet must leave a way back, exactly like the TTS service state above.
    val listenOverlayHost = remember(context) { ListenOverlayHost.get(context.applicationContext) }
    val overlayPlayback by listenOverlayHost.playback.collectAsStateWithLifecycle()
    val overlayBook by listenOverlayHost.book.collectAsStateWithLifecycle()
    val overlayChapter by listenOverlayHost.chapterIndex.collectAsStateWithLifecycle()
    val overlayProgress by listenOverlayHost.progress.collectAsStateWithLifecycle()
    LaunchedEffect(importedAudiobooks.isNotEmpty()) {
        if (importedAudiobooks.isNotEmpty()) globalAudiobookController.connectSession()
    }
    // Only release what this screen created. The app-scoped controller outlives the route.
    DisposableEffect(screenAudiobookController) {
        onDispose {
            if (audiobookController == null) screenAudiobookController.release()
        }
    }
    val activeListeningItemId = when {
        ttsPlayback.playbackSource == "AUDIOBOOK_TTS" ->
            ttsPlayback.bookId?.let { "tts-$it" }

        importedPlayback.bookId != null ->
            importedPlayback.bookId

        else -> null
    }
    var selectedShelfId by rememberSaveable { mutableStateOf<String?>(null) }
    var selectedTagId by rememberSaveable { mutableStateOf<String?>(null) }
    var filter by rememberSaveable { mutableStateOf(UnifiedLibraryFilter.ALL) }
    var query by rememberSaveable { mutableStateOf("") }
    // Filtering + sorting is O(n log n) on Main; debounce keystrokes so each
    // character doesn't pay a full pass. The field itself stays instant —
    // only the list lags up to 300ms behind fast typing.
    var debouncedQuery by rememberSaveable { mutableStateOf("") }
    LaunchedEffect(query) {
        delay(300)
        debouncedQuery = query
    }
    // Content-index search follows the same debounce; the engine publishes
    // matching book ids into uiState for the union in visibleBooks.
    LaunchedEffect(debouncedQuery, uiState.libraryState.searchInsideFiles) {
        viewModel.searchLibraryContent(debouncedQuery)
    }
    // Choosing starts from a visible button as well as from holding a book, so it can begin empty.
    var choosing by rememberSaveable { mutableStateOf(false) }
    var pendingRemoval by remember { mutableStateOf<List<RecentFileItem>>(emptyList()) }
    var showAdvancedFilters by rememberSaveable { mutableStateOf(false) }
    var showThemeSheet by rememberSaveable { mutableStateOf(false) }
    var showSignOutConfirmation by rememberSaveable { mutableStateOf(false) }
    var showAboutDialog by rememberSaveable { mutableStateOf(false) }
    var showPermanentDeleteConfirmation by rememberSaveable { mutableStateOf(false) }
    var showSelectedBookInfo by rememberSaveable { mutableStateOf(false) }
    var selectedBookForInfo by remember { mutableStateOf<RecentFileItem?>(null) }
    var pendingSaveOriginalItem by remember { mutableStateOf<RecentFileItem?>(null) }
    var pendingAnnotationExportText by remember { mutableStateOf<String?>(null) }
    var showAnnotationExportFormatDialogFor by remember { mutableStateOf<RecentFileItem?>(null) }
    var showAudiobookAddSheet by rememberSaveable { mutableStateOf(false) }
    var audiobookPlayerItem by remember { mutableStateOf<AudiobookUiItem?>(null) }
    // Shelf CRUD moved here from the retired Library screen: rename, delete, add books,
    // and remove-from-shelf are driven off the ViewModel's shelf dialogs so both the
    // section and its dialogs share one source of truth.
    var shelfIdPendingRename by remember { mutableStateOf<String?>(null) }
    var shelfIdPendingDelete by remember { mutableStateOf<String?>(null) }
    var showRemoveSelectedFromShelfConfirmation by remember { mutableStateOf(false) }
    var shelfIdAddingBooks by remember { mutableStateOf<String?>(null) }
    var showCloseAllTabsDialog by remember { mutableStateOf(false) }
    // The top-bar tab switcher replaces the Home tabs row and covers both readers, which that
    // row never did. Keyed on the two projected lists so closing or switching a tab re-reads them.
    val openTabs = remember(
        uiState.textOpenTabs,
        uiState.openTabs,
        uiState.tabState,
        uiState.usePdfFileNameAsDisplayName,
    ) {
        // Disabling multi-tab reading parks each reader on one tab; the button would then
        // advertise a single "tab" and open an empty panel, so it follows the toggle.
        if (uiState.isTabsEnabled) uiState.homeOpenTabs() else emptyList()
    }
    val canUseCloudFolderSync = uiState.canUseCloudFolderSync()
    val canPullToSync = com.aryan.reader.shared.ui.canPullToSyncLibrary(
        cloudSyncEnabled = uiState.isSyncEnabled,
        foldersWithLocalSyncEnabled = uiState.syncedFolders.map { it.localSyncEnabled },
    )
    var cloudFolderSelection by remember(uiState.currentUser?.uid) {
        mutableStateOf(viewModel.cloudFolderSyncSelection())
    }

    LaunchedEffect(uiState.currentUser?.uid) {
        cloudFolderSelection = viewModel.cloudFolderSyncSelection()
    }
    LaunchedEffect(Unit) {
        CloudFolderSyncEvents.stateChanged.collect {
            cloudFolderSelection = viewModel.cloudFolderSyncSelection()
        }
    }

    // Drive consent is requested by the ViewModel but the intent must be launched by
    // whichever host screen is mounted, so this observer follows Home into Library Beta.
    val drivePermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            viewModel.onDrivePermissionResult(result.data)
        } else {
            Timber.w("Google Sign In for Drive failed with result code: ${result.resultCode}")
            viewModel.onDrivePermissionFlowCancelled()
        }
    }
    LaunchedEffect(uiState.isRequestingDrivePermission) {
        if (uiState.isRequestingDrivePermission) {
            drivePermissionLauncher.launch(viewModel.getDriveSignInIntent(context))
        }
    }

    val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        uri?.let(viewModel::addSyncedFolder)
    }

    fun importAudiobooks(uris: List<Uri> = emptyList(), folder: Uri? = null) {
        if (uris.isEmpty() && folder == null) return
        scope.launch {
            val results = runCatching {
                if (folder != null) {
                    audiobookImporter.importFolder(
                        treeUri = folder,
                        roleConvention = com.aryan.reader.shared.SharedAudiobookTagRoleConvention.STANDARD,
                    )
                } else {
                    audiobookImporter.importAll(
                        uris = uris,
                        roleConvention = com.aryan.reader.shared.SharedAudiobookTagRoleConvention.STANDARD,
                    )
                }
            }.getOrElse { listOf(Result.failure(it)) }
            val imported = results.count { it.isSuccess }
            val failures = results.count { it.isFailure }
            when {
                imported > 0 && failures > 0 -> viewModel.showBanner(
                    context.resources.getQuantityString(
                        R.plurals.listen_audiobooks_imported_partial,
                        imported,
                        imported,
                        failures,
                    )
                )
                imported > 0 -> viewModel.showBanner(
                    context.resources.getQuantityString(
                        R.plurals.listen_audiobooks_imported,
                        imported,
                        imported,
                    )
                )
                results.isEmpty() -> viewModel.showBanner(
                    context.getString(R.string.audiobooks_no_files_found)
                )
                else -> {
                    val error = results.firstNotNullOfOrNull { it.exceptionOrNull() }
                    val duplicateOnly = results.all { result ->
                        result.exceptionOrNull()?.message
                            ?.contains("already in Listen", ignoreCase = true) == true
                    }
                    viewModel.showBanner(
                        message = error?.message?.takeIf(String::isNotBlank)
                            ?: context.getString(R.string.audiobooks_import_failed),
                        isError = !duplicateOnly,
                    )
                }
            }
        }
    }

    val audiobookMultiplePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        importAudiobooks(uris)
    }
    val audiobookFolderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        uri?.let { importAudiobooks(folder = it) }
    }
    val homeImportPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        val audioUris = uris.filter { isAudiobookImportUri(context, it) }
        val readerUris = uris.filterNot { it in audioUris }
        if (audioUris.isNotEmpty()) importAudiobooks(audioUris)
        if (readerUris.isNotEmpty()) viewModel.onFilesSelected(readerUris)
    }
    val saveOriginalLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { destination ->
        val item = pendingSaveOriginalItem
        pendingSaveOriginalItem = null
        if (destination != null && item?.uriString != null) {
            viewModel.saveOriginalFile(item.uriString.toUri(), destination)
        }
    }
    val saveMarkdownAnnotationsLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument(AnnotationExportFormat.MARKDOWN.mimeType)
    ) { destination ->
        val contents = pendingAnnotationExportText
        pendingAnnotationExportText = null
        if (destination != null && contents != null) viewModel.saveAnnotationExport(contents, destination)
    }
    val saveTextAnnotationsLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument(AnnotationExportFormat.TEXT.mimeType)
    ) { destination ->
        val contents = pendingAnnotationExportText
        pendingAnnotationExportText = null
        if (destination != null && contents != null) viewModel.saveAnnotationExport(contents, destination)
    }
    val saveJsonAnnotationsLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument(AnnotationExportFormat.JSON.mimeType)
    ) { destination ->
        val contents = pendingAnnotationExportText
        pendingAnnotationExportText = null
        if (destination != null && contents != null) viewModel.saveAnnotationExport(contents, destination)
    }
    val saveCsvAnnotationsLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument(AnnotationExportFormat.CSV.mimeType)
    ) { destination ->
        val contents = pendingAnnotationExportText
        pendingAnnotationExportText = null
        if (destination != null && contents != null) viewModel.saveAnnotationExport(contents, destination)
    }

    fun launchDocumentPicker(onUnavailable: () -> Unit = {}, launch: () -> Unit) {
        try {
            launch()
        } catch (_: ActivityNotFoundException) {
            onUnavailable()
            viewModel.showBanner(context.getString(R.string.document_picker_unavailable), isError = true)
        }
    }

    fun exportAnnotations(item: RecentFileItem, format: AnnotationExportFormat) {
        viewModel.prepareAnnotationExport(item, format) { prepared ->
            pendingAnnotationExportText = prepared.contents
            when (format) {
                AnnotationExportFormat.MARKDOWN -> launchDocumentPicker(
                    onUnavailable = { pendingAnnotationExportText = null }
                ) { saveMarkdownAnnotationsLauncher.launch(prepared.fileName) }
                AnnotationExportFormat.TEXT -> launchDocumentPicker(
                    onUnavailable = { pendingAnnotationExportText = null }
                ) { saveTextAnnotationsLauncher.launch(prepared.fileName) }
                AnnotationExportFormat.JSON -> launchDocumentPicker(
                    onUnavailable = { pendingAnnotationExportText = null }
                ) { saveJsonAnnotationsLauncher.launch(prepared.fileName) }
                AnnotationExportFormat.CSV -> launchDocumentPicker(
                    onUnavailable = { pendingAnnotationExportText = null }
                ) { saveCsvAnnotationsLauncher.launch(prepared.fileName) }
            }
        }
    }

    fun shareOriginal(item: RecentFileItem) {
        val sourceUri = item.uriString?.toUri() ?: return
        if (!item.canExportOriginalFile()) return
        scope.launch {
            viewModel.shareOriginalFile(
                activityContext = context,
                sourceUri = sourceUri,
                fileType = item.type,
                filename = item.suggestedOriginalFileName()
            )
        }
    }
    val visibleBooks = remember(
        uiState.rawLibraryFiles,
        uiState.libraryFilters,
        uiState.sortOrder,
        uiState.pinnedLibraryBookIds,
        filter,
        debouncedQuery,
        uiState.libraryState.searchInsideFiles,
        uiState.libraryState.contentSearchResults,
    ) {
        // One projection cache for the whole pass: filtering, the section filter and the sort all
        // map the same books, so the cache builds each SharedBookItem once instead of 3-4 times.
        val projectionCache = projectionCacheFor(uiState.rawLibraryFiles)
        filterUnifiedLibraryBooks(
            applyLibraryFilters(uiState.rawLibraryFiles, uiState.libraryFilters, projectionCache),
            filter,
            debouncedQuery,
            uiState.libraryState.searchInsideFiles,
            uiState.libraryState.contentSearchResults,
            uiState.sortOrder,
            uiState.pinnedLibraryBookIds,
            projectionCache,
        )
    }
    val section = UnifiedLibrarySection.fromPersisted(uiState.unifiedLibrarySection)
    // Leaving Tags keeps the section list, not a stale tag detail, as the landing view.
    LaunchedEffect(section) {
        if (section != UnifiedLibrarySection.TAGS) selectedTagId = null
    }
    // Keyed on the list identity: recomputes exactly when the library changes
    // (including position writes, which replace the item), but skips the O(n)
    // scan on unrelated recompositions (scroll, drawer, keystrokes).
    // Uses the unfiltered collection so an active filter never hides resume.
    val continueReading = remember(uiState.rawLibraryFiles) {
        findContinueReadingBook(uiState.rawLibraryFiles)
    }
    val advancedFilterCount = uiState.libraryFilters.activeFilterCount()
    val selectedItems = uiState.contextualActionItems
    val isChoosing = choosing || selectedItems.isNotEmpty()
    fun finishChoosing() {
        choosing = false
        viewModel.clearContextualAction()
    }
    // Selection actions are shelf-scoped while a shelf is open in the Shelves section: delete
    // removes from that shelf instead of deleting the book.
    val isViewingShelf = section == UnifiedLibrarySection.SHELVES && selectedShelfId != null

    fun navigateShelfUp() {
        val parentId = selectedShelfId?.let { id -> uiState.shelves.find { it.id == id } }?.parentShelfId
        selectedShelfId = parentId
    }

    val inTagDetail = section == UnifiedLibrarySection.TAGS && selectedTagId != null
    val navigateBack = {
        if (inTagDetail) selectedTagId = null else navigateShelfUp()
    }

    val focusManager = LocalFocusManager.current
    // Keyboard visibility as state: back dismisses the IME first (keeping
    // the query + results) so there is a way to hide the keyboard without
    // leaving search. Reads the IME inset directly so no shared-API change
    // is needed; dialogs still win because they register back later (LIFO).
    val isKeyboardOpen = WindowInsets.isImeVisible
    // Listen and Catalogs open from Settings and go back there. A link or notification that opens
    // them directly goes back to home instead.
    fun leaveSettingsPlace() {
        val handle = navController.currentBackStackEntry?.savedStateHandle
        val fromSettings = handle?.remove<Boolean>(OPENED_FROM_SETTINGS) == true
        viewModel.setUnifiedLibrarySection(UnifiedLibrarySection.HOME.persistedValue)
        if (fromSettings) {
            handle[RETURNING_TO_SETTINGS] = true
            navController.navigateIfReady(com.aryan.reader.shared.ui.SharedMobileAppDestination.SETTINGS)
        }
    }
    BackHandler(enabled = isSettingsPlace(section)) { leaveSettingsPlace() }

    // System back unwinds library layers innermost-first: selection, then an
    // open keyboard, then an active HOME search (query + results), then shelf
    // navigation. Search must clear before shelf-up so a filtered shelf view
    // doesn't pop away with the query still applied underneath.
    val backAction = nextLibraryBackAction(
        hasSelection = isChoosing,
        isKeyboardOpen = isKeyboardOpen,
        isSearchActive = section == UnifiedLibrarySection.HOME && query.isNotBlank(),
        inShelf = selectedShelfId != null || inTagDetail,
    )
    BackHandler(enabled = backAction != LibraryBackAction.NONE) {
        when (nextLibraryBackAction(
            hasSelection = isChoosing,
            isKeyboardOpen = isKeyboardOpen,
            isSearchActive = section == UnifiedLibrarySection.HOME && query.isNotBlank(),
            inShelf = selectedShelfId != null || inTagDetail,
        )) {
            LibraryBackAction.CLEAR_SELECTION -> finishChoosing()
            LibraryBackAction.HIDE_KEYBOARD -> focusManager.clearFocus()
            LibraryBackAction.CLEAR_SEARCH -> {
                query = ""
                focusManager.clearFocus()
            }
            LibraryBackAction.SHELF_UP -> navigateBack()
            LibraryBackAction.NONE -> Unit
        }
    }

    // Material drawers are leading by default. Mirroring only the outer drawer
    // makes this account surface open from the right while the app content stays LTR.
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        ModalNavigationDrawer(
            drawerState = accountDrawerState,
            drawerContent = {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    val accountContext = LocalContext.current
                    AppDrawerContent(
                        uiState = uiState,
                        onSignInClick = {
                            accountContext.findActivity()?.let(viewModel::signIn)
                                ?: viewModel.showBanner("Unable to start sign in on this screen.", isError = true)
                            scope.launch { accountDrawerState.close() }
                        },
                        onSignOutClick = { showSignOutConfirmation = true },
                        onSyncToggle = viewModel::setSyncEnabled,
                        onUpgradeClick = {
                            scope.launch { accountDrawerState.close() }
                            navController.navigateIfReady(com.aryan.reader.shared.ui.SharedMobileAppDestination.PRO)
                        },
                        onSyncUpsellClick = {
                            scope.launch { accountDrawerState.close() }
                            navController.navigateIfReady(com.aryan.reader.shared.ui.SharedMobileAppDestination.PRO)
                        },
                        onFontsClick = {
                            scope.launch { accountDrawerState.close() }
                            navController.navigateIfReady(com.aryan.reader.shared.ui.SharedMobileAppDestination.FONTS)
                        },
                        onAiSettingsClick = {
                            scope.launch { accountDrawerState.close() }
                            navController.navigateIfReady(com.aryan.reader.shared.ui.SharedMobileAppDestination.AI_SETTINGS)
                        },
                        onSettingsClick = {
                            scope.launch { accountDrawerState.close() }
                            navController.navigateIfReady(com.aryan.reader.shared.ui.SharedMobileAppDestination.SETTINGS)
                        },
                        navController = navController,
                        onFolderSyncSettingsClick = {
                            scope.launch {
                                accountDrawerState.close()
                                navController.navigateIfReady(com.aryan.reader.shared.ui.SharedMobileAppDestination.FOLDER_SYNC_SETTINGS)
                            }
                        },
                        onAboutClick = {
                            scope.launch { accountDrawerState.close() }
                            showAboutDialog = true
                        },
                        showFonts = false,
                        showAiSettings = false,
                        showSupportProject = true
                    )
                }
            }
        ) {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
    val opening = rememberBookOpening()
    val growth = remember { CardGrowth() }
    val openPages by rememberOpenPages(continueReading)
    val recentBooks = rememberRecentBooks(uiState.rawLibraryFiles, continueReading)
    val animations = rememberReaderMotionPolicy()

    fun importFiles() {
        launchDocumentPicker {
            homeImportPicker.launch(if (uiState.useStrictFileFilter) UNIFIED_IMPORT_MIME_TYPES else arrayOf("*/*"))
        }
    }

    fun addFolder() {
        launchDocumentPicker { folderPicker.launch(null) }
    }

    fun openBook(item: RecentFileItem, continued: Boolean = false) {
        when {
            // The first tap while choosing starts the selection; later taps toggle it.
            isChoosing && selectedItems.isEmpty() -> viewModel.onRecentItemLongPress(item)
            isChoosing -> viewModel.onRecentFileClicked(item)
            else -> {
                if (item.isAvailable) opening.start(item.bookId, continued)
                viewModel.onRecentFileClicked(item)
            }
        }
    }

    fun chooseFrom(item: RecentFileItem) {
        choosing = true
        viewModel.onRecentItemLongPress(item)
    }

    val bookActions = BookActions(
        pin = { items ->
            items.forEach(viewModel::onRecentItemLongPress)
            viewModel.togglePinForContextualItems(isHome = false)
            finishChoosing()
        },
        shelf = { items -> viewModel.openAddSelectedToShelf(items.map { it.bookId }.toSet()) },
        tag = { items -> viewModel.openTagSelection(items.map { it.bookId }.toSet()) },
        info = { item ->
            selectedBookForInfo = item
            showSelectedBookInfo = true
        },
        save = { item ->
            pendingSaveOriginalItem = item
            launchDocumentPicker(onUnavailable = { pendingSaveOriginalItem = null }) {
                saveOriginalLauncher.launch(item.suggestedOriginalFileName())
            }
        },
        share = { item -> shareOriginal(item) },
        exportNotes = { item -> showAnnotationExportFormatDialogFor = item },
        // Inside a shelf this takes the books off the shelf; everywhere else it deletes them.
        remove = { items ->
            pendingRemoval = items
            if (isViewingShelf) showRemoveSelectedFromShelfConfirmation = true else showPermanentDeleteConfirmation = true
        },
        choose = ::chooseFrom,
    )
    val addMenu: @Composable (Boolean, () -> Unit) -> Unit = { expanded, onDismiss ->
        LibraryPopover(expanded, onDismiss, width = 230.dp) {
            PopoverRow(stringResource(R.string.library_choose_files), { onDismiss(); importFiles() }, icon = LibraryIcons.File)
            PopoverRow(stringResource(R.string.fab_add_folder), { onDismiss(); addFolder() }, icon = LibraryIcons.Folders)
        }
    }

                val activeTtsBook = ttsPlayback.bookId
                    ?.takeIf { ttsPlayback.playbackSource == "AUDIOBOOK_TTS" }
                    ?.let { id -> uiState.rawLibraryFiles.firstOrNull { it.bookId == id } }
                val activeImported = importedPlayback.bookId
                    ?.let { id -> importedAudiobooks.firstOrNull { it.audiobook.bookId == id } }
                // Narration continues with no TTS service session, so it gets
                // the first slot: the other branches are necessarily idle then.
                val activeOverlayBook = overlayBook
                    ?.takeIf { overlayPlayback.hasBook }
                    ?.let { listenBook ->
                        uiState.rawLibraryFiles.firstOrNull { it.bookId == listenBook.bookId }
                            ?.toTtsAudiobookUiItem(
                                overlayProgress?.takeIf { it.bookId == listenBook.bookId }
                                    ?: bookTtsProgress.firstOrNull { it.bookId == listenBook.bookId }
                            )
                            ?.copy(
                                chapter = "Narration · Chapter ${(overlayChapter.takeIf { it >= 0 } ?: 0) + 1}",
                                narrator = listenBook.mediaOverlay.narrator ?: "Publisher narration",
                            )
                    }
                val miniPlayer: (@Composable () -> Unit)? = when {
                    activeOverlayBook != null -> {
                        val player: @Composable () -> Unit = {
                            AudiobookMiniPlayer(
                                item = activeOverlayBook,
                                isPlaying = overlayPlayback.isPlaying,
                                progress = activeOverlayBook.progress,
                                onTogglePlay = { listenOverlayHost.toggle() },
                                onExpand = {
                                    audiobookPlayerItem = activeOverlayBook
                                },
                                onStop = { listenOverlayHost.stop() }
                            )
                        }
                        player
                    }
                    activeTtsBook != null -> {
                        val item = activeTtsBook.toTtsAudiobookUiItem(bookTtsProgress.firstOrNull { it.bookId == activeTtsBook.bookId })
                            .copy(chapter = ttsPlayback.chapterTitle ?: "Listening with TTS")
                        val player: @Composable () -> Unit = {
                            AudiobookMiniPlayer(
                                item = item,
                                isPlaying = ttsPlayback.isPlaying,
                                progress = item.progress,
                                onTogglePlay = {
                                    if (
                                        ttsPlayback.isPlaying ||
                                        ttsPlayback.isLoading
                                    ) {
                                        viewModel.ttsController.pause()
                                    } else {
                                        viewModel.ttsController.resume()
                                    }
                                },
                                onExpand = {
                                    audiobookPlayerItem = item
                                },
                                onStop = viewModel.ttsController::stop
                            )
                        }
                        player
                    }
                    activeImported != null -> {
                        val item = activeImported.toUiItem()
                        val liveProgress = if (importedPlayback.durationMs > 0L) {
                            importedPlayback.positionMs.toFloat() /
                                    importedPlayback.durationMs.toFloat()
                        } else {
                            item.progress
                        }
                        val player: @Composable () -> Unit = {
                            AudiobookMiniPlayer(
                                item = item,
                                isPlaying = importedPlayback.isPlaying,
                                progress = liveProgress,
                                onTogglePlay = {
                                    globalAudiobookController.togglePlay(
                                        onBeforePlay = {
                                            viewModel.ttsController.stop()
                                            listenOverlayHost.stop()
                                        }
                                    )
                                },
                                onExpand = {
                                    audiobookPlayerItem = item
                                },
                                onStop = globalAudiobookController::stop
                            )
                        }
                        player
                    }
                    else -> null
                }

    Box(Modifier.fillMaxSize()) {
        LibraryShell(
            section = section,
            onSection = { destination ->
                selectedShelfId = null
                selectedTagId = null
                finishChoosing()
                viewModel.setUnifiedLibrarySection(destination.persistedValue)
            },
            onSettings = { navController.navigateIfReady(com.aryan.reader.shared.ui.SharedMobileAppDestination.SETTINGS) },
            addMenu = addMenu,
            player = miniPlayer,
            selectionTray = if (isChoosing) {
                { layout -> ChoosingTray(selectedItems.toList(), isViewingShelf, layout, bookActions) }
            } else {
                null
            },
            canRefresh = canPullToSync,
            isRefreshing = uiState.isRefreshing,
            onRefresh = viewModel::refreshLibrary,
            topBar = { layout ->
                if (isChoosing) {
                    ChoosingBar(
                        count = selectedItems.size,
                        onDone = ::finishChoosing,
                        onSelectAll = {
                            val shown = when {
                                isViewingShelf -> uiState.shelves.find { it.id == selectedShelfId }?.directBooks.orEmpty()
                                inTagDetail -> uiState.rawLibraryFiles.filter { book -> book.tags.any { it.id == selectedTagId } }
                                else -> visibleBooks
                            }
                            if (shown.size == uiState.rawLibraryFiles.size) {
                                viewModel.selectAllLibraryFiles()
                            } else {
                                shown.forEach(viewModel::onRecentItemLongPress)
                            }
                        },
                        modifier = Modifier.statusBarsPadding().padding(
                            start = 12.dp,
                            end = if (layout == LibraryLayout.COMPACT) 12.dp else 24.dp,
                            top = if (layout == LibraryLayout.COMPACT) 8.dp else 12.dp,
                        ),
                    )
                } else {
                    val shelfOrTag = selectedShelfId?.let { id -> uiState.shelves.find { it.id == id }?.name }
                        ?: selectedTagId?.takeIf { inTagDetail }?.let { id -> uiState.allTags.find { it.id == id }?.name }
                    LibraryTopBar(
                        layout = layout,
                        title = shelfOrTag ?: stringResource(librarySectionLabel(section)),
                        onBack = when {
                            shelfOrTag != null -> navigateBack
                            isSettingsPlace(section) -> ::leaveSettingsPlace
                            else -> null
                        },
                        search = if (section == UnifiedLibrarySection.HOME) {
                            LibrarySearch(query, { query = it }, uiState.libraryState.searchInsideFiles, viewModel::setSearchInsideFiles)
                        } else {
                            null
                        },
                    ) {
                        when {
                            section == UnifiedLibrarySection.HOME -> {
                                OpenTabsButton(
                                    uiState = uiState,
                                    openTabs = openTabs,
                                    onTabSelected = viewModel::switchTab,
                                    onTabClosed = viewModel::closeTabFromLibrary,
                                    onTabOrderCommitted = viewModel::reorderTabs,
                                    onCloseAllTabs = if (openTabs.size > 1) {
                                        { showCloseAllTabsDialog = true }
                                    } else {
                                        null
                                    },
                                )
                                if (layout != LibraryLayout.COMPACT) {
                                    var adding by remember { mutableStateOf(false) }
                                    Box {
                                        LibraryPill(
                                            stringResource(R.string.fab_add_books),
                                            { adding = true },
                                            Modifier.testTag("UnifiedLibraryImport"),
                                            icon = LibraryIcons.Add,
                                            primary = true,
                                        )
                                        addMenu(adding) { adding = false }
                                    }
                                }
                            }
                            shelfOrTag != null -> LibraryPill(stringResource(R.string.action_select), { choosing = true })
                            section == UnifiedLibrarySection.SHELVES && shelfIdAddingBooks == null -> LibraryPill(
                                stringResource(R.string.fab_new_shelf),
                                viewModel::showCreateShelfDialog,
                                Modifier.testTag("UnifiedLibraryNewShelf"),
                                icon = LibraryIcons.Add,
                            )
                            section == UnifiedLibrarySection.AUDIOBOOKS -> LibraryPill(
                                stringResource(R.string.listen_add),
                                { showAudiobookAddSheet = true },
                                Modifier.testTag("UnifiedLibraryAddAudiobook"),
                                icon = LibraryIcons.Add,
                            )
                        }
                        IconButton(
                            onClick = { scope.launch { accountDrawerState.open() } },
                            modifier = Modifier.testTag("UnifiedLibraryProfile"),
                        ) { UnifiedProfileAvatar(uiState) }
                    }
                }
            },
        ) { displayedSection, layout, floating ->
            when (displayedSection) {
                UnifiedLibrarySection.HOME -> LibraryHome(
                    state = LibraryHomeState(
                        visible = visibleBooks,
                        libraryIsEmpty = uiState.rawLibraryFiles.isEmpty(),
                        isLoading = uiState.isLoading,
                        continued = continueReading,
                        openPages = openPages,
                        recent = recentBooks,
                        filter = filter,
                        sort = uiState.sortOrder,
                        filterCount = advancedFilterCount,
                        asList = uiState.unifiedLibraryListView,
                        query = debouncedQuery,
                        insideBooks = uiState.libraryState.searchInsideFiles,
                        found = uiState.libraryState.contentSearchResults,
                        pinned = uiState.pinnedLibraryBookIds,
                        downloading = uiState.downloadingBookIds,
                        chosen = selectedItems.mapTo(mutableSetOf()) { it.bookId },
                        choosing = isChoosing,
                        useFileName = uiState.usePdfFileNameAsDisplayName,
                        winter = uiState.appWinterThemeEnabled,
                        stillWinter = animations.reduceMotion,
                    ),
                    actions = LibraryHomeActions(
                        onFilter = { filter = it },
                        onSort = viewModel::setSortOrder,
                        onMoreFilters = { showAdvancedFilters = true },
                        onAsList = viewModel::setUnifiedLibraryListView,
                        onChoose = { choosing = true },
                        onClear = {
                            filter = UnifiedLibraryFilter.ALL
                            query = ""
                            viewModel.updateLibraryFilters(LibraryFilters())
                        },
                        onChooseFiles = ::importFiles,
                        onAddFolder = ::addFolder,
                        onBook = { openBook(it) },
                        onContinue = { openBook(it, continued = true) },
                        onHold = ::chooseFrom,
                        onHit = { item, hit ->
                            if (item.isAvailable) opening.start(item.bookId)
                            viewModel.openLibrarySearchHit(item, hit, debouncedQuery)
                        },
                        book = bookActions,
                    ),
                    layout = layout,
                    floating = floating,
                    opening = opening,
                )
                UnifiedLibrarySection.AUDIOBOOKS -> AudiobooksLibrarySection(
                    modifier = Modifier.padding(floating),
                    audiobooks = importedAudiobooks,
                    libraryBooks = uiState.rawLibraryFiles,
                    ttsProgress = bookTtsProgress,
                    playback = importedPlayback,
                    ttsPlayback = com.aryan.reader.shared.SharedBookTtsListenState(
                        connected = ttsPlayback.playbackSource == "AUDIOBOOK_TTS",
                        bookId = ttsPlayback.bookId,
                        isPlaying = ttsPlayback.isPlaying,
                        isLoading = ttsPlayback.isLoading,
                    ),
                    activeItemId = activeListeningItemId,
                    onAudiobookClick = { item ->
                        val shouldStart = item.isTts &&
                                shouldAutoStartTtsAudiobook(item.sourceBook?.bookId, ttsPlayback)

                        if (shouldStart) {
                            viewModel.ttsController.connect()
                        }

                        audiobookPlayerItem =
                            if (item.isTts && !shouldStart) item.copy(autoStart = false)
                            else item
                    },
                    onListenWithTtsClick = { book ->
                        // Card tap only opens the player. Playback starts from
                        // a play button (row or sheet), never from opening.
                        audiobookPlayerItem = book
                            .toTtsAudiobookUiItem(
                                bookTtsProgress.firstOrNull { it.bookId == book.bookId }
                            )
                            .copy(autoStart = false)
                    },
                    onPlayTtsClick = { book ->
                        viewModel.ttsController.connect()
                        audiobookPlayerItem = book
                            .toTtsAudiobookUiItem(
                                bookTtsProgress.firstOrNull { it.bookId == book.bookId }
                            )
                            .copy(autoStart = true)
                    },
                    onPlayAudiobookClick = { item ->
                        audiobookPlayerItem = item.copy(autoStart = true)
                    },
                    onAddAudiobookClick = {
                        showAudiobookAddSheet = true
                    }
                )
                UnifiedLibrarySection.SHELVES -> {
                    val shelfBeingAddedTo = shelfIdAddingBooks?.let { id -> uiState.shelves.find { it.id == id } }
                    if (shelfBeingAddedTo != null) {
                        UnifiedAddBooksSection(
                            modifier = Modifier.padding(floating),
                            shelf = shelfBeingAddedTo,
                            availableBooks = remember(
                                uiState.rawLibraryFiles,
                                uiState.shelves,
                                shelfBeingAddedTo.id,
                                uiState.addBooksSource,
                            ) {
                                androidBooksAvailableForShelfAddition(
                                    allLibraryBooks = uiState.rawLibraryFiles,
                                    shelves = uiState.shelves,
                                    shelfId = shelfBeingAddedTo.id,
                                    source = uiState.addBooksSource,
                                )
                            },
                            selectedBookIds = uiState.booksSelectedForAdding,
                            addBooksSource = uiState.addBooksSource,
                            sortOrder = uiState.sortOrder,
                            downloadingBookIds = uiState.downloadingBookIds,
                            usePdfFileNameAsDisplayName = uiState.usePdfFileNameAsDisplayName,
                            onSortOrderChange = viewModel::setSortOrder,
                            onSourceChange = viewModel::setAddBooksSource,
                            onBookClick = { viewModel.toggleBookSelectionForAdding(it.bookId) },
                            onAddSelectedBooks = { viewModel.addBooksToShelf(shelfBeingAddedTo.id) },
                            onBack = { shelfIdAddingBooks = null }
                        )
                    } else {
                        UnifiedShelvesSection(
                            modifier = Modifier.padding(floating),
                            shelves = uiState.shelves,
                            selectedShelfId = selectedShelfId,
                            selectedBookIds = uiState.contextualActionItems.mapTo(mutableSetOf()) { it.bookId },
                            downloadingBookIds = uiState.downloadingBookIds,
                            usePdfFileNameAsDisplayName = uiState.usePdfFileNameAsDisplayName,
                            widthSizeClass = widthSizeClass,
                            sortOrder = uiState.sortOrder,
                            useListView = uiState.unifiedShelfListView,
                            onListViewChange = viewModel::setUnifiedShelfListView,
                            onShelfSelected = {
                                growth.startFrom(it.id)
                                selectedShelfId = it.id
                            },
                            onBreadcrumbNavigate = { shelfId -> selectedShelfId = shelfId },
                            onSortOrderChange = viewModel::setSortOrder,
                            onRenameShelf = { shelfId -> shelfIdPendingRename = shelfId },
                            onDeleteShelf = { shelfId -> shelfIdPendingDelete = shelfId },
                            onAddBooks = { shelfId -> shelfIdAddingBooks = shelfId },
                            onBookClick = { openBook(it) },
                            onBookLongClick = ::chooseFrom,
                            choosing = isChoosing,
                            pinnedBookIds = uiState.pinnedLibraryBookIds,
                            layout = layout,
                            floating = floating,
                            growth = growth,
                            opening = opening,
                            bookActions = bookActions,
                            )
                    }
                }
                UnifiedLibrarySection.TAGS -> UnifiedTagsSection(
                    modifier = Modifier.padding(floating),
                    tags = uiState.allTags,
                    books = uiState.rawLibraryFiles,
                    selectedTagId = selectedTagId,
                    selectedBookIds = uiState.contextualActionItems.mapTo(mutableSetOf()) { it.bookId },
                    downloadingBookIds = uiState.downloadingBookIds,
                    usePdfFileNameAsDisplayName = uiState.usePdfFileNameAsDisplayName,
                    useListView = uiState.unifiedShelfListView,
                    widthSizeClass = widthSizeClass,
                    sortOrder = uiState.sortOrder,
                    onTagSelected = { selectedTagId = it },
                    onListViewChange = viewModel::setUnifiedShelfListView,
                    onSortOrderChange = viewModel::setSortOrder,
                    onBookClick = { openBook(it) },
                    onBookLongClick = ::chooseFrom,
                    choosing = isChoosing,
                    pinnedBookIds = uiState.pinnedLibraryBookIds,
                    opening = opening,
                    bookActions = bookActions,
                )
                UnifiedLibrarySection.FOLDERS -> UnifiedFoldersSection(
                    modifier = Modifier.padding(floating),
                    folders = uiState.syncedFolders,
                    allRecentFiles = uiState.rawLibraryFiles,
                    isLoading = uiState.isLoading,
                    onAddFolder = { launchDocumentPicker { folderPicker.launch(null) } },
                    onScan = viewModel::scanSyncedFolder,
                    onSyncMetadata = viewModel::syncFolderMetadata,
                    onToggleLocalSync = viewModel::setFolderLocalSyncEnabled,
                    onEditFolderFilters = viewModel::updateFolderFilters,
                    onRemove = viewModel::removeSyncedFolder,
                    cloudFolderSelection = cloudFolderSelection.takeIf { canUseCloudFolderSync },
                    cloudSyncEnabled = uiState.isSyncEnabled,
                    isProUser = canUseCloudFolderSync,
                    onCloudFolderSettings = if (canUseCloudFolderSync) {
                        {
                            navController.navigateIfReady(com.aryan.reader.shared.ui.SharedMobileAppDestination.FOLDER_SYNC_SETTINGS)
                        }
                    } else null,
                    onIncomingCloudFolder = if (canUseCloudFolderSync) {
                        { rootId -> viewModel.showIncomingCloudFolderPrompt(rootId) }
                    } else null,
                )
                UnifiedLibrarySection.CATALOGS -> if (!BuildConfig.IS_OFFLINE) {
                    Box(modifier = Modifier.fillMaxSize().padding(floating)) {
                        OpdsTab(
                            localLibraryFiles = uiState.rawLibraryFiles,
                            onBookDownloaded = { uri: Uri, title: String ->
                                viewModel.showBanner(context.getString(R.string.banner_downloaded, title))
                                viewModel.onFileSelected(uri, isFromRecent = false)
                            },
                            onReadBook = viewModel::onRecentFileClicked,
                            onStreamBook = { entry, catalog ->
                                viewModel.streamOpdsBook(entry.id, entry.title, entry.pseUrlTemplate!!, entry.pseCount!!, catalog?.id)
                            },
                            onDeleteCatalogStreams = viewModel::deleteStreamedBooksForCatalog,
                            onShowBanner = viewModel::showBanner,
                            syncedFolders = uiState.syncedFolders
                        )
                    }
                }
            }
        }
        BookOpeningLayer(opening, uiState.rawLibraryFiles, openPages.pages, uiState.isLoading)
    }
            }
        }
    }

    if (showAudiobookAddSheet) {
        AudiobookAddSheet(
            onChooseFiles = {
                showAudiobookAddSheet = false
                launchDocumentPicker {
                    audiobookMultiplePicker.launch(
                        arrayOf(
                            "audio/*",
                            "application/octet-stream"
                        )
                    )
                }
            },
            onChooseFolder = {
                showAudiobookAddSheet = false
                launchDocumentPicker { audiobookFolderPicker.launch(null) }
            },
            onDismiss = {
                showAudiobookAddSheet = false
            }
        )
    }
    audiobookPlayerItem?.let { item ->
        AudiobookPlayerSheet(
            item = item,
            onBeforePlay = {
                when (
                    com.aryan.reader.shared.sharedListeningHandoff(
                        com.aryan.reader.shared.SharedListeningTarget.IMPORTED_AUDIOBOOK,
                    )
                ) {
                    // An imported audiobook wins over generated listening of
                    // either kind: TTS synthesis and publisher narration both
                    // stop, so two real-audio sources never play at once.
                    com.aryan.reader.shared.SharedListeningHandoff.STOP_TTS -> {
                        viewModel.ttsController.stop()
                        listenOverlayHost.stop()
                    }
                    com.aryan.reader.shared.SharedListeningHandoff.STOP_AUDIOBOOK -> Unit
                }
            },
            onDismiss = { audiobookPlayerItem = null },
            getAuthToken = viewModel::getAuthToken,
            listenTtsController = listenTtsController,
        )
    }
    if (showAdvancedFilters) {
        LibraryFilterSheet(
            filters = uiState.libraryFilters,
            allTags = uiState.allTags,
            syncedFolders = uiState.syncedFolders,
            onApply = { filters ->
                filter = filters.readStatus.toUnifiedLibraryFilter()
                viewModel.updateLibraryFilters(filters)
            },
            onDismiss = { showAdvancedFilters = false }
        )
    }
    if (showThemeSheet) {
        AppThemeBottomSheet(
            uiState = uiState,
            onThemeModeChanged = viewModel::setAppThemeMode,
            onContrastOptionChanged = viewModel::setAppContrastOption,
            onTextDimFactorLightChanged = viewModel::setAppTextDimFactorLight,
            onTextDimFactorDarkChanged = viewModel::setAppTextDimFactorDark,
            onSeedColorChanged = viewModel::setAppSeedColor,
            onCustomThemeAdded = viewModel::addCustomAppTheme,
            onCustomThemeDeleted = viewModel::deleteCustomAppTheme,
            onWinterThemeChanged = viewModel::setAppWinterThemeEnabled,
            onDismiss = { showThemeSheet = false }
        )
    }
    if (showSignOutConfirmation) {
        SignOutConfirmationDialog(
            onConfirm = {
                showSignOutConfirmation = false
                viewModel.signOut()
            },
            onDismiss = { showSignOutConfirmation = false }
        )
    }
    if (showAboutDialog) {
        AboutDialog(onDismiss = { showAboutDialog = false })
    }
    if (showPermanentDeleteConfirmation) {
        DeleteConfirmationDialog(
            count = pendingRemoval.size,
            onConfirm = {
                pendingRemoval.forEach(viewModel::onRecentItemLongPress)
                viewModel.deleteContextualItemsPermanently()
                choosing = false
                showPermanentDeleteConfirmation = false
            },
            onDismiss = { showPermanentDeleteConfirmation = false },
            isPermanentDelete = true,
            containsFolderItems = pendingRemoval.any { it.sourceFolderUri != null }
        )
    }
    shelfIdPendingRename?.let { shelfId ->
        val shelf = uiState.shelves.find { it.id == shelfId }
        if (shelf != null) {
            ShelfRenameDialog(
                initialName = shelf.name,
                onConfirm = { newName ->
                    viewModel.renameShelf(shelfId, newName)
                    shelfIdPendingRename = null
                },
                onDismiss = { shelfIdPendingRename = null }
            )
        }
    }
    shelfIdPendingDelete?.let { shelfId ->
        ShelfDeleteDialog(
            shelfName = uiState.shelves.find { it.id == shelfId }?.name ?: "",
            onConfirm = {
                viewModel.deleteShelf(shelfId)
                shelfIdPendingDelete = null
                if (selectedShelfId == shelfId) selectedShelfId = null
            },
            onDismiss = { shelfIdPendingDelete = null }
        )
    }
    if (showCloseAllTabsDialog) {
        LibraryCloseAllTabsDialog(
            onConfirm = {
                viewModel.closeAllTabs(kind = null)
                showCloseAllTabsDialog = false
            },
            onDismiss = { showCloseAllTabsDialog = false }
        )
    }
    if (showRemoveSelectedFromShelfConfirmation) {
        val shelf = selectedShelfId?.let { id -> uiState.shelves.find { it.id == id } }
        ShelfRemoveSelectedDialog(
            count = pendingRemoval.size,
            shelfName = shelf?.name ?: "",
            onConfirm = {
                // The view model removes from the shelf it has open, and this screen keeps its own.
                shelf?.let { viewModel.navigateToShelf(it.id) }
                pendingRemoval.forEach(viewModel::onRecentItemLongPress)
                viewModel.removeContextualItemsFromShelf()
                choosing = false
                showRemoveSelectedFromShelfConfirmation = false
            },
            onDismiss = { showRemoveSelectedFromShelfConfirmation = false }
        )
    }
    showAnnotationExportFormatDialogFor?.let { item ->
        SharedAnnotationExportFormatDialog(
            title = stringResource(R.string.dialog_export_annotations_title),
            cancelLabel = stringResource(R.string.action_cancel),
            options = sharedAnnotationExportFormatOptions(
                markdownLabel = stringResource(R.string.export_annotations_markdown),
                markdownDescription = stringResource(R.string.export_annotations_markdown_description),
                textLabel = stringResource(R.string.export_annotations_text),
                textDescription = stringResource(R.string.export_annotations_text_description),
                jsonLabel = stringResource(R.string.export_annotations_json),
                jsonDescription = stringResource(R.string.export_annotations_json_description),
                csvLabel = stringResource(R.string.export_annotations_csv),
                csvDescription = stringResource(R.string.export_annotations_csv_description)
            ),
            onDismiss = { showAnnotationExportFormatDialogFor = null },
            onExport = { format ->
                showAnnotationExportFormatDialogFor = null
                exportAnnotations(item, format)
            }
        )
    }
    HydratedFileInfoDialog(
        item = selectedBookForInfo,
        isVisible = showSelectedBookInfo,
        uiState = uiState,
        viewModel = viewModel,
        onDismiss = {
            showSelectedBookInfo = false
            selectedBookForInfo = null
        },
        onOpenTags = { bookId -> viewModel.openTagSelection(setOf(bookId)) }
    )
    if (uiState.showCreateShelfDialog) {
        UnifiedCreateShelfDialog(viewModel::createShelf, viewModel::dismissCreateShelfDialog)
    }
    CustomTopBanner(bannerMessage = uiState.bannerMessage)
}

internal val UnifiedLibraryFilter.labelRes: Int
    get() = when (this) {
        UnifiedLibraryFilter.ALL -> R.string.unified_library_all
        UnifiedLibraryFilter.READING -> R.string.unified_library_reading
        UnifiedLibraryFilter.FINISHED -> R.string.unified_library_finished
        UnifiedLibraryFilter.UNREAD -> R.string.unified_library_unread
    }

internal fun ReadStatusFilter.toUnifiedLibraryFilter(): UnifiedLibraryFilter = when (this) {
    ReadStatusFilter.ALL -> UnifiedLibraryFilter.ALL
    ReadStatusFilter.UNREAD -> UnifiedLibraryFilter.UNREAD
    ReadStatusFilter.IN_PROGRESS -> UnifiedLibraryFilter.READING
    ReadStatusFilter.COMPLETED -> UnifiedLibraryFilter.FINISHED
}

internal fun findContinueReadingBook(books: List<RecentFileItem>): RecentFileItem? {
    if (books.isEmpty()) return null
    val mapper = SharedProjectionBookItemCache(maxEntries = books.size)
    val picked = mobileUnifiedContinueReadingBook(mapper.map(books)) ?: return null
    return books.firstOrNull { it.bookId == picked.id }
}

/** Home import routes audio to Listen even when a provider hides the file extension. */
private fun isAudiobookImportUri(context: android.content.Context, uri: Uri): Boolean {
    if (context.contentResolver.getType(uri)?.startsWith("audio/") == true) return true
    val name = runCatching {
        context.contentResolver.query(
            uri,
            arrayOf(android.provider.OpenableColumns.DISPLAY_NAME),
            null,
            null,
            null,
        )?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }
    }.getOrNull() ?: uri.lastPathSegment.orEmpty()
    return AudiobookImporter.isSupportedAudiobookFileName(name)
}

/** Innermost-first system-back priority for the unified library. */
internal enum class LibraryBackAction {
    CLEAR_SELECTION,
    HIDE_KEYBOARD,
    CLEAR_SEARCH,
    SHELF_UP,
    NONE,
}

internal fun nextLibraryBackAction(
    hasSelection: Boolean,
    isSearchActive: Boolean,
    inShelf: Boolean,
    isKeyboardOpen: Boolean = false,
): LibraryBackAction = when {
    hasSelection -> LibraryBackAction.CLEAR_SELECTION
    isKeyboardOpen -> LibraryBackAction.HIDE_KEYBOARD
    isSearchActive -> LibraryBackAction.CLEAR_SEARCH
    inShelf -> LibraryBackAction.SHELF_UP
    else -> LibraryBackAction.NONE
}

internal fun filterUnifiedLibraryBooks(
    books: List<RecentFileItem>,
    filter: UnifiedLibraryFilter,
    query: String,
    searchInsideFiles: Boolean = false,
    contentSearchResults: List<SharedGlobalSearchBookResult> = emptyList(),
    sortOrder: SortOrder = SortOrder.RECENT,
    pinnedBookIds: Set<String> = emptySet(),
    mapper: SharedProjectionBookItemCache = projectionCacheFor(books),
): List<RecentFileItem> {
    if (books.isEmpty()) return emptyList()
    val normalizedQuery = query.trim()
    val byId = books.associateBy { it.bookId }
    val sharedBooks = mapper.map(books)
    val metadataBooks = sharedBooks
        .filter { it.matchesMobileUnifiedLibraryFilter(filter, normalizedQuery) }
        .mapNotNull { byId[it.id] }
    val ordered = if (!searchInsideFiles || normalizedQuery.isBlank() || contentSearchResults.isEmpty()) {
        sortFiles(metadataBooks, sortOrder, mapper, byId)
    } else {
        // Content-only books follow metadata hits but still respect the active
        // status filter (blank query = filter check without text matching).
        // Relevance wins inside this group: best content match first, otherwise a
        // strong hit sits below a book the user merely opened last.
        val metadataIds = metadataBooks.mapTo(HashSet()) { it.bookId }
        val contentScores = contentSearchResults.associate { it.bookId to it.score }
        val contentOnly = sharedBooks
            .filter { it.id !in metadataIds && it.matchesMobileUnifiedLibraryFilter(filter, "") }
            .sortedByDescending { contentScores[it.id] ?: Double.NEGATIVE_INFINITY }
            .mapNotNull { byId[it.id] }
        sortFiles(metadataBooks, sortOrder, mapper, byId) + contentOnly
    }
    // Android benchmark: pinned books lead the home/library list. Applied here
    // because Library Beta re-derives the list from raw books instead of using
    // the projector's already ordered `libraryBooks`.
    return ordered.withPinnedFirst(pinnedBookIds) { it.bookId }
}
