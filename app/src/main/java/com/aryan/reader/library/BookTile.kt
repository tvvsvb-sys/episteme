package com.aryan.reader.library

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.aryan.reader.BookTagChipsRow
import com.aryan.reader.FileStatusBadges
import com.aryan.reader.R
import com.aryan.reader.ThemedBookCover
import com.aryan.reader.cardTitle
import com.aryan.reader.data.RecentFileItem
import com.aryan.reader.isOpdsStream
import com.aryan.reader.shared.LocalEInkDisplay
import com.aryan.reader.ui.theme.EpistemeDesign
import com.aryan.reader.ui.theme.EpistemeMotion
import kotlin.math.roundToInt

/** Page proportions, so a cover lands exactly on the page it opens to. */
internal const val BookCoverRatio = 300f / 390f

/** A bound edge on the left, softer corners where the pages open. */
internal val BookCoverShape = RoundedCornerShape(topStart = 4.dp, topEnd = 9.dp, bottomEnd = 9.dp, bottomStart = 4.dp)

@Composable
internal fun bookProgressLabel(item: RecentFileItem): String {
    val percent = (item.progressPercentage ?: 0f).coerceIn(0f, 100f).roundToInt()
    return when {
        percent >= 100 -> stringResource(R.string.unified_library_finished)
        percent <= 0 -> stringResource(R.string.library_not_started)
        else -> stringResource(R.string.library_percent_read, percent)
    }
}

internal fun RecentFileItem.knownAuthor(): String? =
    author?.takeIf { it.isNotBlank() && !it.equals("Unknown", ignoreCase = true) }

/** A cover as an object on the desk: a bound edge, a page edge and a soft shadow. */
@Composable
internal fun BookCover(item: RecentFileItem, modifier: Modifier = Modifier) {
    val plain = LocalEInkDisplay.current.enabled
    val shadow = libraryColors.shadow
    val paper = libraryColors.solid
    ThemedBookCover(
        item = item,
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = modifier
            .aspectRatio(BookCoverRatio)
            .then(
                if (plain) {
                    Modifier.clip(BookCoverShape)
                } else {
                    Modifier
                        .shadow(5.dp, BookCoverShape, ambientColor = shadow, spotColor = shadow)
                        // Paper keeps the place while a cover is still being read from storage.
                        .background(paper)
                        .drawWithContent {
                            drawContent()
                            drawRect(
                                Brush.horizontalGradient(
                                    0f to Color.Black.copy(alpha = 0.20f),
                                    0.025f to Color.White.copy(alpha = 0.18f),
                                    0.06f to Color.Transparent,
                                ),
                            )
                        }
                },
            ),
    )
}

internal data class BookTileState(
    val choosing: Boolean = false,
    val chosen: Boolean = false,
    val pinned: Boolean = false,
    val downloading: Boolean = false,
    val useFileName: Boolean = false,
)

/** One book: its cover, name and how far you are, with its actions one tap away. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun BookTile(
    item: RecentFileItem,
    state: BookTileState,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
    asRow: Boolean = false,
    opening: BookOpening? = null,
    actions: (@Composable (expanded: Boolean, onDismiss: () -> Unit) -> Unit)? = null,
) {
    val interaction = remember { MutableInteractionSource() }
    val title = item.cardTitle(state.useFileName)
    val progress = bookProgressLabel(item)
    val status = when {
        state.downloading -> stringResource(R.string.status_downloading)
        !item.isAvailable -> stringResource(R.string.not_available_locally)
        else -> progress
    }
    val spoken = listOfNotNull(title, item.knownAuthor(), status).joinToString(", ")
    val tap = Modifier
        .combinedClickable(interaction, null, onClick = onClick, onLongClick = onLongClick)
        .semantics(mergeDescendants = true) {
            contentDescription = spoken
            role = Role.Button
            if (state.choosing) selected = state.chosen
        }
        .testTag("HomeRecentFileCard_${item.bookId}")
    val cover: @Composable (Modifier) -> Unit = { size ->
        TileCover(item, state, size.pressScale(interaction).then(tap), opening)
    }
    if (asRow) {
        Row(modifier.fillMaxWidth().heightIn(min = 88.dp), verticalAlignment = Alignment.CenterVertically) {
            cover(Modifier.width(58.dp))
            val text = Modifier.weight(1f).padding(start = 14.dp)
                .combinedClickable(interaction, null, onClick = onClick, onLongClick = onLongClick)
            TileText(item, title, status, text, showDetails = true)
            TileActions(title, state.choosing, actions)
        }
    } else {
        Column(modifier) {
            cover(Modifier.fillMaxWidth())
            Row(Modifier.padding(top = 8.dp)) {
                TileText(item, title, status, Modifier.weight(1f), showDetails = false)
                TileActions(title, state.choosing, actions, Modifier.offset(x = 12.dp, y = (-10).dp))
            }
        }
    }
}

@Composable
private fun TileCover(item: RecentFileItem, state: BookTileState, modifier: Modifier, opening: BookOpening?) {
    val colors = libraryColors
    val small = Modifier.padding(8.dp)
    Box(
        modifier
            .then(if (state.chosen) Modifier.border(3.dp, colors.accent, RoundedCornerShape(12.dp)).padding(6.dp) else Modifier)
            .onGloballyPositioned { opening?.place(item.bookId, it) },
    ) {
        BookCover(
            item,
            Modifier.fillMaxWidth().alpha(if (opening?.hides(item.bookId) == true) 0f else if (item.isAvailable) 1f else 0.55f),
        )
        if (item.sourceFolderUri != null || item.isOpdsStream() || state.pinned) {
            FileStatusBadges(item = item, isPinned = state.pinned, overlay = true, modifier = small.align(Alignment.TopStart))
        }
        if (state.downloading) {
            CircularProgressIndicator(Modifier.align(Alignment.Center).size(32.dp), color = colors.accent)
        }
        if (state.choosing) {
            val fill by animateColorAsState(
                if (state.chosen) colors.accent else Color.Black.copy(alpha = 0.4f),
                EpistemeDesign.motion.eased(EpistemeMotion.PressMillis),
                label = "chosen",
            )
            Box(
                small.align(Alignment.BottomEnd).size(30.dp).clip(CircleShape).background(fill)
                    .border(2.5.dp, if (state.chosen) colors.solid else Color.White, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                if (state.chosen) Icon(LibraryIcons.Check, null, Modifier.size(18.dp), tint = colors.onAccent)
            }
        }
    }
}

@Composable
private fun TileText(item: RecentFileItem, title: String, status: String, modifier: Modifier, showDetails: Boolean) {
    val soft = libraryColors.inkSoft
    Column(modifier) {
        Text(title, style = MaterialTheme.typography.titleSmall, color = libraryColors.ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
        item.knownAuthor()?.takeIf { showDetails }?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, color = soft, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Text(
            if (showDetails) "${item.type.name}, $status" else status,
            style = MaterialTheme.typography.bodySmall,
            color = soft,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (showDetails && item.tags.isNotEmpty()) {
            BookTagChipsRow(tags = item.tags, compact = true, modifier = Modifier.padding(top = 4.dp))
        }
    }
}

@Composable
private fun TileActions(
    title: String,
    choosing: Boolean,
    actions: (@Composable (Boolean, () -> Unit) -> Unit)?,
    modifier: Modifier = Modifier,
) {
    if (actions == null || choosing) return
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        LibraryIconButton(
            icon = LibraryIcons.More,
            description = stringResource(R.string.library_actions_for, title),
            onClick = { open = true },
            tint = libraryColors.inkSoft,
        )
        actions(open) { open = false }
    }
}
