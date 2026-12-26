package com.aryan.reader.library

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.aryan.reader.R
import com.aryan.reader.shared.ui.AppIcon
import com.aryan.reader.shared.ui.MobileUnifiedLibrarySection
import com.aryan.reader.ui.theme.EpistemeDesign
import com.aryan.reader.ui.theme.EpistemeMotion
import com.aryan.reader.ui.theme.EpistemeShapes
import com.aryan.reader.ui.theme.EpistemeSizes

/** How much room the library has. Compact windows keep navigation within reach of the thumb. */
internal enum class LibraryLayout { COMPACT, MEDIUM, WIDE }

internal fun libraryLayout(widthDp: Float): LibraryLayout = when {
    widthDp < 600f -> LibraryLayout.COMPACT
    widthDp < 1000f -> LibraryLayout.MEDIUM
    else -> LibraryLayout.WIDE
}

internal data class LibraryDestination(
    val section: MobileUnifiedLibrarySection,
    val icon: ImageVector,
    val label: Int,
)

/** The places a reader of PDFs and exercise books needs. Listen and catalogs open from Settings. */
internal val LibraryDestinations: List<LibraryDestination> = buildList {
    add(LibraryDestination(MobileUnifiedLibrarySection.HOME, LibraryIcons.Home, R.string.unified_library_home))
    add(LibraryDestination(MobileUnifiedLibrarySection.SHELVES, LibraryIcons.Shelves, R.string.tab_shelves))
    add(LibraryDestination(MobileUnifiedLibrarySection.TAGS, LibraryIcons.Tags, R.string.section_tags))
    add(LibraryDestination(MobileUnifiedLibrarySection.FOLDERS, LibraryIcons.Folders, R.string.tab_folders))
}

/** The compact dock has room for these; Tags and Settings are under More. */
private val DockSections = listOf(MobileUnifiedLibrarySection.HOME, MobileUnifiedLibrarySection.SHELVES, MobileUnifiedLibrarySection.FOLDERS)

internal fun librarySectionLabel(section: MobileUnifiedLibrarySection): Int = when (section) {
    MobileUnifiedLibrarySection.AUDIOBOOKS -> R.string.listen_title
    MobileUnifiedLibrarySection.CATALOGS -> R.string.tab_catalogs
    else -> LibraryDestinations.first { it.section == section }.label
}

/** Listen and Catalogs belong to Settings in the navigation. */
internal fun isSettingsPlace(section: MobileUnifiedLibrarySection): Boolean =
    LibraryDestinations.none { it.section == section }

private val DockClearance = 92.dp

/**
 * The library's frame: the desk, navigation, a top bar, the current section and what floats over it.
 *
 * [selectionTray] takes the dock's place while books are being chosen, so two bars never compete.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LibraryShell(
    section: MobileUnifiedLibrarySection,
    onSection: (MobileUnifiedLibrarySection) -> Unit,
    onSettings: () -> Unit,
    addMenu: @Composable (expanded: Boolean, onDismiss: () -> Unit) -> Unit,
    topBar: @Composable (LibraryLayout) -> Unit,
    player: (@Composable () -> Unit)?,
    selectionTray: (@Composable (LibraryLayout) -> Unit)?,
    canRefresh: Boolean,
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable (MobileUnifiedLibrarySection, LibraryLayout, PaddingValues) -> Unit,
) {
    val motion = EpistemeDesign.motion
    CompositionLocalProvider(LocalContentColor provides libraryColors.ink) {
    BoxWithConstraints(modifier.fillMaxSize().libraryDesk()) {
        val layout = libraryLayout(maxWidth.value)
        val compact = layout == LibraryLayout.COMPACT
        val tray = selectionTray != null
        val navigationBar = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        val clearance = navigationBar + (if (compact || tray) DockClearance else 24.dp) + (if (player != null) 76.dp else 0.dp)
        Row(Modifier.fillMaxSize()) {
            if (!compact) LibrarySideBar(section, onSection, onSettings, wide = layout == LibraryLayout.WIDE)
            Column(Modifier.weight(1f).fillMaxHeight()) {
                topBar(layout)
                AnimatedContent(
                    targetState = section,
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    // The next section waits until the last one has left, so their text never mixes.
                    transitionSpec = {
                        (fadeIn(motion.eased(EpistemeMotion.PopoverOpenMillis)) togetherWith fadeOut(motion.eased(80))).using(null)
                    },
                    label = "library-section",
                ) { shown ->
                    val body: @Composable () -> Unit = { content(shown, layout, PaddingValues(bottom = clearance)) }
                    if (canRefresh) {
                        PullToRefreshBox(isRefreshing, onRefresh, Modifier.fillMaxSize().testTag("UnifiedLibraryPullToRefresh")) { body() }
                    } else {
                        body()
                    }
                }
            }
        }
        Column(
            Modifier.align(Alignment.BottomCenter).padding(bottom = navigationBar + 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            player?.invoke()
            if (compact) {
                AnimatedVisibility(
                    !tray,
                    enter = fadeIn(motion.eased(EpistemeMotion.PopoverOpenMillis)),
                    exit = fadeOut(motion.eased(0)),
                ) { LibraryDock(section, onSection, onSettings, addMenu) }
            }
            AnimatedVisibility(
                tray,
                enter = fadeIn(motion.eased(EpistemeMotion.PopoverOpenMillis)) + slideInVertically(motion.eased(EpistemeMotion.PopoverOpenMillis)) { it / 5 },
                exit = fadeOut(motion.eased(0)) + slideOutVertically(motion.eased(0)) { it / 5 },
            ) { selectionTray?.invoke(layout) }
        }
    }
    }
}

@Composable
private fun LibrarySideBar(
    section: MobileUnifiedLibrarySection,
    onSection: (MobileUnifiedLibrarySection) -> Unit,
    onSettings: () -> Unit,
    wide: Boolean,
) {
    val side = if (wide) Modifier.width(208.dp).padding(start = 16.dp, end = 12.dp) else Modifier.width(96.dp).padding(horizontal = 8.dp)
    BoxWithConstraints(Modifier.systemBarsPadding().then(side).fillMaxHeight()) {
        val height = maxHeight
        Column(
            Modifier.verticalScroll(rememberScrollState()).heightIn(min = height).padding(vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Row(
                Modifier.fillMaxWidth().height(EpistemeSizes.button).padding(start = if (wide) 8.dp else 0.dp),
                horizontalArrangement = if (wide) Arrangement.spacedBy(10.dp) else Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AppIcon(contentDescription = stringResource(R.string.content_desc_app_icon), size = 32.dp, shape = EpistemeShapes.page)
                if (wide) {
                    Text(
                        stringResource(R.string.app_name),
                        style = MaterialTheme.typography.titleLarge,
                        color = libraryColors.ink,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            LibraryDestinations.forEach { place ->
                SideBarItem(place.icon, stringResource(place.label), section == place.section, wide, "UnifiedLibraryRail_${place.section.name}") {
                    onSection(place.section)
                }
            }
            Spacer(Modifier.weight(1f))
            SideBarItem(LibraryIcons.Settings, stringResource(R.string.settings), isSettingsPlace(section), wide, "UnifiedLibraryRail_SETTINGS", onSettings)
        }
    }
}

@Composable
private fun SideBarItem(icon: ImageVector, label: String, chosen: Boolean, wide: Boolean, tag: String, onClick: () -> Unit) {
    val colors = libraryColors
    val interaction = remember { MutableInteractionSource() }
    val base = Modifier
        .fillMaxWidth()
        .pressScale(interaction)
        .clip(EpistemeShapes.button)
        .then(if (chosen) Modifier.background(colors.panel).border(1.dp, colors.edge, EpistemeShapes.button) else Modifier)
        .clickable(interaction, null, role = Role.Tab, onClick = onClick)
        .semantics(mergeDescendants = true) { selected = chosen }
        .testTag(tag)
    val tint = if (chosen) colors.accent else colors.ink
    if (wide) {
        Row(
            base.height(EpistemeSizes.button).padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(13.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(icon, null, Modifier.size(EpistemeSizes.icon), tint = tint)
            Text(label, style = MaterialTheme.typography.bodyLarge, color = colors.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    } else {
        Column(
            base.heightIn(min = 58.dp).padding(horizontal = 2.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically),
        ) {
            Icon(icon, null, Modifier.size(EpistemeSizes.icon), tint = tint)
            Text(label, style = MaterialTheme.typography.labelSmall, color = colors.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun LibraryDock(
    section: MobileUnifiedLibrarySection,
    onSection: (MobileUnifiedLibrarySection) -> Unit,
    onSettings: () -> Unit,
    addMenu: @Composable (Boolean, () -> Unit) -> Unit,
) {
    var more by remember { mutableStateOf(false) }
    var adding by remember { mutableStateOf(false) }
    val colors = libraryColors
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            Modifier.weight(1f).libraryPanel(EpistemeShapes.panel, elevation = 10.dp).heightIn(min = EpistemeSizes.tray).padding(horizontal = 8.dp, vertical = 5.dp),
        ) {
            LibraryDestinations.filter { it.section in DockSections }.forEach { place ->
                DockItem(place.icon, stringResource(place.label), section == place.section, Modifier.weight(1f)) { onSection(place.section) }
            }
            Box(Modifier.weight(1f)) {
                val rest = LibraryDestinations.filter { it.section !in DockSections }
                DockItem(LibraryIcons.More, stringResource(R.string.library_more), section !in DockSections, Modifier.fillMaxWidth()) { more = true }
                LibraryPopover(more, { more = false }, width = 220.dp) {
                    rest.forEach { place ->
                        PopoverRow(stringResource(place.label), { more = false; onSection(place.section) }, icon = place.icon)
                    }
                    PopoverRow(stringResource(R.string.settings), { more = false; onSettings() }, icon = LibraryIcons.Settings)
                }
            }
        }
        Box {
            val interaction = remember { MutableInteractionSource() }
            Box(
                Modifier.pressScale(interaction).libraryPanel(CircleShape, elevation = 10.dp).background(colors.accent)
                    .clickable(interaction, null, role = Role.Button) { adding = true }
                    .size(60.dp).testTag("UnifiedLibraryImport"),
                contentAlignment = Alignment.Center,
            ) { Icon(LibraryIcons.Add, stringResource(R.string.fab_add_books), Modifier.size(27.dp), tint = colors.onAccent) }
            addMenu(adding) { adding = false }
        }
    }
}

@Composable
private fun DockItem(icon: ImageVector, label: String, chosen: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val colors = libraryColors
    val interaction = remember { MutableInteractionSource() }
    val tint = if (chosen) colors.accent else colors.ink
    Column(
        modifier.pressScale(interaction).clip(EpistemeShapes.button)
            .then(if (chosen) Modifier.background(colors.accent.copy(alpha = 0.14f)) else Modifier)
            .clickable(interaction, null, role = Role.Tab, onClick = onClick)
            .semantics(mergeDescendants = true) { selected = chosen }
            .heightIn(min = 58.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
    ) {
        Icon(icon, null, Modifier.size(EpistemeSizes.icon), tint = tint)
        Text(label, style = MaterialTheme.typography.labelSmall, color = tint, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** A section's name with the way back beside it. */
@Composable
internal fun LibraryTitle(text: String, onBack: (() -> Unit)?, modifier: Modifier = Modifier) {
    Row(modifier.heightIn(min = EpistemeSizes.button), verticalAlignment = Alignment.CenterVertically) {
        onBack?.let { LibraryIconButton(LibraryIcons.Back, stringResource(R.string.action_back), it) }
        Text(
            text,
            Modifier.padding(start = 4.dp).semantics { heading() },
            style = MaterialTheme.typography.titleLarge,
            color = libraryColors.ink,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
