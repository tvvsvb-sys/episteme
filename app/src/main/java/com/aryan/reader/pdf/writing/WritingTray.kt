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

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Spacer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.aryan.reader.R
import com.aryan.reader.pdf.InkType
import com.aryan.reader.ui.theme.EpistemeColors
import com.aryan.reader.ui.theme.EpistemeDesign
import com.aryan.reader.ui.theme.EpistemeMotion
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * The floating pen tray with its panels, laid over the whole reader area. Only the tray, the pen
 * button and an open panel take touches; everything around them stays the page's.
 *
 * [topInset] and [bottomInset] are taken by the reader's bars and the system's.
 */
@Composable
internal fun WritingTray(
    model: WritingTrayModel,
    actions: WritingTrayActions,
    state: WritingTrayState,
    modifier: Modifier = Modifier,
    topInset: Dp = 0.dp,
    bottomInset: Dp = 0.dp,
) {
    EpistemeDesign {
        BoxWithConstraints(modifier.fillMaxSize()) {
            val space = TraySpace(maxWidth.value, maxHeight.value, topInset.value, bottomInset.value)
            val guest = trayGuest(space.isSmall, model.tool, state.guest)
            SideEffect { state.guest = guest }
            val tools = trayTools(space.isSmall, model.tool, guest, model.hiddenTools)
            val geometry = remember(space, model.edge, tools, model.favourites.size) {
                trayGeometry(space, model.edge, tools, model.favourites.size)
            }
            val glide = rememberTrayGlide(geometry, space)
            SideEffect { glide.lead = TrayItem.Tool(model.tool) }
            val shyness = rememberShyness(state)
            val fold = rememberFold(model.isFolded)
            TrackOccupiedArea(state, geometry, space, model.isFolded)

            if (fold.isTrayVisible.value) {
                TrayBody(model, actions, state, space, geometry, glide, shyness, fold)
            }
            if (fold.isButtonVisible.value) {
                PenButton(model, actions, state, space, penButtonBounds(space, geometry.edge, state.penSpot), shyness, fold)
            }
            WritingPanels(model, actions, state, geometry, space)
        }
    }
    BackHandler(enabled = state.panel != null) { state.panel = null }
}

@Composable
private fun rememberTrayGlide(geometry: TrayGeometry, space: TraySpace): TrayGlide {
    val spring = EpistemeDesign.motion.spring<Float>(EpistemeMotion.Move)
    val glide = remember { TrayGlide(geometry) }
    val screen = Size(space.width, space.height)
    var lastScreen by remember { mutableStateOf(screen) }
    LaunchedEffect(geometry) {
        // A turned or resized screen has no old place to glide from.
        if (screen == lastScreen) {
            glide.glideTo(geometry, spring)
        } else {
            lastScreen = screen
            glide.jumpTo(geometry)
        }
    }
    return glide
}

@Composable
private fun TrackOccupiedArea(state: WritingTrayState, geometry: TrayGeometry, space: TraySpace, isFolded: Boolean) {
    val density = LocalDensity.current.density
    SideEffect {
        state.occupied = if (isFolded) penButtonBounds(space, geometry.edge, state.penSpot) else geometry.bounds
        state.isNear = { pen, area -> isNearTray(pen / density, area) }
    }
}

/** How the tray keeps out of the way of writing. */
private class Shyness {
    val alpha = Animatable(1f)

    /** 0 is in place, 1 is moved aside. */
    val aside = Animatable(0f)
}

@Composable
private fun rememberShyness(state: WritingTrayState): Shyness {
    val shyness = remember { Shyness() }
    val motion = EpistemeDesign.motion
    LaunchedEffect(state.isWriting, state.isAside) {
        val alpha = when {
            state.isAside -> 0f
            state.isWriting -> EpistemeMotion.WritingAlpha
            else -> 1f
        }
        val millis = if (state.isWriting) EpistemeMotion.WritingFadeMillis else EpistemeMotion.WritingReturnMillis
        launch { shyness.alpha.animateTo(alpha, motion.eased(millis)) }
        shyness.aside.animateTo(if (state.isAside) 1f else 0f, motion.spring(EpistemeMotion.Move))
    }
    LaunchedEffect(state.isStroking, state.isWriting) {
        if (state.isStroking || !state.isWriting) return@LaunchedEffect
        delay(EpistemeMotion.WritingReturnDelayMillis)
        state.comeBack()
    }
    return shyness
}

/** 0 is the open tray, 1 is the pen button. */
private class Fold(val progress: Animatable<Float, *>, val isTrayVisible: State<Boolean>, val isButtonVisible: State<Boolean>)

@Composable
private fun rememberFold(isFolded: Boolean): Fold {
    val motion = EpistemeDesign.motion
    val progress = remember { Animatable(if (isFolded) 1f else 0f) }
    LaunchedEffect(isFolded) { progress.animateTo(if (isFolded) 1f else 0f, motion.eased(EpistemeMotion.FoldMillis)) }
    return remember {
        Fold(
            progress,
            derivedStateOf { progress.value < 0.985f },
            derivedStateOf { progress.value >= 0.4f },
        )
    }
}

/** Room around the tray for its shadow and the raised pen, which a fading layer would cut off. */
private const val TRAY_BLEED = 44f

@Composable
private fun TrayBody(
    model: WritingTrayModel,
    actions: WritingTrayActions,
    state: WritingTrayState,
    space: TraySpace,
    geometry: TrayGeometry,
    glide: TrayGlide,
    shyness: Shyness,
    fold: Fold,
) {
    val colors = EpistemeDesign.colors
    val area = geometry.bounds.inflate(TRAY_BLEED)
    val penButton = penButtonBounds(space, geometry.edge, state.penSpot)
    val takesTouch = !model.isFolded && !state.isAside
    Layout(
        content = {
            Box(Modifier.layoutId(TrayBackground).blockTouches(takesTouch))
            geometry.slots.keys.forEach { item ->
                key(item) {
                    Box(Modifier.layoutId(item).graphicsLayer { alpha = glide.now().alphaOf(item) }) {
                        TrayItemContent(item, model, actions, state, space, glide, takesTouch)
                    }
                }
            }
        },
        modifier = Modifier
            .testTag("WritingTray")
            .semantics { isTraversalGroup = true }
            .placedAt(area)
            .graphicsLayer {
                val folded = fold.progress.value
                alpha = minOf(((1f - folded) * 5f).coerceIn(0f, 1f), shyness.alpha.value)
                scaleX = 1f - folded * 0.74f
                scaleY = scaleX
                val pivot = penButton.center - area.topLeft
                transformOrigin = TransformOrigin(pivot.x / area.width, pivot.y / area.height)
                val step = geometry.edge.direction * (shyness.aside.value * 34.dp.toPx())
                translationX = step.x
                translationY = step.y
            }
            .drawBehind { drawTrayPanel(glide, geometry, area, colors) },
    ) { measurables, constraints ->
        val placeables = measurables.map { measurable ->
            val slot = geometry.slots[measurable.layoutId]?.size ?: geometry.bounds.size
            measurable.layoutId to measurable.measure(
                Constraints.fixed(slot.width.dp.roundToPx(), slot.height.dp.roundToPx())
            )
        }
        layout(constraints.maxWidth, constraints.maxHeight) {
            val shown = glide.now()
            placeables.forEach { (id, placeable) ->
                val center = shown.centers[id]
                    ?: if (id == TrayBackground) shown.bounds.center
                    else shown.bounds.center + (geometry.shownCenter(id) - geometry.bounds.center)
                val x = (center.x - area.left).dp.toPx() - placeable.width / 2f
                val y = (center.y - area.top).dp.toPx() - placeable.height / 2f
                placeable.place(x.roundToInt(), y.roundToInt())
            }
        }
    }
}

private object TrayBackground

private fun TrayGeometry.shownCenter(id: Any?): Offset = bounds.topLeft + (slots[id]?.center ?: Offset.Zero)

/** The page is under the tray; without this it would be written on through the gaps. */
internal fun Modifier.blockTouches(isActive: Boolean = true): Modifier =
    if (isActive) pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent() } } else this

/** Gives exactly [area] of the parent, in dp, to the content. */
internal fun Modifier.placedAt(area: Rect): Modifier = this.then(
    Modifier.layout { measurable, constraints ->
        val placeable = measurable.measure(Constraints.fixed(area.width.dp.roundToPx(), area.height.dp.roundToPx()))
        layout(constraints.maxWidth, constraints.maxHeight) {
            placeable.place(IntOffset(area.left.dp.roundToPx(), area.top.dp.roundToPx()))
        }
    }
)

private fun DrawScope.drawTrayPanel(
    glide: TrayGlide,
    geometry: TrayGeometry,
    area: Rect,
    colors: EpistemeColors,
) {
    val shown = glide.now()
    fun Rect.toPx() = Rect(left.dp.toPx(), top.dp.toPx(), right.dp.toPx(), bottom.dp.toPx())
    val panel = shown.bounds.translate(-area.topLeft)
    drawFloatingPanel(panel.toPx(), 28.dp, colors.panel, colors)
    val shift = shown.bounds.center - geometry.bounds.center + geometry.bounds.topLeft - area.topLeft
    // Halfway they would lie outside the panel, so they come last.
    val dividerAlpha = ((glide.settled() - 0.7f) / 0.3f).coerceIn(0f, 1f)
    geometry.dividers.forEach { divider ->
        val line = divider.translate(shift).toPx()
        drawRect(colors.line, line.topLeft, line.size, alpha = dividerAlpha)
    }
}

@Composable
private fun TrayItemContent(
    item: TrayItem,
    model: WritingTrayModel,
    actions: WritingTrayActions,
    state: WritingTrayState,
    space: TraySpace,
    glide: TrayGlide,
    takesTouch: Boolean,
) {
    when (item) {
        TrayItem.Undo -> TrayButton(WritingIcon.UNDO, R.string.content_desc_undo, takesTouch, model.canUndo) {
            state.panel = null
            actions.undo()
        }
        TrayItem.Redo -> TrayButton(WritingIcon.REDO, R.string.content_desc_redo, takesTouch, model.canRedo) {
            state.panel = null
            actions.redo()
        }
        is TrayItem.Tool -> TrayTool(item.type, model, glide, takesTouch) {
            if (item.type != model.tool) {
                state.panel = null
                actions.pickTool(item.type)
            } else if (item.type.hasOptions) {
                state.toggle(WritingPanel.TOOL)
            }
        }
        TrayItem.Size -> TraySize(model, takesTouch, isOpen = state.panel == WritingPanel.TOOL) { state.toggle(WritingPanel.TOOL) }
        TrayItem.AllPens -> TrayButton(
            WritingIcon.ALL_PENS, R.string.writing_all_pens, takesTouch, isOpen = state.panel == WritingPanel.ALL_PENS,
        ) { state.toggle(WritingPanel.ALL_PENS) }
        TrayItem.Favourites -> FavouriteStrip(model, isColumn = model.edge.isSide && space.hasRoomForSides, takesTouch) {
            state.panel = null
            actions.pickFavourite(it)
        }
        TrayItem.Settings -> TrayButton(
            WritingIcon.SETTINGS, R.string.writing_settings, takesTouch, isOpen = state.panel == WritingPanel.SETTINGS,
        ) { state.toggle(WritingPanel.SETTINGS) }
        TrayItem.Grip -> TrayGrip(actions, state, space, glide, takesTouch)
        TrayItem.Fold -> TrayButton(WritingIcon.FOLD, R.string.writing_tray_fold, takesTouch, turn = { glide.now().pose.turn }) {
            state.panel = null
            actions.fold(true)
        }
    }
}

/** A dot as thick and in the colour the chosen pen writes, so its size is always in sight. */
@Composable
private fun TraySize(model: WritingTrayModel, takesTouch: Boolean, isOpen: Boolean, onClick: () -> Unit) {
    val colors = EpistemeDesign.colors
    val motion = EpistemeDesign.motion
    val description = stringResource(R.string.writing_size_and_color)
    val isEnabled = model.tool.hasOptions
    val look = model.look
    val size by animateFloatAsState(sizeDotDiameter(look.width * WIDTH_UNITS_PER_PAGE), motion.eased(140), label = "size")
    val fill by animateColorAsState(if (isOpen) colors.fill else colors.fill.copy(alpha = 0f), motion.eased(140), label = "open")
    Canvas(
        Modifier
            .fillMaxSize()
            .semantics { contentDescription = description }
            .then(if (takesTouch) Modifier.softClick(24.dp, isEnabled, onClick = onClick) else Modifier),
    ) {
        drawCircle(fill, 24.dp.toPx())
        val alpha = if (isEnabled) 1f else 0.42f
        drawCircle(colors.ink, 13.dp.toPx(), alpha = alpha, style = Stroke(2.dp.toPx()))
        val ink = if (model.tool == InkType.ERASER) colors.inkSoft else look.color.copy(alpha = 1f)
        drawCircle(ink, size.dp.toPx() / 2f, alpha = alpha)
    }
}

/** Text has its own bar, and the lasso shows its actions at the selection. */
internal val InkType.hasOptions: Boolean get() = this != InkType.SELECT && this != InkType.TEXT

@Composable
private fun TrayButton(
    icon: WritingIcon,
    label: Int,
    takesTouch: Boolean,
    isEnabled: Boolean = true,
    isOpen: Boolean = false,
    modifier: Modifier = Modifier,
    turn: () -> Float = { 0f },
    onClick: () -> Unit,
) {
    val description = stringResource(label)
    val fill by animateColorAsState(
        if (isOpen) EpistemeDesign.colors.fill else EpistemeDesign.colors.fill.copy(alpha = 0f),
        EpistemeDesign.motion.eased(140),
        label = "open",
    )
    val alpha by animateFloatAsState(if (isEnabled) 1f else 0.42f, EpistemeDesign.motion.eased(200), label = "enabled")
    Box(
        modifier
            .fillMaxSize()
            .semantics { contentDescription = description }
            .then(if (takesTouch) Modifier.softClick(24.dp, isEnabled, onClick = onClick) else Modifier)
            .drawBehind { drawCircle(fill, 24.dp.toPx()) },
        contentAlignment = Alignment.Center,
    ) {
        WritingIconImage(
            icon,
            Modifier.size(23.dp).graphicsLayer {
                this.alpha = alpha
                rotationZ = turn()
            },
        )
    }
}

@Composable
private fun TrayTool(tool: InkType, model: WritingTrayModel, glide: TrayGlide, takesTouch: Boolean, onClick: () -> Unit) {
    val colors = EpistemeDesign.colors
    val description = stringResource(tool.label)
    val rise = animateFloatAsState(
        if (tool == model.tool) 1f else 0f, EpistemeDesign.motion.spring(EpistemeMotion.PenRise), label = "rise",
    )
    val look = model.looks.getValue(tool)
    val art = PenArtColors(look.color.copy(alpha = 1f), bandLineWidth(tool, look), colors)
    Canvas(
        Modifier
            .fillMaxSize()
            .semantics {
                contentDescription = description
                selected = tool == model.tool
            }
            .then(if (takesTouch) Modifier.softClick(14.dp, onClick = onClick) else Modifier),
    ) {
        val shown = glide.now()
        val pose = shown.poseOf(TrayItem.Tool(tool))
        drawTrayTool(tool, art, colors.accent, rise.value, pose.turn, pose.side)
    }
}

@Composable
private fun TrayGrip(
    actions: WritingTrayActions,
    state: WritingTrayState,
    space: TraySpace,
    glide: TrayGlide,
    takesTouch: Boolean,
) {
    val scope = rememberCoroutineScope()
    val spring = EpistemeDesign.motion.spring<Float>(EpistemeMotion.Move)
    val currentSpace by rememberUpdatedState(space)
    val currentActions by rememberUpdatedState(actions)
    val moves = edgeActions(space) { currentActions.moveTo(it) }

    fun drop() {
        val grip = glide.now().centers.getValue(TrayItem.Grip)
        val edge = nearestTrayEdge(grip, currentSpace)
        // Dropped where it came from, no new place will be announced.
        if (edge == glide.target.edge) scope.launch { glide.glideTo(glide.target, spring) } else currentActions.moveTo(edge)
    }
    TrayButton(
        WritingIcon.GRIP,
        R.string.writing_tray_handle,
        takesTouch,
        modifier = Modifier
            .semantics { customActions = moves }
            .then(
                if (!takesTouch) Modifier else Modifier.pointerInput(Unit) {
                    detectDragGestures(
                        onDragStart = { state.panel = null },
                        onDragEnd = ::drop,
                        onDragCancel = { scope.launch { glide.glideTo(glide.target, spring) } },
                    ) { change, amount ->
                        change.consume()
                        glide.drag += amount / density
                    }
                }
            ),
        turn = { if (glide.now().pose.side > 0.5f) 90f else 0f },
    ) { currentActions.fold(true) }
}

@Composable
private fun edgeActions(space: TraySpace, moveTo: (TrayEdge) -> Unit): List<CustomAccessibilityAction> =
    TrayEdge.entries.filter { trayEdgeFor(it, space) == it }.map { edge ->
        val label = when (edge) {
            TrayEdge.TOP -> R.string.writing_tray_move_top
            TrayEdge.BOTTOM -> R.string.writing_tray_move_bottom
            TrayEdge.LEFT -> R.string.writing_tray_move_left
            TrayEdge.RIGHT -> R.string.writing_tray_move_right
        }
        CustomAccessibilityAction(stringResource(label)) {
            moveTo(edge)
            true
        }
    }

@Composable
private fun PenButton(
    model: WritingTrayModel,
    actions: WritingTrayActions,
    state: WritingTrayState,
    space: TraySpace,
    bounds: Rect,
    shyness: Shyness,
    fold: Fold,
) {
    val colors = EpistemeDesign.colors
    val description = stringResource(R.string.writing_tray_show)
    val art = PenArtColors(model.look.color.copy(alpha = 1f), bandLineWidth(model.tool, model.look), colors)
    val takesTouch = model.isFolded && !state.isAside
    val density = LocalDensity.current.density
    val haptics = LocalHapticFeedback.current
    val currentSpace by rememberUpdatedState(space)
    // The button moves under the finger, so the finger is followed in the area that stands still.
    val area = remember { arrayOfNulls<LayoutCoordinates>(1) }
    val button = remember { arrayOfNulls<LayoutCoordinates>(1) }
    fun follow(position: Offset) {
        val still = area[0]?.takeIf { it.isAttached } ?: return
        val moving = button[0]?.takeIf { it.isAttached } ?: return
        state.penSpot = penSpotAt(still.localPositionOf(moving, position) / density, currentSpace)
    }
    Spacer(Modifier.fillMaxSize().onGloballyPositioned { area[0] = it })
    Box(
        Modifier
            .testTag("WritingPenButton")
            .placedAt(bounds.inflate(TRAY_BLEED))
            .graphicsLayer {
                alpha = minOf(((fold.progress.value - 0.4f) * 2.5f).coerceIn(0f, 1f), shyness.alpha.value)
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(
            Modifier
                .size(bounds.width.dp)
                .onGloballyPositioned { button[0] = it }
                .semantics { contentDescription = description }
                .then(
                    if (!takesTouch) Modifier else Modifier.pointerInput(Unit) {
                        detectDragGesturesAfterLongPress(
                            onDragStart = { haptics.performHapticFeedback(HapticFeedbackType.LongPress) },
                            onDragEnd = { state.penSpot?.let(state.onPenSpot) },
                            onDragCancel = { state.penSpot?.let(state.onPenSpot) },
                        ) { change, _ ->
                            change.consume()
                            follow(change.position)
                        }
                    }
                )
                .then(if (takesTouch) Modifier.softClick(bounds.width.dp / 2, role = Role.Button) { actions.fold(false) } else Modifier)
                .floatingPanel(bounds.width.dp / 2) { it.panel }
                .clip(CircleShape),
        ) {
            // Drawn for a button of 56 dp.
            val unit = size.width / 56f
            val pen = Rect(Offset(12f * unit, 9f * unit), Size(32f * unit, 67f * unit))
            rotate(18f, pen.center) { drawPenArt(model.tool, art, pen.topLeft, pen.size) }
        }
    }
}
