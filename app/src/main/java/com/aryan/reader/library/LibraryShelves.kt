package com.aryan.reader.library

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.aryan.reader.R
import com.aryan.reader.Shelf
import com.aryan.reader.ui.theme.EpistemeDesign
import com.aryan.reader.ui.theme.EpistemeMotion
import com.aryan.reader.ui.theme.EpistemeShapes

/** Shelves as cards that show what stands on them. */
@Composable
internal fun ShelfGrid(
    shelves: List<Shelf>,
    countLabel: @Composable (Shelf) -> String,
    layout: LibraryLayout,
    floating: PaddingValues,
    growth: CardGrowth,
    onOpen: (Shelf) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (shelves.isEmpty()) {
        Column(
            modifier.fillMaxSize().padding(24.dp).testTag("UnifiedShelvesEmpty"),
            Arrangement.spacedBy(14.dp, Alignment.CenterVertically),
            Alignment.CenterHorizontally,
        ) {
            EmptyPlace(Modifier.height(120.dp))
            Text(stringResource(R.string.unified_library_no_shelves), style = MaterialTheme.typography.titleLarge, color = libraryColors.ink)
        }
        return
    }
    val compact = layout == LibraryLayout.COMPACT
    LazyVerticalGrid(
        columns = if (compact) GridCells.Fixed(2) else GridCells.Adaptive(220.dp),
        modifier = modifier.fillMaxSize(),
        contentPadding = libraryPadding(layout, floating),
        horizontalArrangement = Arrangement.spacedBy(if (compact) 12.dp else 18.dp),
        verticalArrangement = Arrangement.spacedBy(if (compact) 12.dp else 18.dp),
    ) {
        items(shelves, key = { it.id }) { shelf ->
            val interaction = remember { MutableInteractionSource() }
            Column(
                Modifier.fillMaxWidth()
                    .onGloballyPositioned { growth.place(shelf.id, it) }
                    .pressScale(interaction)
                    .libraryPanel(EpistemeShapes.popover)
                    .clickable(interaction, null, role = Role.Button) { onOpen(shelf) }
                    .semantics(mergeDescendants = true) {}
                    .padding(if (compact) 14.dp else 18.dp),
            ) {
                CoverFan(shelf, Modifier.fillMaxWidth().height(if (compact) 96.dp else 124.dp))
                Text(
                    shelf.name,
                    Modifier.padding(top = 14.dp),
                    style = MaterialTheme.typography.titleMedium,
                    color = libraryColors.ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(countLabel(shelf), style = MaterialTheme.typography.bodySmall, color = libraryColors.inkSoft, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun CoverFan(shelf: Shelf, modifier: Modifier) {
    val books = shelf.books.take(3)
    Box(modifier, contentAlignment = Alignment.BottomStart) {
        if (books.isEmpty()) EmptyPlace(Modifier.fillMaxSize(0.94f))
        books.forEachIndexed { place, book ->
            BookCover(
                book,
                Modifier.zIndex(3f - place).offset(x = (place * 46).dp).fillMaxHeightBy(0.98f - place * 0.09f),
            )
        }
    }
}

private fun Modifier.fillMaxHeightBy(part: Float) = this.then(Modifier.fillMaxSize(part).aspectRatio(BookCoverRatio, matchHeightConstraintsFirst = true))

@Composable
private fun EmptyPlace(modifier: Modifier) {
    Box(
        modifier.aspectRatio(BookCoverRatio, matchHeightConstraintsFirst = true).background(libraryColors.fill, BookCoverShape)
            .border(1.dp, libraryColors.line, BookCoverShape),
        contentAlignment = Alignment.Center,
    ) { Icon(LibraryIcons.Shelves, null, Modifier.size(26.dp), tint = libraryColors.inkSoft) }
}

/** Remembers where each card is, so the view it opens can grow out of it and return to it. */
@Stable
internal class CardGrowth {
    private val places = HashMap<String, LayoutCoordinates>()
    var from by mutableStateOf<Rect?>(null)
        private set
    internal var frame: LayoutCoordinates? = null

    fun place(id: String, coordinates: LayoutCoordinates) {
        places[id] = coordinates
    }

    fun startFrom(id: String) {
        val card = places[id]?.takeIf { it.isAttached }
        val around = frame?.takeIf { it.isAttached }
        from = if (card != null && around != null) around.localBoundingBoxOf(card, clipBounds = false) else null
    }
}

/**
 * [closed] shows cards; [opened] shows what one of them contains.
 *
 * The card's panel widens until it fills the space. The cards leave before the content arrives, so
 * two layers of text are never read through each other. Going back is the same, reversed.
 */
@Composable
internal fun GrowingCard(
    isOpen: Boolean,
    growth: CardGrowth,
    modifier: Modifier = Modifier,
    closed: @Composable () -> Unit,
    opened: @Composable () -> Unit,
) {
    val progress by animateFloatAsState(
        if (isOpen) 1f else 0f,
        EpistemeDesign.motion.eased(EpistemeMotion.FoldMillis),
        label = "card-growth",
    )
    Box(modifier.fillMaxSize().onGloballyPositioned { growth.frame = it }) {
        if (progress < 1f) {
            Box(Modifier.graphicsLayer { alpha = 1f - (progress / 0.35f).coerceIn(0f, 1f) }) { closed() }
        }
        if (progress > 0f) {
            val panel = libraryColors.solid
            if (progress < 1f) {
                Box(
                    Modifier.fillMaxSize()
                        .graphicsLayer {
                            alpha = 1f - ((progress - 0.5f) / 0.5f).coerceIn(0f, 1f)
                            this.shape = GrowingShape(growth.from) { progress }
                            clip = true
                        }
                        .background(panel),
                )
            }
            Box(
                Modifier.fillMaxSize().graphicsLayer {
                    alpha = ((progress - 0.4f) / 0.4f).coerceIn(0f, 1f)
                    if (progress < 1f) {
                        this.shape = GrowingShape(growth.from) { progress }
                        clip = true
                    }
                },
            ) { opened() }
        }
    }
}

private class GrowingShape(private val from: Rect?, private val progress: () -> Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val p = progress()
        val start = from ?: Rect(Offset.Zero, size)
        val corner = with(density) { 24.dp.toPx() } * (1f - p)
        return Outline.Rounded(
            RoundRect(
                left = start.left * (1f - p),
                top = start.top * (1f - p),
                right = start.right + (size.width - start.right) * p,
                bottom = start.bottom + (size.height - start.bottom) * p,
                cornerRadius = CornerRadius(corner),
            ),
        )
    }
}
