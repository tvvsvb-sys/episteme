package com.aryan.reader.library

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.aryan.reader.shared.LocalEInkDisplay
import com.aryan.reader.ui.theme.EpistemeColors
import com.aryan.reader.ui.theme.EpistemeDesign
import com.aryan.reader.ui.theme.EpistemeMotion
import com.aryan.reader.ui.theme.EpistemeSizes

/**
 * The approved look, read from the active app theme.
 *
 * With the app's own palette these are the same values as [EpistemeDesign.colors]. Reading them
 * from the colour scheme is what keeps custom themes, contrast, text brightness and e-ink working.
 */
internal val libraryColors: EpistemeColors
    @Composable get() {
        val scheme = MaterialTheme.colorScheme
        val eInk = LocalEInkDisplay.current.enabled
        return remember(scheme, eInk) {
            val dark = scheme.surface.luminance() < 0.5f
            val solid = if (dark) scheme.surfaceContainerHigh else scheme.surfaceContainerLowest
            EpistemeColors(
                isDark = dark,
                deskTop = scheme.surface,
                deskBottom = if (eInk) scheme.surface else scheme.surfaceDim,
                panel = if (eInk) solid else solid.copy(alpha = if (dark) 0.93f else 0.90f),
                solid = solid,
                ink = scheme.onSurface,
                inkSoft = scheme.onSurfaceVariant,
                accent = scheme.primary,
                onAccent = scheme.onPrimary,
                line = if (eInk) scheme.outline else scheme.onSurface.copy(alpha = 0.36f),
                fill = if (eInk) scheme.surfaceContainerHighest else scheme.onSurface.copy(alpha = 0.10f),
                edge = if (eInk) scheme.outline else scheme.onSurface.copy(alpha = 0.18f),
                shadow = if (dark) Color.Black else Color(0xFF14281E),
            )
        }
    }

@Composable
internal fun Modifier.libraryDesk(): Modifier = background(libraryColors.desk)

/** A floating panel. E-ink has no shadows, so there the edge line alone separates it. */
@Composable
internal fun Modifier.libraryPanel(shape: Shape, elevation: Dp = 0.dp, solid: Boolean = false): Modifier {
    val colors = libraryColors
    val lifted = elevation > 0.dp && !LocalEInkDisplay.current.enabled
    return this
        .then(
            if (lifted) {
                Modifier.shadow(elevation, shape, clip = false, ambientColor = colors.shadow, spotColor = colors.shadow)
            } else {
                Modifier
            },
        )
        .clip(shape)
        .background(if (solid || lifted) colors.solid else colors.panel)
        .border(BorderStroke(1.dp, colors.edge), shape)
}

/**
 * The soft shape of every control on the desk: search, buttons, filters and navigation share it.
 * [elevation] is for what floats over the books; there the same tone is opaque.
 */
@Composable
internal fun Modifier.librarySoft(shape: Shape, elevation: Dp = 0.dp): Modifier {
    val colors = libraryColors
    if (LocalEInkDisplay.current.enabled) return libraryPanel(shape)
    if (elevation == 0.dp) return clip(shape).background(colors.fill)
    return shadow(elevation, shape, clip = false, ambientColor = colors.shadow, spotColor = colors.shadow)
        .clip(shape)
        .background(colors.fill.compositeOver(colors.deskTop))
}

/** The chosen one inside a [librarySoft] control. */
@Composable
internal fun Modifier.libraryChosen(shape: Shape): Modifier {
    val colors = libraryColors
    return background(if (colors.isDark) colors.fill.copy(alpha = 0.22f) else colors.solid, shape)
        .border(1.dp, colors.edge, shape)
}

@Composable
internal fun Modifier.pressScale(interactionSource: InteractionSource): Modifier {
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) EpistemeMotion.PressScale else 1f,
        animationSpec = EpistemeDesign.motion.eased(EpistemeMotion.PressMillis),
        label = "press",
    )
    return graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

@Composable
internal fun LibraryPill(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    primary: Boolean = false,
    height: Dp = EpistemeSizes.button,
) {
    val colors = libraryColors
    val interaction = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(height / 2)
    val surface = if (primary) Modifier.clip(shape).background(colors.accent) else Modifier.librarySoft(shape)
    Row(
        modifier
            .pressScale(interaction)
            .then(surface)
            .clickable(interaction, null, role = Role.Button, onClick = onClick)
            .height(height)
            .padding(horizontal = 18.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CompositionLocalProvider(LocalContentColor provides if (primary) colors.onAccent else colors.ink) {
            icon?.let { Icon(it, contentDescription = null, modifier = Modifier.size(EpistemeSizes.icon)) }
            Text(label, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
internal fun LibraryIconButton(
    icon: ImageVector,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    framed: Boolean = false,
    enabled: Boolean = true,
    tint: Color = libraryColors.ink,
) {
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier
            .pressScale(interaction)
            .then(if (framed) Modifier.librarySoft(CircleShape) else Modifier.clip(CircleShape))
            .clickable(interaction, null, enabled = enabled, role = Role.Button, onClick = onClick)
            .size(EpistemeSizes.button)
            .alpha(if (enabled) 1f else 0.42f),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = description, tint = tint, modifier = Modifier.size(EpistemeSizes.icon))
    }
}

/** One choice out of a few, always visible. */
@Composable
internal fun <T> LibrarySegments(
    options: List<T>,
    selected: T,
    label: @Composable (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    fillWidth: Boolean = false,
) {
    val colors = libraryColors
    Row(
        modifier.librarySoft(CircleShape).padding(3.dp).selectableGroup(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        options.forEach { option ->
            val on = option == selected
            Box(
                Modifier
                    .then(if (fillWidth) Modifier.weight(1f) else Modifier)
                    .height(EpistemeSizes.button - 6.dp)
                    .clip(CircleShape)
                    .then(
                        if (on) Modifier.libraryChosen(CircleShape) else Modifier,
                    )
                    .selectable(selected = on, role = Role.RadioButton, onClick = { onSelect(option) })
                    .padding(horizontal = if (fillWidth) 4.dp else 15.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    label(option),
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** A labelled control without a panel, for rows that already belong to something. */
@Composable
internal fun QuietButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leading: ImageVector? = null,
    trailing: ImageVector? = null,
) {
    val colors = libraryColors
    val interaction = remember { MutableInteractionSource() }
    Row(
        modifier.pressScale(interaction).clip(CircleShape)
            .clickable(interaction, null, role = Role.Button, onClick = onClick)
            .height(EpistemeSizes.button).padding(horizontal = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        leading?.let { Icon(it, null, Modifier.size(EpistemeSizes.icon), tint = colors.ink) }
        Text(label, style = MaterialTheme.typography.labelLarge, color = colors.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
        trailing?.let { Icon(it, null, Modifier.size(EpistemeSizes.icon), tint = colors.ink) }
    }
}
