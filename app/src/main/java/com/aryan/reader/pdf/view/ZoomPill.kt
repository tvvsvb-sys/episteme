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
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aryan.reader.R
import com.aryan.reader.pdf.writing.WritingIcon
import com.aryan.reader.pdf.writing.WritingIconImage
import com.aryan.reader.pdf.writing.WritingText
import com.aryan.reader.pdf.writing.blockTouches
import com.aryan.reader.pdf.writing.floatingPanel
import com.aryan.reader.pdf.writing.softClick
import com.aryan.reader.ui.theme.EpistemeDesign
import com.aryan.reader.ui.theme.EpistemeMotion

/** What the pill has to show. The bar at the top has a lock of its own, so then the pill leaves it out. */
internal data class ZoomPillParts(val lock: Boolean, val percent: Boolean, val leave: Boolean) {
    val isEmpty: Boolean get() = !lock && !percent && !leave
}

internal fun zoomPillParts(isLocked: Boolean, percent: Int, isFullScreen: Boolean, hasTopBar: Boolean) = ZoomPillParts(
    lock = !hasTopBar && (isFullScreen || isLocked || percent != 100),
    percent = !isLocked && percent != 100,
    leave = isFullScreen,
)

/**
 * One small pill for the zoom lock, the zoom and the way out of full screen. Tapping the zoom fits
 * the page. While the pen writes the pill fades and lets the pen write under it.
 */
@Composable
internal fun ZoomPill(
    parts: ZoomPillParts,
    isLocked: Boolean,
    percent: Int,
    isWriting: Boolean,
    onToggleLock: () -> Unit,
    onFit: () -> Unit,
    onLeave: () -> Unit,
    modifier: Modifier = Modifier,
) {
    EpistemeDesign {
        val motion = EpistemeDesign.motion
        val colors = EpistemeDesign.colors
        val alpha by animateFloatAsState(
            if (isWriting) EpistemeMotion.WritingAlpha else 1f,
            motion.eased(if (isWriting) EpistemeMotion.WritingFadeMillis else EpistemeMotion.WritingReturnMillis),
            label = "writing",
        )
        AnimatedVisibility(
            visible = !parts.isEmpty,
            modifier = modifier.graphicsLayer { this.alpha = alpha },
            enter = fadeIn(motion.eased(EpistemeMotion.WritingReturnMillis)),
            exit = fadeOut(motion.eased(EpistemeMotion.PopoverCloseMillis)),
        ) {
            Row(
                Modifier.testTag("ZoomPill").blockTouches(!isWriting).height(34.dp).floatingPanel(17.dp) { it.panel }.padding(2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (parts.lock) {
                    PillButton(
                        if (isLocked) WritingIcon.LOCKED else WritingIcon.UNLOCKED,
                        if (isLocked) R.string.reader_unlock_zoom else R.string.reader_lock_zoom,
                        isWriting, isOn = isLocked, onToggleLock,
                    )
                }
                if (parts.percent) {
                    val fitLabel = stringResource(R.string.reader_fit_page)
                    Box(
                        Modifier
                            .defaultMinSize(minWidth = 40.dp, minHeight = 30.dp)
                            .semantics(mergeDescendants = true) {
                                contentDescription = fitLabel
                                stateDescription = "$percent%"
                            }
                            .then(if (isWriting) Modifier else Modifier.softClick(15.dp, onClick = onFit))
                            .padding(horizontal = 6.dp),
                        contentAlignment = Alignment.Center,
                    ) { WritingText("$percent%", style = EpistemeDesign.type.label.copy(fontSize = 12.sp), maxLines = 1) }
                }
                if (parts.leave) {
                    PillButton(WritingIcon.LEAVE_FULL_SCREEN, R.string.reader_leave_full_screen, isWriting, isOn = false, onLeave)
                }
            }
        }
    }
}

@Composable
private fun PillButton(icon: WritingIcon, label: Int, isWriting: Boolean, isOn: Boolean, onClick: () -> Unit) {
    val colors = EpistemeDesign.colors
    val description = stringResource(label)
    val fill by animateColorAsState(
        if (isOn) colors.accent else colors.accent.copy(alpha = 0f), EpistemeDesign.motion.eased(EpistemeMotion.PressMillis), label = "on",
    )
    Box(
        Modifier
            .size(30.dp)
            .semantics { contentDescription = description }
            .then(if (isWriting) Modifier else Modifier.softClick(15.dp, onClick = onClick))
            .background(fill, CircleShape),
        contentAlignment = Alignment.Center,
    ) { WritingIconImage(icon, Modifier.size(15.dp), if (isOn) colors.onAccent else colors.ink) }
}
