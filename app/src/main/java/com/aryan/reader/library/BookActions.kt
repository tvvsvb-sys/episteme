package com.aryan.reader.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.aryan.reader.R
import com.aryan.reader.canExportOriginalFile
import com.aryan.reader.cardTitle
import com.aryan.reader.data.RecentFileItem
import com.aryan.reader.ui.theme.EpistemeShapes
import com.aryan.reader.ui.theme.EpistemeSizes

/** Everything that can be done with one book or several. The screen decides how. */
internal class BookActions(
    val pin: (List<RecentFileItem>) -> Unit,
    val shelf: (List<RecentFileItem>) -> Unit,
    val tag: (List<RecentFileItem>) -> Unit,
    val info: (RecentFileItem) -> Unit,
    val save: (RecentFileItem) -> Unit,
    val share: (RecentFileItem) -> Unit,
    val exportNotes: (RecentFileItem) -> Unit,
    val remove: (List<RecentFileItem>) -> Unit,
    val choose: (RecentFileItem) -> Unit,
)

@Composable
internal fun BookActionsPopover(
    item: RecentFileItem,
    pinned: Boolean,
    inShelf: Boolean,
    useFileName: Boolean,
    actions: BookActions,
    expanded: Boolean,
    onDismiss: () -> Unit,
) {
    val run: (() -> Unit) -> () -> Unit = { action -> { onDismiss(); action() } }
    LibraryPopover(expanded, onDismiss) {
        Row(
            Modifier.padding(start = 10.dp, end = 10.dp, top = 8.dp, bottom = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BookCover(item, Modifier.width(46.dp))
            Column(Modifier.weight(1f)) {
                Text(item.cardTitle(useFileName), style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(bookProgressLabel(item), style = MaterialTheme.typography.bodySmall, color = libraryColors.inkSoft)
            }
        }
        PopoverRow(stringResource(if (pinned) R.string.library_unpin else R.string.library_pin), run { actions.pin(listOf(item)) }, icon = LibraryIcons.Pin)
        PopoverRow(stringResource(R.string.desktop_add_to_shelf), run { actions.shelf(listOf(item)) }, icon = LibraryIcons.Shelves)
        PopoverRow(stringResource(R.string.section_tags), run { actions.tag(listOf(item)) }, icon = LibraryIcons.Tags)
        SingleBookRows(item, actions, run)
        PopoverRow(stringResource(R.string.action_select), run { actions.choose(item) }, icon = LibraryIcons.Select)
        PopoverDivider()
        PopoverRow(
            stringResource(if (inShelf) R.string.library_remove_from_shelf else R.string.action_delete),
            run { actions.remove(listOf(item)) },
            icon = LibraryIcons.Delete,
            destructive = !inShelf,
        )
    }
}

@Composable
private fun SingleBookRows(item: RecentFileItem, actions: BookActions, run: (() -> Unit) -> () -> Unit) {
    PopoverRow(stringResource(R.string.library_book_info), run { actions.info(item) }, icon = LibraryIcons.Info)
    if (item.canExportOriginalFile()) {
        PopoverRow(stringResource(R.string.action_save_copy_to_device), run { actions.save(item) }, icon = LibraryIcons.Save)
        PopoverRow(stringResource(R.string.action_share_original_file), run { actions.share(item) }, icon = LibraryIcons.Share)
    }
    PopoverRow(stringResource(R.string.action_export_annotations), run { actions.exportNotes(item) }, icon = LibraryIcons.Export)
}

/** The number chosen, and the two ways out: finish, or take everything. */
@Composable
internal fun ChoosingBar(count: Int, onDone: () -> Unit, onSelectAll: () -> Unit, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().testTag("UnifiedLibrarySelectionTopBar"), verticalAlignment = Alignment.CenterVertically) {
        LibraryPill(stringResource(R.string.action_done), onDone, Modifier.testTag("SelectionTopBarClose"))
        Text(
            if (count == 0) stringResource(R.string.library_choose_books) else stringResource(R.string.items_selected_count, count),
            Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite },
            style = MaterialTheme.typography.titleLarge,
            color = libraryColors.ink,
            textAlign = TextAlign.Center,
            maxLines = 1,
        )
        LibraryPill(stringResource(R.string.select_all), onSelectAll)
    }
}

/** Labelled actions for the chosen books, in the place of the dock. */
@Composable
internal fun ChoosingTray(chosen: List<RecentFileItem>, inShelf: Boolean, layout: LibraryLayout, actions: BookActions) {
    val compact = layout == LibraryLayout.COMPACT
    val any = chosen.isNotEmpty()
    var more by remember { mutableStateOf(false) }
    Row(
        Modifier
            .then(if (compact) Modifier.fillMaxWidth().padding(horizontal = 12.dp) else Modifier)
            .libraryPanel(EpistemeShapes.panel, elevation = 10.dp)
            .height(EpistemeSizes.tray)
            .padding(horizontal = 8.dp)
            .testTag("UnifiedLibrarySelectionToolbar"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val item = if (compact) Modifier.weight(1f) else Modifier
        TrayAction(LibraryIcons.Pin, stringResource(R.string.library_pin_short), any, compact, item) { actions.pin(chosen) }
        TrayAction(LibraryIcons.Shelves, stringResource(if (compact) R.string.library_shelf_short else R.string.desktop_add_to_shelf), any, compact, item) { actions.shelf(chosen) }
        TrayAction(LibraryIcons.Tags, stringResource(R.string.section_tags), any, compact, item) { actions.tag(chosen) }
        TrayAction(
            LibraryIcons.Delete,
            stringResource(if (inShelf) R.string.action_remove else R.string.action_delete),
            any, compact, item, destructive = !inShelf,
        ) { actions.remove(chosen) }
        Box(item) {
            TrayAction(LibraryIcons.More, stringResource(R.string.library_more), chosen.size == 1, compact, Modifier.then(if (compact) Modifier.fillMaxWidth() else Modifier)) { more = true }
            chosen.singleOrNull()?.let { single ->
                LibraryPopover(more, { more = false }) { SingleBookRows(single, actions) { action -> { more = false; action() } } }
            }
        }
    }
}

@Composable
private fun TrayAction(
    icon: ImageVector,
    label: String,
    enabled: Boolean,
    compact: Boolean,
    modifier: Modifier,
    destructive: Boolean = false,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val tint = if (destructive) MaterialTheme.colorScheme.error else libraryColors.ink
    val base = modifier.pressScale(interaction).clip(EpistemeShapes.highlight)
        .clickable(interaction, null, enabled = enabled, role = Role.Button, onClick = onClick)
        .alpha(if (enabled) 1f else 0.42f)
        .height(56.dp)
    if (compact) {
        Column(base, Arrangement.spacedBy(2.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
            Icon(icon, null, Modifier.size(EpistemeSizes.icon), tint = tint)
            Text(label, style = MaterialTheme.typography.labelSmall, color = tint, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    } else {
        Row(base.padding(horizontal = 14.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            Icon(icon, null, Modifier.size(EpistemeSizes.icon), tint = tint)
            Text(label, style = MaterialTheme.typography.labelLarge, color = tint, maxLines = 1)
        }
    }
}
