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

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.aryan.reader.R
import com.aryan.reader.pdf.writing.WritingIcon
import com.aryan.reader.pdf.writing.WritingIconImage
import com.aryan.reader.pdf.writing.floatingPanel
import com.aryan.reader.pdf.writing.softClick
import com.aryan.reader.ui.theme.EpistemeDesign
import com.aryan.reader.ui.theme.EpistemeMotion

/** What stays in full screen besides the pen button: the way back, and faint arrows at the sides. */
@Composable
internal fun FullScreenControls(isWriting: Boolean, hasPageArrows: Boolean, onLeave: () -> Unit, onTurn: (Int) -> Unit) {
    EpistemeDesign {
        val alpha by animateFloatAsState(
            if (isWriting) EpistemeMotion.WritingAlpha else 1f, EpistemeDesign.motion.eased(EpistemeMotion.WritingReturnMillis), label = "writing",
        )
        BoxWithConstraints(Modifier.fillMaxSize().graphicsLayer { this.alpha = alpha }) {
            RoundControl(
                WritingIcon.LEAVE_FULL_SCREEN, R.string.reader_leave_full_screen, isWriting, Modifier.align(Alignment.TopEnd).padding(top = 6.dp, end = 8.dp),
                size = 36, onClick = onLeave,
            )
            if (hasPageArrows) {
                val arrow = Modifier.offset(y = maxHeight * 0.6f).graphicsLayer { this.alpha = 0.7f }
                RoundControl(WritingIcon.PAGE_LEFT, R.string.reader_previous_page, isWriting, Modifier.align(Alignment.TopStart).padding(start = 4.dp).then(arrow)) { onTurn(-1) }
                RoundControl(WritingIcon.PAGE_RIGHT, R.string.reader_next_page, isWriting, Modifier.align(Alignment.TopEnd).padding(end = 4.dp).then(arrow)) { onTurn(1) }
            }
        }
    }
}

@Composable
private fun RoundControl(icon: WritingIcon, label: Int, isWriting: Boolean, modifier: Modifier, size: Int = 48, onClick: () -> Unit) {
    val description = stringResource(label)
    Box(
        // Easy to hit, even where the button itself is small.
        modifier
            .size(48.dp)
            .semantics { contentDescription = description }
            .then(if (isWriting) Modifier else Modifier.softClick(24.dp, onClick = onClick)),
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(size.dp).floatingPanel(size.dp / 2) { it.panel }, contentAlignment = Alignment.Center) {
            WritingIconImage(icon, Modifier.size(size.dp * 0.48f))
        }
    }
}
