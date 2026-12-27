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

import android.graphics.Paint as NativePaint
import androidx.annotation.StringRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.changedToDownIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.aryan.reader.ui.theme.EpistemeColors
import com.aryan.reader.ui.theme.EpistemeDesign
import com.aryan.reader.ui.theme.EpistemeMotion
import com.aryan.reader.ui.theme.EpistemeShapes
import kotlin.math.roundToInt

/** A floating panel: soft shadow, near-opaque fill and a hairline edge. */
internal fun DrawScope.drawFloatingPanel(bounds: Rect, corner: Dp, fill: Color, colors: EpistemeColors) {
    val radius = CornerRadius(corner.toPx())
    val outline = Path().apply { addRoundRect(RoundRect(bounds, radius)) }
    // Only outside the panel, or the shadow would grey its translucent fill.
    clipPath(outline, ClipOp.Difference) {
        drawPanelShadow(bounds, corner, if (colors.isDark) 0.45f else 0.2f, blur = 28.dp, drop = 10.dp, colors)
        drawPanelShadow(bounds, corner, if (colors.isDark) 0.35f else 0.14f, blur = 2.dp, drop = 1.dp, colors)
    }
    drawPath(outline, fill)
    val hairline = 1.dp.toPx()
    drawRoundRect(
        color = colors.edge,
        topLeft = bounds.topLeft + Offset(hairline / 2f, hairline / 2f),
        size = Size(bounds.width - hairline, bounds.height - hairline),
        cornerRadius = radius,
        style = Stroke(hairline),
    )
}

private fun DrawScope.drawPanelShadow(bounds: Rect, corner: Dp, alpha: Float, blur: Dp, drop: Dp, colors: EpistemeColors) {
    drawIntoCanvas { canvas ->
        val paint = NativePaint(NativePaint.ANTI_ALIAS_FLAG).apply {
            color = Color.Transparent.toArgb()
            setShadowLayer(blur.toPx() / 2f, 0f, drop.toPx(), colors.shadow.copy(alpha = alpha).toArgb())
        }
        val r = corner.toPx()
        canvas.nativeCanvas.drawRoundRect(bounds.left, bounds.top, bounds.right, bounds.bottom, r, r, paint)
    }
}

internal fun Modifier.floatingPanel(corner: Dp, fill: (EpistemeColors) -> Color): Modifier = composed {
    val colors = EpistemeDesign.colors
    drawBehind { drawFloatingPanel(Rect(Offset.Zero, size), corner, fill(colors), colors) }
}

/** Shrinks a little while pressed, and shows an outline while a keyboard has it in focus. */
internal fun Modifier.pressFeedback(source: InteractionSource, corner: Dp): Modifier = composed {
    val pressed by source.collectIsPressedAsState()
    val focused by source.collectIsFocusedAsState()
    val scale by animateFloatAsState(
        if (pressed) EpistemeMotion.PressScale else 1f,
        EpistemeDesign.motion.eased(EpistemeMotion.PressMillis),
        label = "press",
    )
    val accent = EpistemeDesign.colors.accent
    graphicsLayer {
        scaleX = scale
        scaleY = scale
    }.drawWithContent {
        drawContent()
        if (focused) drawRoundRect(accent, cornerRadius = CornerRadius(corner.toPx()), style = Stroke(3.dp.toPx()))
    }
}

/** A click without a ripple; the press itself is the feedback. */
internal fun Modifier.softClick(corner: Dp, enabled: Boolean = true, role: Role = Role.Button, onClick: () -> Unit): Modifier =
    composed {
        val source = remember { MutableInteractionSource() }
        pressFeedback(source, corner).clickable(source, indication = null, enabled = enabled, role = role, onClick = onClick)
    }

@Composable
internal fun WritingText(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = EpistemeDesign.type.body,
    color: Color = EpistemeDesign.colors.ink,
    align: TextAlign = TextAlign.Start,
    maxLines: Int = Int.MAX_VALUE,
) {
    BasicText(text, modifier, style.copy(color = color, textAlign = align), maxLines = maxLines)
}

@Composable
internal fun WritingHint(text: String, modifier: Modifier = Modifier) {
    WritingText(text, modifier, EpistemeDesign.type.hint, EpistemeDesign.colors.inkSoft)
}

@Composable
internal fun WideButton(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .softClick(14.dp, onClick = onClick)
            .background(EpistemeDesign.colors.fill, EpistemeShapes.button)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        WritingText(text, style = EpistemeDesign.type.body.copy(fontWeight = EpistemeDesign.type.heading.fontWeight), align = TextAlign.Center)
    }
}

/** Pick one of a few, such as the pen pressure. */
@Composable
internal fun <T> ChoiceBar(
    choices: List<T>,
    selected: T,
    label: (T) -> Int,
    modifier: Modifier = Modifier,
    onSelect: (T) -> Unit,
) {
    val colors = EpistemeDesign.colors
    Row(
        modifier
            .fillMaxWidth()
            .background(colors.fill, EpistemeShapes.highlight)
            .padding(3.dp)
            .selectableGroup(),
    ) {
        choices.forEach { choice ->
            val isSelected = choice == selected
            val source = remember { MutableInteractionSource() }
            Box(
                Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .pressFeedback(source, 12.dp)
                    .selectable(isSelected, source, indication = null, role = Role.RadioButton) { onSelect(choice) }
                    .background(if (isSelected) colors.accent else Color.Transparent, EpistemeShapes.preview)
                    .padding(horizontal = 4.dp),
                contentAlignment = Alignment.Center,
            ) {
                WritingText(
                    stringResource(label(choice)),
                    style = EpistemeDesign.type.label,
                    color = if (isSelected) colors.onAccent else colors.ink,
                    align = TextAlign.Center,
                )
            }
        }
    }
}

@Composable
internal fun SwitchRow(@StringRes label: Int, checked: Boolean, onChange: (Boolean) -> Unit) {
    val source = remember { MutableInteractionSource() }
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .pressFeedback(source, 14.dp)
            .toggleable(checked, source, indication = null, role = Role.Switch, onValueChange = onChange),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        WritingText(stringResource(label), Modifier.weight(1f))
        SwitchMark(checked)
    }
}

@Composable
internal fun SwitchMark(checked: Boolean) {
    val colors = EpistemeDesign.colors
    val motion = EpistemeDesign.motion
    val position by animateFloatAsState(if (checked) 1f else 0f, motion.eased(160), label = "switch")
    val track by animateColorAsState(if (checked) colors.accent else colors.ink.copy(alpha = 0.52f), motion.eased(160), label = "track")
    val knob = if (checked && colors.isDark) colors.onAccent else Color.White
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    Canvas(Modifier.size(50.dp, 30.dp)) {
        drawRoundRect(track, cornerRadius = CornerRadius(size.height / 2f))
        val along = if (isRtl) 1f - position else position
        drawCircle(knob, 12.dp.toPx(), Offset(15.dp.toPx() + 20.dp.toPx() * along, center.y))
    }
}

/** A labelled slider. [onChange] gets values rounded to [step]. */
@Composable
internal fun SliderRow(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    step: Float,
    valueText: String,
    onChange: (Float) -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        WritingText(label)
        WritingSlider(label, value, range, step, valueText, onChange, Modifier.weight(1f))
        WritingText(valueText, Modifier.width(46.dp), align = TextAlign.End, maxLines = 1)
    }
}

/** Half the thumb, so that it never leaves the track. */
private val SliderInset = 13.dp

private fun PointerInputScope.sliderValueAt(x: Float, range: ClosedFloatingPointRange<Float>, isRtl: Boolean): Float {
    val inset = SliderInset.toPx()
    val along = ((x - inset) / (size.width - 2 * inset)).coerceIn(0f, 1f)
    return range.start + (range.endInclusive - range.start) * (if (isRtl) 1f - along else along)
}

@Composable
private fun WritingSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    step: Float,
    valueText: String,
    onChange: (Float) -> Unit,
    modifier: Modifier,
) {
    val colors = EpistemeDesign.colors
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val span = range.endInclusive - range.start
    val currentOnChange by rememberUpdatedState(onChange)
    val currentValue by rememberUpdatedState(value)

    fun change(raw: Float): Boolean {
        val stepped = (range.start + ((raw - range.start) / step).roundToInt() * step).coerceIn(range.start, range.endInclusive)
        if (stepped != currentValue) currentOnChange(stepped)
        return true
    }
    Canvas(
        modifier
            // An exact height: with a minimum only, an empty canvas is 0 high inside. A finger still
            // hits that thanks to its margin, but a pen goes straight past it.
            .height(48.dp)
            .semantics {
                contentDescription = label
                stateDescription = valueText
                progressBarRangeInfo = ProgressBarRangeInfo(value, range)
                setProgress { change(it) }
            }
            .pointerInput(range, step, isRtl) {
                // Follows the pointer from the first contact and never lets go of it: the panel around
                // it scrolls and would take any drag that starts a little downward.
                awaitPointerEventScope {
                    var held: PointerId? = null
                    while (true) {
                        val event = awaitPointerEvent()
                        if (held == null) held = event.changes.firstOrNull { it.changedToDownIgnoreConsumed() }?.id
                        val pointer = event.changes.firstOrNull { it.id == held }
                        if (pointer == null || !pointer.pressed) {
                            // A quick flick can end without another move, so where it lifted counts too.
                            if (pointer != null) {
                                pointer.consume()
                                change(sliderValueAt(pointer.position.x, range, isRtl))
                            }
                            held = null
                            continue
                        }
                        pointer.consume()
                        change(sliderValueAt(pointer.position.x, range, isRtl))
                    }
                }
            },
    ) {
        val along = ((value - range.start) / span).coerceIn(0f, 1f).let { if (isRtl) 1f - it else it }
        val inset = SliderInset.toPx()
        val track = 6.dp.toPx()
        drawRoundRect(
            colors.line, Offset(0f, center.y - track / 2f), Size(size.width, track), CornerRadius(track / 2f),
        )
        val thumb = Offset(inset + (size.width - 2 * inset) * along, center.y)
        drawCircle(colors.shadow.copy(alpha = 0.16f), 14.dp.toPx(), thumb + Offset(0f, 1.dp.toPx()))
        drawCircle(colors.solid, 13.dp.toPx(), thumb)
        drawCircle(colors.accent, 9.dp.toPx(), thumb)
    }
}
