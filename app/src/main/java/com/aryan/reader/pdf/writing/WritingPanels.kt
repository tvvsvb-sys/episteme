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

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.aryan.reader.R
import com.aryan.reader.pdf.InkType
import com.aryan.reader.pdf.toSharedPdfInkTool
import com.aryan.reader.shared.pdf.SharedPdfEraserMode
import com.aryan.reader.shared.pdf.SharedPdfPressureSensitivity
import com.aryan.reader.shared.pdf.sharedPdfStrokeWidthRange
import com.aryan.reader.shared.ui.SharedHsvColorPickerDialog
import com.aryan.reader.ui.theme.EpistemeDesign
import com.aryan.reader.ui.theme.EpistemeMotion
import com.aryan.reader.ui.theme.EpistemeShapes
import kotlin.math.roundToInt

/** The panels of the tray. Each grows out of its button and shrinks back into it. */
@Composable
internal fun WritingPanels(
    model: WritingTrayModel,
    actions: WritingTrayActions,
    state: WritingTrayState,
    geometry: TrayGeometry,
    space: TraySpace,
) {
    fun buttonOf(item: TrayItem): Rect = geometry.slots[item]?.translate(geometry.bounds.topLeft) ?: geometry.bounds

    // Remembered, so that a panel keeps its pen while it closes for another one.
    var optionsTool by remember { mutableStateOf(model.tool) }
    if (state.panel == WritingPanel.TOOL && model.tool.hasOptions) optionsTool = model.tool

    val toolTitle = stringResource(optionsTool.label)
    PanelHost(state.panel == WritingPanel.TOOL, toolTitle, 328, buttonOf(TrayItem.Tool(optionsTool)), geometry, space) {
        ToolOptions(optionsTool, model, actions)
    }
    val allPens = stringResource(R.string.writing_all_pens)
    PanelHost(state.panel == WritingPanel.ALL_PENS, allPens, 590, buttonOf(TrayItem.AllPens), geometry, space) {
        AllPens(model, columns = if (space.isSmall) 3 else 5) {
            state.panel = null
            actions.pickTool(it)
        }
        if (space.isSmall && model.extras != null) {
            Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                WideButton(stringResource(R.string.writing_ruler), Modifier.weight(1f)) {
                    if (model.extras.isRulerShown) state.panel = WritingPanel.RULER else {
                        state.panel = null
                        actions.showRuler(true)
                    }
                }
                WideButton(stringResource(R.string.writing_tape), Modifier.weight(1f)) {
                    state.panel = null
                    actions.takeTape()
                }
            }
        }
    }
    val settings = stringResource(R.string.writing_settings)
    PanelHost(state.panel == WritingPanel.SETTINGS, settings, 328, buttonOf(TrayItem.Settings), geometry, space) {
        WritingSettingsPanel(model.settings, actions::changeSettings)
    }
    val extras = model.extras ?: return
    val ruler = stringResource(R.string.writing_ruler)
    PanelHost(state.panel == WritingPanel.RULER, ruler, 328, buttonOf(TrayItem.Ruler), geometry, space) {
        RulerPanel(extras.rulerAngle, actions::turnRuler) {
            state.panel = null
            actions.showRuler(false)
        }
    }
    val tape = stringResource(R.string.writing_tape)
    PanelHost(state.panel == WritingPanel.TAPE, tape, 328, buttonOf(TrayItem.Tape), geometry, space) {
        TapePanel(extras.tape, actions::changeTape)
    }
}

@Composable
private fun PanelHost(
    isOpen: Boolean,
    title: String,
    width: Int,
    button: Rect,
    tray: TrayGeometry,
    space: TraySpace,
    content: @Composable () -> Unit,
) {
    val motion = EpistemeDesign.motion
    val progress = remember { Animatable(0f) }
    var isShown by remember { mutableStateOf(false) }
    LaunchedEffect(isOpen) {
        if (isOpen) {
            isShown = true
            progress.animateTo(1f, motion.eased(EpistemeMotion.PopoverOpenMillis))
        } else {
            progress.animateTo(0f, motion.eased(EpistemeMotion.PopoverCloseMillis))
            isShown = false
        }
    }
    if (!isShown) return
    Column(
        Modifier
            .testTag("WritingPanel")
            .panelPlacement(width, button, tray, space) { progress.value }
            .semantics { paneTitle = title }
            .blockTouches(isOpen)
            .floatingPanel(24.dp) { it.solid }
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
    ) { content() }
}

private fun Modifier.panelPlacement(
    width: Int,
    button: Rect,
    tray: TrayGeometry,
    space: TraySpace,
    progress: () -> Float,
): Modifier = layout { measurable, constraints ->
    val limits = Constraints(
        minWidth = 0,
        maxWidth = minOf(width.toFloat(), space.width - 16f).dp.roundToPx(),
        minHeight = 0,
        maxHeight = (space.height - 90f).coerceAtLeast(120f).dp.roundToPx(),
    )
    val placeable = measurable.measure(limits)
    val size = Size(placeable.width / density, placeable.height / density)
    val place = placeTrayPanel(button, tray.bounds, size, space, tray.edge)
    layout(constraints.maxWidth, constraints.maxHeight) {
        placeable.placeWithLayer(IntOffset(place.offset.x.dp.roundToPx(), place.offset.y.dp.roundToPx())) {
            val shown = progress()
            alpha = (shown * 6f).coerceIn(0f, 1f)
            scaleX = EpistemeMotion.PopoverFromScale + (1f - EpistemeMotion.PopoverFromScale) * shown
            scaleY = scaleX
            transformOrigin = TransformOrigin(place.origin.x / size.width, place.origin.y / size.height)
        }
    }
}

@Composable
internal fun PanelHeading(text: String, modifier: Modifier = Modifier) {
    WritingText(text, modifier.padding(bottom = 10.dp).semantics { heading() }, EpistemeDesign.type.heading)
}

@Composable
private fun ToolOptions(tool: InkType, model: WritingTrayModel, actions: WritingTrayActions) {
    val look = model.looks.getValue(tool)
    PanelHeading(stringResource(tool.label))
    if (tool == InkType.ERASER) {
        ChoiceBar(SharedPdfEraserMode.entries, model.eraserMode, { it.label }, onSelect = actions::changeEraser)
    } else {
        StrokePreview(tool, look, Modifier.fillMaxWidth().height(64.dp))
    }
    Spacer(Modifier.height(8.dp))
    ThicknessSlider(tool, look) { actions.changeLook(tool, look.copy(width = it)) }
    if (tool.isHighlighter) {
        val percent = (look.color.inkOpacity(tool) * 100f).roundToInt()
        SliderRow(stringResource(R.string.perception_lines_opacity), percent.toFloat(), 20f..100f, 5f, "$percent%") {
            actions.changeLook(tool, look.copy(color = look.color.withInkOpacity(tool, it / 100f)))
        }
    }
    if (tool == InkType.ERASER) return
    ColorGrid(tool.colorChoices(), look.color) { actions.changeLook(tool, look.copy(color = it.withInkOpacity(tool, look.color.inkOpacity(tool)))) }
    if (tool.isHighlighter) {
        SwitchRow(R.string.writing_straight_lines, model.keepsHighlighterStraight, actions::changeStraightHighlighter)
    }
    val isFavourite = favouriteMatching(model.favourites, tool, look) != null
    val name = stringResource(tool.label)
    WideButton(
        stringResource(if (isFavourite) R.string.tts_remove_favorite else R.string.tts_add_favorite),
        Modifier.padding(top = 8.dp),
    ) { actions.toggleFavourite(name) }
}

@Composable
private fun ThicknessSlider(tool: InkType, look: ToolLook, onChange: (Float) -> Unit) {
    val range = tool.toSharedPdfInkTool().sharedPdfStrokeWidthRange()
    val step = if (tool.isPen && !tool.isHighlighter) 0.2f else 1f
    val units = look.width * WIDTH_UNITS_PER_PAGE
    SliderRow(
        label = stringResource(R.string.writing_thickness),
        value = units,
        range = range.start * WIDTH_UNITS_PER_PAGE..range.endInclusive * WIDTH_UNITS_PER_PAGE,
        step = step,
        valueText = formatThickness(units),
    ) { onChange(it / WIDTH_UNITS_PER_PAGE) }
}

private const val SWATCHES_PER_ROW = 6

@Composable
internal fun ColorGrid(choices: List<WritingColor>, current: Color, onPick: (Color) -> Unit) {
    val selected = current.copy(alpha = 1f)
    var isPicking by remember { mutableStateOf(false) }
    Column(Modifier.padding(vertical = 4.dp)) {
        (choices + null).chunked(SWATCHES_PER_ROW).forEach { row ->
            Row {
                row.forEach { choice ->
                    if (choice != null) {
                        val isSelected = choice.color.toArgb() == selected.toArgb()
                        Swatch(stringResource(choice.label), isSelected, { choice.color }) { onPick(choice.color) }
                    } else {
                        val isOwn = choices.none { it.color.toArgb() == selected.toArgb() }
                        Swatch(stringResource(R.string.writing_own_color), isOwn, { null }) { isPicking = true }
                    }
                }
            }
        }
    }
    if (isPicking) {
        SharedHsvColorPickerDialog(
            initialColor = selected,
            title = stringResource(R.string.writing_own_color),
            onDismiss = { isPicking = false },
            onSave = {
                isPicking = false
                onPick(it)
            },
        )
    }
}

private val rainbow = listOf(0xFFD8453B, 0xFFE2B43A, 0xFF3F9D5F, 0xFF3B86D0, 0xFF8757C0, 0xFFD8453B).map { Color(it) }

/** A null [color] is the wheel that opens the colour picker. */
@Composable
private fun Swatch(label: String, isSelected: Boolean, color: () -> Color?, onClick: () -> Unit) {
    val colors = EpistemeDesign.colors
    Canvas(
        Modifier
            .size(48.dp)
            .semantics {
                contentDescription = label
                selected = isSelected
            }
            .softClick(24.dp, onClick = onClick),
    ) {
        val radius = 17.dp.toPx()
        val fill = color()
        if (fill == null) drawCircle(Brush.sweepGradient(rainbow, center), radius) else drawCircle(fill, radius)
        drawCircle(colors.edge, radius - 0.75.dp.toPx(), style = Stroke(1.5.dp.toPx()))
        if (isSelected) drawCircle(colors.accent, 20.5.dp.toPx(), style = Stroke(3.dp.toPx()))
    }
}

@Composable
private fun AllPens(model: WritingTrayModel, columns: Int, onPick: (InkType) -> Unit) {
    PanelHeading(stringResource(R.string.writing_all_pens))
    WritingHint(stringResource(R.string.writing_all_pens_hint), Modifier.padding(bottom = 12.dp))
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        writingPens.chunked(columns).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { pen ->
                    ShelfPen(pen, model.looks.getValue(pen), pen == model.tool && !model.isTapeInHand, Modifier.weight(1f)) { onPick(pen) }
                }
                repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun ShelfPen(pen: InkType, look: ToolLook, isSelected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val colors = EpistemeDesign.colors
    val art = PenArtColors(look.color.copy(alpha = 1f), bandLineWidth(pen, look), colors)
    val border = if (isSelected) Modifier.border(3.dp, colors.accent, EpistemeShapes.card) else Modifier
    Column(
        modifier
            .semantics(mergeDescendants = true) { selected = isSelected }
            .softClick(16.dp, onClick = onClick)
            .background(colors.fill, EpistemeShapes.card)
            .then(border)
            .padding(horizontal = 4.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Canvas(Modifier.size(40.dp, 66.dp)) { drawPenArt(pen, art, Offset.Zero, size) }
        StrokePreview(pen, look, Modifier.width(90.dp).height(32.dp))
        Box(Modifier.heightIn(min = 38.dp), contentAlignment = Alignment.Center) {
            WritingText(stringResource(pen.label), style = EpistemeDesign.type.label, align = TextAlign.Center)
        }
    }
}

private val SharedPdfPressureSensitivity.label: Int
    get() = when (this) {
        SharedPdfPressureSensitivity.LIGHT -> R.string.writing_pressure_light
        SharedPdfPressureSensitivity.NORMAL -> R.string.writing_pressure_normal
        SharedPdfPressureSensitivity.FIRM -> R.string.writing_pressure_firm
    }

@Composable
private fun WritingSettingsPanel(settings: WritingSettings, onChange: (WritingSettings) -> Unit) {
    PanelHeading(stringResource(R.string.writing_settings_heading))
    SwitchRow(R.string.writing_sounds, settings.soundsOn) { onChange(settings.copy(soundsOn = it)) }
    if (settings.soundsOn) {
        val percent = (settings.volume * 100f).roundToInt()
        SliderRow(stringResource(R.string.writing_sounds_volume), percent.toFloat(), 0f..100f, 5f, "$percent%") {
            onChange(settings.copy(volume = it / 100f))
        }
    }
    SwitchRow(R.string.writing_with_finger, settings.fingersWrite) { onChange(settings.copy(fingersWrite = it)) }
    WritingHint(
        stringResource(
            if (settings.fingersWrite) R.string.writing_with_finger_on_hint else R.string.writing_with_finger_off_hint
        ),
        Modifier.padding(bottom = 14.dp),
    )
    PanelHeading(stringResource(R.string.writing_pressure))
    ChoiceBar(SharedPdfPressureSensitivity.entries, settings.pressure, { it.label }) { onChange(settings.copy(pressure = it)) }
    WritingHint(stringResource(R.string.writing_pressure_hint), Modifier.padding(top = 8.dp))
}
