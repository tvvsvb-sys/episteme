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
package com.aryan.reader.pdf

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import com.aryan.reader.R
import kotlin.math.roundToInt
import com.aryan.reader.shared.pdf.SharedBoldWordStarts
import com.aryan.reader.shared.pdf.SharedBoldStrength
import com.aryan.reader.pdf.writing.SliderRow
import com.aryan.reader.pdf.writing.ChoiceBar
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.platform.LocalContext
import com.aryan.reader.pdf.pages.PagePanelPopover
import com.aryan.reader.pdf.writing.SwitchMark
import com.aryan.reader.pdf.writing.WritingIcon
import com.aryan.reader.pdf.writing.WritingIconImage
import com.aryan.reader.pdf.writing.WritingText
import com.aryan.reader.pdf.writing.softClick
import com.aryan.reader.shared.PdfOverflowMenuSection
import com.aryan.reader.shared.reader.ReaderScreenOrientationMode
import com.aryan.reader.ui.theme.EpistemeDesign
import com.aryan.reader.ui.theme.EpistemeShapes

/** The panel places itself next to its button, so the popup only has to cover the window. */
private object WholeWindow : PopupPositionProvider {
    override fun calculatePosition(anchorBounds: IntRect, windowSize: IntSize, layoutDirection: LayoutDirection, popupContentSize: IntSize) =
        IntOffset.Zero
}

/** The menu of the reader: a panel like all others, growing out of its button. */
@Composable
internal fun ReaderMenu(isOpen: Boolean, button: Rect, onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    var isShown by remember { mutableStateOf(false) }
    LaunchedEffect(isOpen) { if (isOpen) isShown = true }
    if (!isShown) return
    Popup(WholeWindow, properties = PopupProperties(focusable = true, clippingEnabled = false), onDismissRequest = onDismiss) {
        PagePanelPopover(isOpen, stringResource(R.string.tooltip_more_options), maxWidth = 360, button, onDismiss, onClosed = { isShown = false }) {
            val colors = EpistemeDesign.colors
            CompositionLocalProvider(LocalContentColor provides colors.ink, LocalTextStyle provides EpistemeDesign.type.body) {
                Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) { content() }
            }
        }
    }
}

/** The most used actions, side by side with their names. */
@Composable
internal fun ReaderMenuTiles(content: @Composable RowScope.() -> Unit) {
    Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), content = content)
}

@Composable
internal fun RowScope.ReaderMenuTile(icon: WritingIcon, label: Int, isOn: Boolean = false, onClick: () -> Unit) {
    val colors = EpistemeDesign.colors
    val fill by animateColorAsState(if (isOn) colors.accent else colors.fill, EpistemeDesign.motion.eased(140), label = "tile")
    val tint = if (isOn) colors.onAccent else colors.ink
    Column(
        Modifier
            .weight(1f)
            .semantics(mergeDescendants = true) { selected = isOn }
            .softClick(16.dp, onClick = onClick)
            .background(fill, EpistemeShapes.card)
            .heightIn(min = 76.dp)
            .padding(horizontal = 4.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        WritingIconImage(icon, Modifier.size(24.dp), tint)
        WritingText(stringResource(label), style = EpistemeDesign.type.label.copy(fontSize = EpistemeDesign.type.label.fontSize * 0.88f), color = tint, align = TextAlign.Center, maxLines = 2)
    }
}

@Composable
internal fun ReaderMenuRow(
    text: @Composable () -> Unit,
    onClick: () -> Unit,
    leadingIcon: (@Composable () -> Unit)? = null,
    trailingIcon: (@Composable () -> Unit)? = null,
    enabled: Boolean = true,
    /** For what cannot be undone, such as deleting a page. */
    isWarning: Boolean = false,
) {
    val base = if (isWarning) MaterialTheme.colorScheme.error else EpistemeDesign.colors.ink
    val ink = if (enabled) base else base.copy(alpha = 0.42f)
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 50.dp)
            .softClick(14.dp, enabled, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CompositionLocalProvider(LocalContentColor provides ink) {
            Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) { leadingIcon?.invoke() }
            Box(Modifier.weight(1f)) { text() }
            trailingIcon?.invoke()
        }
    }
}

@Composable
internal fun ReaderMenuSwitch(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    enabled: Boolean = true,
    icon: ImageVector? = null,
) {
    ReaderMenuRow(
        text = { WritingText(title, color = LocalContentColor.current) },
        onClick = { onCheckedChange(!checked) },
        leadingIcon = icon?.let { { Icon(it, contentDescription = null, modifier = Modifier.size(21.dp)) } },
        trailingIcon = { SwitchMark(checked) },
        enabled = enabled,
    )
}

/** Lines only between groups that belong together, not after every entry. */
private val groupStarts = setOf(
    PdfOverflowMenuSection.VISUAL_OPTIONS, PdfOverflowMenuSection.TTS_SETTINGS, PdfOverflowMenuSection.PAGE_MANAGEMENT, PdfOverflowMenuSection.FILE_ACTIONS,
)

@Composable
internal fun ReaderMenuSections(sections: List<PdfOverflowMenuSection>, content: @Composable (PdfOverflowMenuSection) -> Unit) {
    sections.forEachIndexed { index, section ->
        if (index > 0 && section in groupStarts) {
            Spacer(Modifier.padding(vertical = 6.dp, horizontal = 8.dp).fillMaxWidth().height(1.dp).background(EpistemeDesign.colors.edge))
        }
        content(section)
    }
}

private val SharedBoldStrength.label: Int
    get() = when (this) {
        SharedBoldStrength.LIGHT -> R.string.bold_words_light
        SharedBoldStrength.MEDIUM -> R.string.bold_words_medium
        SharedBoldStrength.STRONG -> R.string.bold_words_strong
        SharedBoldStrength.EXTRA_STRONG -> R.string.bold_words_extra
    }

/** Bold word starts for PDFs. The page behind the menu changes at once. */
@Composable
internal fun BoldWordStartsOptions() {
    val context = LocalContext.current
    val settings = BoldWordStarts.settings
    fun change(value: SharedBoldWordStarts) = BoldWordStarts.change(context, value)
    ReaderMenuRow(
        text = { WritingText(stringResource(R.string.bold_words), color = LocalContentColor.current) },
        onClick = { change(settings.copy(isOn = !settings.isOn)) },
        leadingIcon = { WritingText("B", style = EpistemeDesign.type.heading.copy(fontWeight = FontWeight.Bold)) },
        trailingIcon = { SwitchMark(settings.isOn) },
    )
    if (!settings.isOn) return
    Column(Modifier.padding(horizontal = 8.dp, vertical = 4.dp)) {
        ChoiceBar(SharedBoldStrength.entries, settings.strength, { it.label }) { change(settings.copy(strength = it)) }
        val percent = (settings.amount * 100f).roundToInt()
        SliderRow(
            label = stringResource(R.string.bold_words_amount),
            value = percent.toFloat(),
            range = SharedBoldWordStarts.AmountRange.start * 100f..SharedBoldWordStarts.AmountRange.endInclusive * 100f,
            step = 5f,
            valueText = "$percent%",
        ) { change(settings.copy(amount = it / 100f)) }
    }
}

private val ReaderScreenOrientationMode.label: Int
    get() = when (this) {
        ReaderScreenOrientationMode.FOLLOW_SYSTEM -> R.string.orientation_auto
        ReaderScreenOrientationMode.PORTRAIT -> R.string.orientation_portrait
        ReaderScreenOrientationMode.LANDSCAPE -> R.string.orientation_landscape
    }

/** How the screen is held, one tap away. */
@Composable
internal fun ReaderMenuOrientation(orientation: ReaderScreenOrientationMode, onChange: (ReaderScreenOrientationMode) -> Unit) {
    ChoiceBar(ReaderScreenOrientationMode.entries, orientation, { it.label }, Modifier.padding(bottom = 8.dp), onSelect = onChange)
}
