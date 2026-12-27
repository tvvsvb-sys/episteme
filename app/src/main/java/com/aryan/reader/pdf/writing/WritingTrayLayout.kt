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
package com.aryan.reader.pdf.writing

import androidx.compose.runtime.Immutable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import com.aryan.reader.pdf.InkType
import com.aryan.reader.shared.DockLocation
import kotlin.math.min

/** Where the tray goes. Everything in this file is in dp and free of UI state. */
internal enum class TrayEdge(val direction: Offset) {
    BOTTOM(Offset(0f, 1f)),
    TOP(Offset(0f, -1f)),
    LEFT(Offset(-1f, 0f)),
    RIGHT(Offset(1f, 0f));

    val isSide: Boolean get() = this == LEFT || this == RIGHT
}

/** Saved dock positions from before the tray include a floating one. */
internal fun DockLocation.toTrayEdge(): TrayEdge = when (this) {
    DockLocation.TOP -> TrayEdge.TOP
    DockLocation.LEFT -> TrayEdge.LEFT
    DockLocation.RIGHT -> TrayEdge.RIGHT
    DockLocation.BOTTOM, DockLocation.FLOATING -> TrayEdge.BOTTOM
}

internal fun TrayEdge.toDockLocation(): DockLocation = DockLocation.valueOf(name)

/** The reader area. [top] and [bottom] are taken by bars. */
@Immutable
internal data class TraySpace(
    val width: Float,
    val height: Float,
    val top: Float = 0f,
    val bottom: Float = 0f,
) {
    val isSmall: Boolean get() = width < SMALL_WIDTH
    val usesTwoRows: Boolean get() = width < TWO_ROW_WIDTH
    val freeHeight: Float get() = height - top - bottom
    val penButton: Float get() = if (isSmall) SMALL_PEN_BUTTON else PEN_BUTTON
    val hasRoomForSides: Boolean get() = !isSmall && freeHeight >= SIDE_MIN_HEIGHT
}

internal sealed interface TrayItem {
    data object Undo : TrayItem
    data object Redo : TrayItem
    data class Tool(val type: InkType) : TrayItem
    data object AllPens : TrayItem

    /** Shows the size and colour in use, and opens them. */
    data object Size : TrayItem

    /** One slot for the whole strip; it scrolls when there are more than fit. */
    data object Favourites : TrayItem
    data object Settings : TrayItem
    data object Grip : TrayItem
    data object Fold : TrayItem
}

/** [slots] and [dividers] are relative to the top left corner of [bounds]. */
@Immutable
internal data class TrayGeometry(
    val edge: TrayEdge,
    val bounds: Rect,
    val slots: Map<TrayItem, Rect>,
    val dividers: List<Rect>,
)

internal data class TrayPanelPlacement(val offset: Offset, val origin: Offset)

private const val SMALL_WIDTH = 620f
private const val TWO_ROW_WIDTH = 1108f
private const val SIDE_MIN_HEIGHT = 584f

private const val BUTTON = 48f
private const val ROW = 68f
private const val SMALL_TOOL_ROW = 64f
private const val EDGE_GAP = 8f
private const val DIVIDER = 1.5f
/** The folded tray: smaller on a phone, where it takes more of the page. */
private const val PEN_BUTTON = 56f
private const val SMALL_PEN_BUTTON = 36f
private const val PEN_BUTTON_GAP = 14f
private const val PEN_EDGE_GAP = 6f
private const val PANEL_MARGIN = 8f

/** Leaves the raised pen in sight. */
private const val PANEL_GAP = 24f
private const val PANEL_SIDE_GAP = 12f
private const val YIELD_DISTANCE = 110f

/** At most this many favourites show at once; a part of the next one shows that there are more. */
private const val WIDE_FAVOURITES = 4
private const val PEEK = 0.5f

private val shelfOrder = listOf(
    InkType.PEN, InkType.GEL_PEN, InkType.FOUNTAIN_PEN, InkType.CALLIGRAPHY_PEN, InkType.BRUSH,
    InkType.PENCIL, InkType.MARKER, InkType.HIGHLIGHTER, InkType.HIGHLIGHTER_ROUND,
)
private val trayOrder = shelfOrder + listOf(InkType.ERASER, InkType.SELECT, InkType.TEXT)

/** Every pen, in the order of the shelf. */
internal val writingPens: List<InkType> get() = shelfOrder

private val tabletTools = setOf(
    InkType.PEN, InkType.FOUNTAIN_PEN, InkType.PENCIL, InkType.HIGHLIGHTER, InkType.HIGHLIGHTER_ROUND,
    InkType.ERASER, InkType.SELECT, InkType.TEXT,
)
private val phoneTools = setOf(
    InkType.PEN, InkType.PENCIL, InkType.HIGHLIGHTER, InkType.ERASER, InkType.SELECT, InkType.TEXT,
)

/** The pen that shares the tray's last free place: the one in use, else the last one that was. */
internal fun trayGuest(isSmall: Boolean, active: InkType, guest: InkType?): InkType {
    val base = if (isSmall) phoneTools else tabletTools
    return when {
        active !in base -> active
        guest != null && guest !in base -> guest
        else -> if (isSmall) InkType.FOUNTAIN_PEN else InkType.BRUSH
    }
}

/** [hidden] tools do not work in the current view of the document. */
internal fun trayTools(
    isSmall: Boolean,
    active: InkType,
    guest: InkType?,
    hidden: Set<InkType> = emptySet(),
): List<InkType> {
    val shown = (if (isSmall) phoneTools else tabletTools) - hidden + trayGuest(isSmall, active, guest)
    return trayOrder.filter { it in shown }
}

internal fun trayEdgeFor(wanted: TrayEdge, space: TraySpace): TrayEdge =
    if (wanted.isSide && !space.hasRoomForSides) TrayEdge.BOTTOM else wanted

/** The edge a tray dropped at [point] belongs to. The sides win ties, as they are harder to reach. */
internal fun nearestTrayEdge(point: Offset, space: TraySpace): TrayEdge {
    val vertical = if (space.hasRoomForSides) 1.1f else 1f
    val distances = buildMap {
        if (space.hasRoomForSides) {
            put(TrayEdge.LEFT, point.x)
            put(TrayEdge.RIGHT, space.width - point.x)
        }
        put(TrayEdge.TOP, point.y * vertical)
        put(TrayEdge.BOTTOM, (space.height - point.y) * vertical)
    }
    return distances.minBy { it.value }.key
}

internal fun trayGeometry(
    space: TraySpace,
    edge: TrayEdge,
    tools: List<InkType>,
    favouriteCount: Int,
): TrayGeometry {
    val actual = trayEdgeFor(edge, space)
    val content = when {
        actual.isSide -> sideContent(space, tools, favouriteCount)
        space.isSmall -> smallContent(space, tools, favouriteCount)
        space.usesTwoRows -> twoRowContent(space, tools, favouriteCount)
        else -> oneRowContent(tools, favouriteCount)
    }
    val size = content.size
    val left = when (actual) {
        TrayEdge.LEFT -> EDGE_GAP
        TrayEdge.RIGHT -> space.width - size.width - EDGE_GAP
        else -> (space.width - size.width) / 2f
    }
    val top = when (actual) {
        TrayEdge.TOP -> space.top + EDGE_GAP
        TrayEdge.BOTTOM -> space.height - space.bottom - size.height - EDGE_GAP
        else -> space.top + ((space.freeHeight - size.height) / 2f).coerceAtLeast(0f)
    }
    // Hanging from the top, the pens point down, so their row has to be the lower one.
    val isFlipped = actual == TrayEdge.TOP
    fun Rect.placed() = if (isFlipped) Rect(this.left, size.height - bottom, right, size.height - this.top) else this
    return TrayGeometry(
        edge = actual,
        bounds = Rect(Offset(left, top), size),
        slots = content.slots.mapValues { it.value.placed() },
        dividers = content.dividers.map { it.placed() },
    )
}

private class TrayContent(val size: Size, val slots: Map<TrayItem, Rect>, val dividers: List<Rect>)

/** Lays items out from left to right. */
private class RowBuilder(
    private var x: Float,
    private val top: Float,
    private val height: Float,
    private val slots: MutableMap<TrayItem, Rect>,
    private val dividers: MutableList<Rect>,
) {
    val end: Float get() = x

    fun add(item: TrayItem, width: Float = BUTTON, itemHeight: Float = BUTTON) {
        slots[item] = Rect(Offset(x, top + (height - itemHeight) / 2f), Size(width, itemHeight))
        x += width
    }

    fun divider() {
        dividers += Rect(Offset(x + 8f, top + (height - 34f) / 2f), Size(DIVIDER, 34f))
        x += 16f + DIVIDER
    }
}

private fun favouritesWidth(count: Int, max: Int): Float = when {
    count == 0 -> 0f
    count <= max -> count * BUTTON
    else -> (max + PEEK) * BUTTON
}

private fun RowBuilder.addFavourites(count: Int, max: Int) {
    if (count > 0) add(TrayItem.Favourites, favouritesWidth(count, max))
}

private fun oneRowContent(tools: List<InkType>, favouriteCount: Int): TrayContent {
    val slots = mutableMapOf<TrayItem, Rect>()
    val dividers = mutableListOf<Rect>()
    val row = RowBuilder(EDGE_GAP, 0f, ROW, slots, dividers)
    row.add(TrayItem.Undo)
    row.add(TrayItem.Redo)
    row.divider()
    tools.forEach { row.add(TrayItem.Tool(it), itemHeight = ROW) }
    row.divider()
    row.add(TrayItem.Size)
    row.add(TrayItem.AllPens)
    row.addFavourites(favouriteCount, max = 3)
    row.divider()
    row.add(TrayItem.Settings)
    row.add(TrayItem.Grip)
    row.add(TrayItem.Fold)
    return TrayContent(Size(row.end + EDGE_GAP, ROW), slots, dividers)
}

private fun twoRowContent(space: TraySpace, tools: List<InkType>, favouriteCount: Int): TrayContent {
    val slots = mutableMapOf<TrayItem, Rect>()
    val dividers = mutableListOf<Rect>()
    val width = min(space.width - 12f, 600f)
    val toolsWidth = tools.size * BUTTON
    val top = RowBuilder((width - toolsWidth) / 2f, 0f, ROW, slots, dividers)
    tools.forEach { top.add(TrayItem.Tool(it), itemHeight = ROW) }

    val fixed = 7 * BUTTON + 2 * (16f + DIVIDER) + 2 * EDGE_GAP
    val max = ((width - fixed) / BUTTON - PEEK).toInt().coerceIn(1, WIDE_FAVOURITES)
    val bottomWidth = fixed + favouritesWidth(favouriteCount, max)
    val bottom = RowBuilder((width - bottomWidth) / 2f + EDGE_GAP, ROW + 5f, BUTTON, slots, dividers)
    bottom.add(TrayItem.Undo)
    bottom.add(TrayItem.Redo)
    bottom.divider()
    bottom.add(TrayItem.Size)
    bottom.add(TrayItem.AllPens)
    bottom.addFavourites(favouriteCount, max)
    bottom.divider()
    bottom.add(TrayItem.Settings)
    bottom.add(TrayItem.Grip)
    bottom.add(TrayItem.Fold)
    return TrayContent(Size(width, ROW + 5f + BUTTON + 4f), slots, dividers)
}

/** Phones: no fold button, because a tap on the handle folds the tray too. */
private fun smallContent(space: TraySpace, tools: List<InkType>, favouriteCount: Int): TrayContent {
    val slots = mutableMapOf<TrayItem, Rect>()
    val width = min(space.width - 12f, 420f)
    val inner = width - 12f
    val toolWidth = inner / tools.size
    val top = RowBuilder(6f, 0f, SMALL_TOOL_ROW, slots, mutableListOf())
    tools.forEach { top.add(TrayItem.Tool(it), toolWidth, SMALL_TOOL_ROW) }

    val buttons = 6
    val button = min(BUTTON, inner / (buttons + 2))
    val free = inner - buttons * button
    val favourites = min(favouriteCount * BUTTON, free)
    val gap = (free - favourites) / buttons
    val rowTop = SMALL_TOOL_ROW + 5f
    var x = 6f
    fun add(item: TrayItem, itemWidth: Float) {
        slots[item] = Rect(Offset(x, rowTop), Size(itemWidth, BUTTON))
        x += itemWidth + gap
    }
    add(TrayItem.Undo, button)
    add(TrayItem.Redo, button)
    add(TrayItem.Size, button)
    add(TrayItem.AllPens, button)
    if (favourites > 0f) add(TrayItem.Favourites, favourites)
    add(TrayItem.Settings, button)
    add(TrayItem.Grip, button)
    return TrayContent(Size(width, rowTop + BUTTON + 4f), slots, emptyList())
}

/** Side trays are two columns wide. */
private fun sideContent(space: TraySpace, tools: List<InkType>, favouriteCount: Int): TrayContent {
    val slots = mutableMapOf<TrayItem, Rect>()
    val dividers = mutableListOf<Rect>()
    var y = 6f
    var column = 0
    fun endRow() {
        if (column == 1) y += BUTTON
        column = 0
    }
    fun add(item: TrayItem) {
        slots[item] = Rect(Offset(6f + column * BUTTON, y), Size(BUTTON, BUTTON))
        if (column == 1) y += BUTTON
        column = 1 - column
    }
    fun divider() {
        endRow()
        dividers += Rect(Offset(12f, y + 4f), Size(84f, DIVIDER))
        y += 8f + DIVIDER
    }
    add(TrayItem.Undo)
    add(TrayItem.Redo)
    divider()
    tools.forEach { add(TrayItem.Tool(it)) }
    add(TrayItem.AllPens)
    endRow()
    if (favouriteCount > 0) {
        divider()
        val used = y + 8f + DIVIDER + 2 * BUTTON + 6f
        val rowsThatFit = ((space.freeHeight - 2 * EDGE_GAP - used) / BUTTON).toInt().coerceAtLeast(1)
        val rows = min((favouriteCount + 1) / 2, min(rowsThatFit, 2))
        slots[TrayItem.Favourites] = Rect(Offset(6f, y), Size(2 * BUTTON, rows * BUTTON))
        y += rows * BUTTON
    }
    divider()
    add(TrayItem.Size)
    add(TrayItem.Settings)
    add(TrayItem.Grip)
    add(TrayItem.Fold)
    endRow()
    return TrayContent(Size(108f, y + 6f), slots, dividers)
}

/** A place along the edge of the screen: [along] runs from 0 to 1, left to right or top to bottom. */
@Immutable
internal data class PenSpot(val side: TrayEdge, val along: Float) {
    fun toId(): String = "${side.name}:$along"

    companion object {
        fun fromId(id: String?): PenSpot? {
            val parts = id?.split(':') ?: return null
            val side = TrayEdge.entries.firstOrNull { it.name == parts[0] } ?: return null
            val along = parts.getOrNull(1)?.toFloatOrNull()?.takeIf { it.isFinite() } ?: return null
            return PenSpot(side, along.coerceIn(0f, 1f))
        }
    }
}

/** Where the centre of the pen button can be. */
private fun penTrack(space: TraySpace): Rect {
    val inset = space.penButton / 2f + PEN_EDGE_GAP
    return Rect(
        inset, space.top + inset,
        (space.width - inset).coerceAtLeast(inset + 1f), (space.height - space.bottom - inset).coerceAtLeast(space.top + inset + 1f),
    )
}

/** The place on the edge nearest to [point]. */
internal fun penSpotAt(point: Offset, space: TraySpace): PenSpot {
    val track = penTrack(space)
    val side = mapOf(
        TrayEdge.LEFT to point.x - track.left, TrayEdge.RIGHT to track.right - point.x,
        TrayEdge.TOP to point.y - track.top, TrayEdge.BOTTOM to track.bottom - point.y,
    ).minBy { it.value }.key
    val along = if (side.isSide) (point.y - track.top) / track.height else (point.x - track.left) / track.width
    return PenSpot(side, along.coerceIn(0f, 1f))
}

private fun penSpotCenter(spot: PenSpot, space: TraySpace): Offset {
    val track = penTrack(space)
    val x = track.left + track.width * spot.along
    val y = track.top + track.height * spot.along
    return when (spot.side) {
        TrayEdge.LEFT -> Offset(track.left, y)
        TrayEdge.RIGHT -> Offset(track.right, y)
        TrayEdge.TOP -> Offset(x, track.top)
        TrayEdge.BOTTOM -> Offset(x, track.bottom)
    }
}

/** The round button the tray folds into: where the reader put it, else in the corner of the tray's [edge]. */
internal fun penButtonBounds(space: TraySpace, edge: TrayEdge, spot: PenSpot? = null): Rect {
    val size = space.penButton
    if (spot != null) return Rect(penSpotCenter(spot, space) - Offset(size / 2f, size / 2f), Size(size, size))
    val left = if (edge == TrayEdge.LEFT) PEN_BUTTON_GAP else space.width - size - PEN_BUTTON_GAP
    val top = if (edge == TrayEdge.TOP) {
        space.top + PEN_BUTTON_GAP
    } else {
        space.height - space.bottom - size - PEN_BUTTON_GAP
    }
    return Rect(Offset(left, top), Size(size, size))
}

/** From a fine tip to a broad highlighter; always inside the ring around it. */
internal fun sizeDotDiameter(thickness: Float): Float = (3f + 4f * kotlin.math.sqrt(thickness.coerceAtLeast(0f))).coerceAtMost(20f)

internal fun isNearTray(pen: Offset, tray: Rect): Boolean = tray.inflate(YIELD_DISTANCE).contains(pen)

/** Puts a panel at [button], but clear of the whole [tray], away from the edge that is docked to. */
internal fun placeTrayPanel(
    button: Rect,
    tray: Rect,
    panel: Size,
    space: TraySpace,
    edge: TrayEdge,
): TrayPanelPlacement {
    val x = when (edge) {
        TrayEdge.LEFT -> tray.right + PANEL_SIDE_GAP
        TrayEdge.RIGHT -> tray.left - panel.width - PANEL_SIDE_GAP
        else -> button.center.x - panel.width / 2f
    }
    val y = when (edge) {
        TrayEdge.BOTTOM -> tray.top - panel.height - PANEL_GAP
        TrayEdge.TOP -> tray.bottom + PANEL_GAP
        else -> button.center.y - panel.height / 2f
    }
    val offset = Offset(
        x.coerceIn(PANEL_MARGIN, (space.width - panel.width - PANEL_MARGIN).coerceAtLeast(PANEL_MARGIN)),
        y.coerceIn(PANEL_MARGIN, (space.height - panel.height - PANEL_MARGIN).coerceAtLeast(PANEL_MARGIN)),
    )
    return TrayPanelPlacement(offset, button.center - offset)
}

/**
 * Room, in dp, for others to keep clear of the tray: bars docked at the [top] and [bottom], controls
 * floating over the lower middle ([overlays]), and the end of a document while [scroll]ing.
 */
@Immutable
internal data class TrayRoom(
    val top: Float = 0f,
    val bottom: Float = 0f,
    val overlays: Float = 0f,
    val scroll: Float = 0f,
)

internal fun trayRoom(space: TraySpace, wanted: TrayEdge, isFolded: Boolean): TrayRoom {
    val edge = trayEdgeFor(wanted, space)
    val tray = trayGeometry(space, edge, trayTools(space.isSmall, InkType.PEN, null), favouriteCount = 1).bounds.height + EDGE_GAP
    val button = space.penButton + PEN_BUTTON_GAP
    val open = if (isFolded) 0f else tray
    // The pen button sits in the corner, which only narrow screens need for the controls.
    val buttonBelow = if (isFolded && edge != TrayEdge.TOP && space.isSmall) button else 0f
    return TrayRoom(
        top = if (edge == TrayEdge.TOP) open else 0f,
        bottom = if (edge == TrayEdge.BOTTOM && !isFolded) open else buttonBelow,
        overlays = if (edge == TrayEdge.BOTTOM && !isFolded) open else buttonBelow,
        scroll = if (edge == TrayEdge.BOTTOM) tray else 0f,
    )
}
