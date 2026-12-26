package com.aryan.reader.library

import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.rememberTransition
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import com.aryan.reader.ui.theme.EpistemeDesign
import com.aryan.reader.ui.theme.EpistemeMotion
import com.aryan.reader.ui.theme.EpistemeShapes
import com.aryan.reader.ui.theme.EpistemeSizes

/**
 * A panel that grows out of the control it belongs to and shrinks back into it.
 *
 * Place it inside the same Box as that control. It opens below when there is room, otherwise
 * above, and always stays inside the window.
 */
@Composable
internal fun LibraryPopover(
    expanded: Boolean,
    onDismiss: () -> Unit,
    width: Dp = 270.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    val visible = remember { MutableTransitionState(false) }
    visible.targetState = expanded
    if (!visible.currentState && !visible.targetState && visible.isIdle) return

    val gap = with(LocalDensity.current) { 8.dp.roundToPx() }
    var origin by remember { mutableStateOf(TransformOrigin(1f, 0f)) }
    val position = remember(gap) { PopoverPosition(gap) { origin = it } }
    val motion = EpistemeDesign.motion
    Popup(position, onDismiss, PopupProperties(focusable = expanded)) {
        val open by rememberTransition(visible, label = "popover").animateFloat(
            transitionSpec = {
                motion.eased(if (targetState) EpistemeMotion.PopoverOpenMillis else EpistemeMotion.PopoverCloseMillis)
            },
            label = "open",
        ) { if (it) 1f else 0f }
        Column(
            Modifier
                .graphicsLayer {
                    val scale = EpistemeMotion.PopoverFromScale + (1f - EpistemeMotion.PopoverFromScale) * open
                    scaleX = scale
                    scaleY = scale
                    alpha = (open * 1.6f).coerceAtMost(1f)
                    transformOrigin = origin
                }
                .libraryPanel(EpistemeShapes.popover, elevation = 14.dp, solid = true)
                .width(width)
                .verticalScroll(rememberScrollState())
                .padding(8.dp),
        ) {
            CompositionLocalProvider(LocalContentColor provides libraryColors.ink) { content() }
        }
    }
}

private class PopoverPosition(
    private val gap: Int,
    private val onOrigin: (TransformOrigin) -> Unit,
) : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize,
    ): IntOffset {
        val maxX = (windowSize.width - popupContentSize.width - gap).coerceAtLeast(gap)
        val endAligned = anchorBounds.right - popupContentSize.width
        val x = (if (endAligned >= gap) endAligned else anchorBounds.left).coerceIn(gap, maxX)
        val below = anchorBounds.bottom + gap
        val above = anchorBounds.top - gap - popupContentSize.height
        val maxY = (windowSize.height - popupContentSize.height - gap).coerceAtLeast(gap)
        val y = when {
            below <= maxY -> below
            above >= gap -> above
            else -> maxY
        }
        val centre = anchorBounds.center
        onOrigin(
            TransformOrigin(
                ((centre.x - x).toFloat() / popupContentSize.width.coerceAtLeast(1)).coerceIn(0f, 1f),
                ((centre.y - y).toFloat() / popupContentSize.height.coerceAtLeast(1)).coerceIn(0f, 1f),
            ),
        )
        return IntOffset(x, y)
    }
}

@Composable
internal fun PopoverRow(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    chosen: Boolean? = null,
    destructive: Boolean = false,
) {
    val tint = if (destructive) MaterialTheme.colorScheme.error else libraryColors.ink
    Row(
        modifier
            .fillMaxWidth()
            .clip(EpistemeShapes.highlight)
            .clickable(role = if (chosen == null) Role.Button else Role.RadioButton, onClick = onClick)
            .then(if (chosen == null) Modifier else Modifier.semantics { selected = chosen })
            .heightIn(min = EpistemeSizes.button)
            .padding(horizontal = 12.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        icon?.let { Icon(it, contentDescription = null, tint = tint, modifier = Modifier.size(EpistemeSizes.icon)) }
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, color = tint)
        if (chosen == true) {
            Icon(LibraryIcons.Check, null, Modifier.size(EpistemeSizes.icon), tint = libraryColors.accent)
        }
    }
}

@Composable
internal fun PopoverDivider() {
    HorizontalDivider(Modifier.padding(horizontal = 12.dp, vertical = 6.dp), color = libraryColors.edge)
}
