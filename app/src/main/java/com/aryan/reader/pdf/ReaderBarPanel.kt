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

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.aryan.reader.TooltipIconButton
import com.aryan.reader.pdf.writing.WritingIcon
import com.aryan.reader.pdf.writing.WritingIconImage
import com.aryan.reader.pdf.writing.blockTouches
import com.aryan.reader.pdf.writing.floatingPanel
import com.aryan.reader.ui.theme.EpistemeDesign
import com.aryan.reader.ui.theme.EpistemeShapes

/** Bars take this much of the screen; the panel inside leaves a little air around it. */
internal val ReaderBarHeight = 56.dp
private val PanelHeight = 52.dp

/** One floating group of buttons, in the look of the pen tray. The page shows and works around it. */
@Composable
internal fun ReaderBarPanel(modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) {
    CompositionLocalProvider(LocalContentColor provides EpistemeDesign.colors.ink) {
        Row(
            modifier
                .height(PanelHeight)
                .blockTouches()
                .floatingPanel(PanelHeight / 2) { it.panel }
                .clip(EpistemeShapes.panel)
                .padding(horizontal = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            content = content,
        )
    }
}

/** The tools at the bottom, only as wide as they need. They scroll when there are too many. */
@Composable
internal fun ReaderBottomPanel(bottomPadding: Dp, scrollState: ScrollState, content: @Composable RowScope.() -> Unit) {
    Box(
        Modifier
            .fillMaxWidth()
            .padding(bottom = bottomPadding)
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
            .height(ReaderBarHeight)
            .padding(horizontal = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        ReaderBarPanel {
            Row(Modifier.horizontalScroll(scrollState), verticalAlignment = Alignment.CenterVertically, content = content)
        }
    }
}

@Composable
internal fun ReaderBarIcon(icon: WritingIcon, label: String, tint: Color = EpistemeDesign.colors.ink) {
    WritingIconImage(icon, Modifier.size(23.dp).semantics { contentDescription = label }, tint)
}

@Composable
internal fun ReaderBarButton(icon: WritingIcon, label: Int, onClick: () -> Unit) {
    val text = stringResource(label)
    TooltipIconButton(text = text, onClick = onClick) { ReaderBarIcon(icon, text) }
}
