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

/**
 * The zoom lock and the zoom, shown while the page is zoomed or locked. Tapping the percentage
 * fits the page. While the pen writes it fades and lets the pen write under it.
 */
@Composable
internal fun ZoomPill(
    isLocked: Boolean,
    percent: Int,
    isWriting: Boolean,
    onToggleLock: () -> Unit,
    onFit: () -> Unit,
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
        val fill by animateColorAsState(
            if (isLocked) colors.accent else colors.accent.copy(alpha = 0f), motion.eased(EpistemeMotion.PressMillis), label = "lock",
        )
        AnimatedVisibility(
            visible = isLocked || percent != 100,
            modifier = modifier.graphicsLayer { this.alpha = alpha },
            enter = fadeIn(motion.eased(EpistemeMotion.WritingReturnMillis)),
            exit = fadeOut(motion.eased(EpistemeMotion.PopoverCloseMillis)),
        ) {
            val lockLabel = stringResource(if (isLocked) R.string.reader_unlock_zoom else R.string.reader_lock_zoom)
            val fitLabel = stringResource(R.string.reader_fit_page)
            Row(
                Modifier.testTag("ZoomPill").blockTouches(!isWriting).height(30.dp).floatingPanel(15.dp) { it.panel }.padding(2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier
                        .size(26.dp)
                        .semantics { contentDescription = lockLabel }
                        .then(if (isWriting) Modifier else Modifier.softClick(13.dp, onClick = onToggleLock))
                        .background(fill, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    WritingIconImage(
                        if (isLocked) WritingIcon.LOCKED else WritingIcon.UNLOCKED,
                        Modifier.size(14.dp),
                        if (isLocked) colors.onAccent else colors.ink,
                    )
                }
                Box(
                    Modifier
                        .defaultMinSize(minWidth = 40.dp, minHeight = 26.dp)
                        .semantics(mergeDescendants = true) {
                            contentDescription = fitLabel
                            stateDescription = "$percent%"
                        }
                        .then(if (isWriting) Modifier else Modifier.softClick(13.dp, onClick = onFit))
                        .padding(start = 4.dp, end = 8.dp),
                    contentAlignment = Alignment.Center,
                ) { WritingText("$percent%", style = EpistemeDesign.type.label.copy(fontSize = 12.sp), maxLines = 1) }
            }
        }
    }
}
