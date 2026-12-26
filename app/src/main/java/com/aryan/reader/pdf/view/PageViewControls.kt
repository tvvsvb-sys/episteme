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
package com.aryan.reader.pdf.view

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.aryan.reader.R
import com.aryan.reader.TooltipIconButton
import com.aryan.reader.pdf.writing.WritingIcon
import com.aryan.reader.pdf.writing.WritingIconImage
import com.aryan.reader.pdf.writing.WritingText
import com.aryan.reader.pdf.writing.blockTouches
import com.aryan.reader.pdf.writing.floatingPanel
import com.aryan.reader.pdf.writing.softClick
import com.aryan.reader.ui.theme.EpistemeDesign
import com.aryan.reader.ui.theme.EpistemeMotion

@Immutable
internal data class PageViewModel(
    val isFullScreen: Boolean,
    val isZoomLocked: Boolean,
    val zoomPercent: Int,
    val canGoLeft: Boolean = true,
    val canGoRight: Boolean = true,
    val hasPageArrows: Boolean = true,
    /** The pen is on the page: the controls fade and let it write under them. */
    val isWriting: Boolean = false,
)

internal interface PageViewActions {
    fun leaveFullScreen()
    fun toggleZoomLock()
    fun fitPage()

    /** Turns to the page on that side: -1 is left, 1 is right. */
    fun turn(side: Int)
}

/** Zoom lock and percentage, and in full screen all that is left of the controls besides the pen button. */
@Composable
internal fun PageViewControls(model: PageViewModel, actions: PageViewActions, topInset: Dp, modifier: Modifier = Modifier) {
    EpistemeDesign {
        val motion = EpistemeDesign.motion
        val alpha by animateFloatAsState(
            if (model.isWriting) EpistemeMotion.WritingAlpha else 1f,
            motion.eased(if (model.isWriting) EpistemeMotion.WritingFadeMillis else EpistemeMotion.WritingReturnMillis),
            label = "writing",
        )
        BoxWithConstraints(modifier.fillMaxSize().graphicsLayer { this.alpha = alpha }) {
            val showsZoom = model.isFullScreen || model.isZoomLocked || model.zoomPercent != 100
            val fade = fadeIn(motion.eased(EpistemeMotion.WritingReturnMillis)) to fadeOut(motion.eased(160))
            val corner = if (model.isFullScreen) Alignment.TopStart else Alignment.TopEnd
            AnimatedVisibility(showsZoom, Modifier.align(corner), fade.first, fade.second) {
                ZoomCapsule(model, actions, Modifier.padding(start = 20.dp, end = 12.dp, top = topInset + 8.dp))
            }
            AnimatedVisibility(model.isFullScreen, Modifier.align(Alignment.TopEnd), fade.first, fade.second) {
                RoundControl(
                    WritingIcon.LEAVE_FULL_SCREEN, R.string.reader_leave_full_screen, model, Modifier.padding(end = 20.dp, top = 9.dp),
                ) { actions.leaveFullScreen() }
            }
            AnimatedVisibility(model.isFullScreen && model.hasPageArrows, Modifier.fillMaxSize(), fade.first, fade.second) {
                Box(Modifier.fillMaxSize()) {
                    val height = this@BoxWithConstraints.maxHeight * 0.72f
                    PageArrow(-1, model, actions, Modifier.align(Alignment.TopStart).offset(2.dp, height))
                    PageArrow(1, model, actions, Modifier.align(Alignment.TopEnd).offset((-2).dp, height))
                }
            }
        }
    }
}

@Composable
private fun ZoomCapsule(model: PageViewModel, actions: PageViewActions, modifier: Modifier) {
    val colors = EpistemeDesign.colors
    val lockLabel = stringResource(if (model.isZoomLocked) R.string.reader_unlock_zoom else R.string.reader_lock_zoom)
    Row(
        modifier.testTag("ZoomControls").blockTouches(!model.isWriting).floatingPanel(28.dp) { it.panel }.padding(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(48.dp)
                .semantics { contentDescription = lockLabel }
                .clickUnlessWriting(model, 24.dp) { actions.toggleZoomLock() }
                .background(if (model.isZoomLocked) colors.accent else Color.Transparent, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            WritingIconImage(
                if (model.isZoomLocked) WritingIcon.LOCKED else WritingIcon.UNLOCKED,
                Modifier.size(23.dp),
                if (model.isZoomLocked) colors.onAccent else colors.ink,
            )
        }
        if (model.zoomPercent != 100) {
            val fitLabel = stringResource(R.string.reader_fit_page)
            val percent = "${model.zoomPercent}%"
            Box(
                Modifier
                    .defaultMinSize(minWidth = 60.dp, minHeight = 48.dp)
                    .semantics(mergeDescendants = true) {
                        contentDescription = fitLabel
                        stateDescription = percent
                    }
                    .clickUnlessWriting(model, 24.dp) { actions.fitPage() }
                    .padding(start = 4.dp, end = 12.dp),
                contentAlignment = Alignment.Center,
            ) { WritingText(percent, style = EpistemeDesign.type.body, maxLines = 1) }
        }
    }
}

@Composable
private fun RoundControl(icon: WritingIcon, label: Int, model: PageViewModel, modifier: Modifier, onClick: () -> Unit) {
    val description = stringResource(label)
    Box(
        modifier
            .size(48.dp)
            .semantics { contentDescription = description }
            .clickUnlessWriting(model, 24.dp, onClick)
            .floatingPanel(24.dp) { it.panel },
        contentAlignment = Alignment.Center,
    ) { WritingIconImage(icon, Modifier.size(23.dp)) }
}

@Composable
private fun PageArrow(side: Int, model: PageViewModel, actions: PageViewActions, modifier: Modifier) {
    if (!(if (side < 0) model.canGoLeft else model.canGoRight)) return
    val colors = EpistemeDesign.colors
    val description = stringResource(if (side < 0) R.string.reader_page_left else R.string.reader_page_right)
    Box(
        modifier
            .size(48.dp)
            .semantics { contentDescription = description }
            .clickUnlessWriting(model, 24.dp) { actions.turn(side) }
            .background(colors.solid.copy(alpha = 0.6f), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        WritingIconImage(if (side < 0) WritingIcon.PAGE_LEFT else WritingIcon.PAGE_RIGHT, Modifier.size(23.dp))
    }
}

private fun Modifier.clickUnlessWriting(model: PageViewModel, corner: Dp, onClick: () -> Unit): Modifier =
    if (model.isWriting) this else softClick(corner, onClick = onClick)

/** The button in the reader's top bar, in the bar's own style. */
@Composable
internal fun FullScreenToolbarButton(onClick: () -> Unit) {
    val label = stringResource(R.string.reader_full_screen)
    TooltipIconButton(text = label, description = stringResource(R.string.reader_full_screen_desc), onClick = onClick) {
        WritingIconImage(
            WritingIcon.FULL_SCREEN,
            Modifier.size(24.dp).semantics { contentDescription = label },
            MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
