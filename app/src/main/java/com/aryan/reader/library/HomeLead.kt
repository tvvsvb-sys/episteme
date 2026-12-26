package com.aryan.reader.library

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.aryan.reader.R
import com.aryan.reader.cardTitle
import com.aryan.reader.data.RecentFileItem
import com.aryan.reader.ui.theme.EpistemeShapes
import com.aryan.reader.ui.theme.EpistemeSizes

private val LeadHeight = 282.dp

/** What matters most: the open pages, then the exercise books used before them. */
@Composable
internal fun HomeLead(
    continued: RecentFileItem?,
    openPages: OpenPagesState,
    recent: RecentBooks,
    layout: LibraryLayout,
    useFileName: Boolean,
    onOpen: (RecentFileItem) -> Unit,
    onContinue: (RecentFileItem) -> Unit,
    opening: BookOpening?,
    modifier: Modifier = Modifier,
    continueFrame: @Composable (@Composable () -> Unit) -> Unit = { it() },
) {
    val recentTitle = stringResource(if (recent.written) R.string.library_recent_exercise_books else R.string.library_recent_books)
    val card: @Composable () -> Unit = {
        continued?.let { item ->
            continueFrame { ContinueCard(item, openPages, layout, useFileName, { onContinue(item) }, opening) }
        }
    }
    if (layout == LibraryLayout.WIDE) {
        Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            if (continued != null) {
                Column(Modifier.weight(1.78f)) {
                    LeadTitle(stringResource(R.string.library_continue_title))
                    card()
                }
            }
            if (recent.books.isNotEmpty()) {
                Column(Modifier.weight(1f)) {
                    LeadTitle(recentTitle)
                    Column(Modifier.height(LeadHeight), verticalArrangement = Arrangement.SpaceBetween) {
                        repeat(3) { place ->
                            val item = recent.books.getOrNull(place)
                            if (item != null) {
                                RecentRow(item, useFileName, { onOpen(item) }, opening, Modifier.fillMaxWidth())
                            } else {
                                Spacer(Modifier.height(90.dp))
                            }
                        }
                    }
                }
            }
        }
    } else {
        Column(modifier.fillMaxWidth()) {
            if (continued != null) {
                LeadTitle(stringResource(R.string.library_continue_title))
                card()
            }
            if (recent.books.isNotEmpty()) {
                LeadTitle(recentTitle, Modifier.padding(top = if (continued != null) 18.dp else 0.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    items(recent.books, key = { it.bookId }) { item ->
                        RecentRow(item, useFileName, { onOpen(item) }, opening, Modifier.width(236.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun LeadTitle(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier.padding(bottom = 10.dp), style = MaterialTheme.typography.titleMedium, color = libraryColors.ink)
}

@Composable
private fun placeLabel(item: RecentFileItem, pages: OpenPages?): String =
    if (pages != null && pages.pageCount > 0) {
        stringResource(R.string.library_page_of, pages.lastPage + 1, pages.pageCount)
    } else {
        bookProgressLabel(item)
    }

@Composable
private fun ContinueCard(
    item: RecentFileItem,
    state: OpenPagesState,
    layout: LibraryLayout,
    useFileName: Boolean,
    onClick: () -> Unit,
    opening: BookOpening?,
) {
    val colors = libraryColors
    val interaction = remember { MutableInteractionSource() }
    val pages = state.pages
    val showsPages = pages != null || state.loading
    val title = item.cardTitle(useFileName)
    val place = placeLabel(item, pages)
    val action = stringResource(R.string.library_continue_action)
    val surface = Modifier
        .fillMaxWidth()
        .pressScale(interaction)
        .libraryPanel(EpistemeShapes.panel, elevation = 5.dp)
        .clickable(interaction, null, role = Role.Button, onClickLabel = action, onClick = onClick)
        .semantics(mergeDescendants = true) { contentDescription = "$title, $place" }
        .testTag("UnifiedLibraryContinueReading")
    val picture: @Composable (Modifier) -> Unit = { size ->
        Box(size, contentAlignment = Alignment.Center) {
            if (pages != null) {
                OpenPagesPreview(
                    pages,
                    Modifier.onGloballyPositioned { opening?.placeContinued(item.bookId, it) }
                        .alpha(if (opening?.hidesContinued(item.bookId) == true) 0f else 1f),
                )
            } else if (state.loading) {
                BlankPagesPreview()
            } else {
                BookCover(item, Modifier.fillMaxHeight())
            }
        }
    }
    if (layout == LibraryLayout.COMPACT) {
        Column(surface.padding(12.dp)) {
            picture(if (showsPages) Modifier.fillMaxWidth().aspectRatio(SpreadRatio) else Modifier.fillMaxWidth().height(200.dp))
            Column(Modifier.padding(start = 4.dp, end = 4.dp, top = 12.dp)) {
                Text(title, style = MaterialTheme.typography.titleLarge, color = colors.ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(place, style = MaterialTheme.typography.bodyLarge, color = colors.inkSoft)
                ProgressLine(item, Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 4.dp))
            }
        }
    } else {
        Row(surface.height(LeadHeight).padding(16.dp), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            // Two facing pages are about one and a half times as wide as they are tall.
            picture(if (showsPages) Modifier.weight(1.75f).fillMaxHeight() else Modifier.fillMaxHeight())
            Column(Modifier.weight(1f).fillMaxHeight().padding(top = 6.dp, end = 6.dp)) {
                Text(title, style = MaterialTheme.typography.titleLarge, color = colors.ink, maxLines = 3, overflow = TextOverflow.Ellipsis)
                item.knownAuthor()?.let {
                    Text(it, Modifier.padding(top = 3.dp), style = MaterialTheme.typography.bodyLarge, color = colors.inkSoft, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                Spacer(Modifier.weight(1f))
                Text(place, style = MaterialTheme.typography.bodyLarge, color = colors.inkSoft)
                ProgressLine(item, Modifier.fillMaxWidth().padding(top = 9.dp, bottom = 14.dp))
                Box(
                    Modifier.fillMaxWidth().height(EpistemeSizes.button).clip(CircleShape).background(colors.accent),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(action, style = MaterialTheme.typography.labelLarge, color = colors.onAccent)
                }
            }
        }
    }
}

@Composable
private fun RecentRow(item: RecentFileItem, useFileName: Boolean, onClick: () -> Unit, opening: BookOpening?, modifier: Modifier) {
    val colors = libraryColors
    val interaction = remember { MutableInteractionSource() }
    Row(
        modifier.height(90.dp).pressScale(interaction).clip(EpistemeShapes.button)
            .clickable(interaction, null, role = Role.Button, onClick = onClick)
            .semantics(mergeDescendants = true) {},
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BookCover(item, Modifier.padding(start = 2.dp).height(84.dp))
        Column(Modifier.weight(1f)) {
            Text(item.cardTitle(useFileName), style = MaterialTheme.typography.titleSmall, color = colors.ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(bookProgressLabel(item), style = MaterialTheme.typography.bodySmall, color = colors.inkSoft)
            ProgressLine(item, Modifier.width(112.dp).padding(top = 8.dp))
        }
    }
}

@Composable
private fun ProgressLine(item: RecentFileItem, modifier: Modifier) {
    val colors = libraryColors
    val done = ((item.progressPercentage ?: 0f) / 100f).coerceIn(0f, 1f)
    Box(
        modifier.height(5.dp).clip(CircleShape).background(colors.fill).drawBehind {
            drawRoundRect(colors.accent, size = Size(size.width * done, size.height), cornerRadius = CornerRadius(size.height / 2))
        },
    )
}
