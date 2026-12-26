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
package com.aryan.reader.ui.theme

import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aryan.reader.shared.ui.rememberReaderMotionPolicy

/**
 * The approved visual language: calm green-grey desk, near-opaque panels, soft critically
 * damped motion. Wrap a screen in [EpistemeDesign] and read [EpistemeDesign.colors],
 * [EpistemeDesign.type] and [EpistemeDesign.motion] inside it. Shapes and sizes are constants.
 * Material's own theme is left alone, so existing screens keep their colours until moved over.
 */
object EpistemeDesign {
    val colors: EpistemeColors @Composable get() = LocalEpistemeColors.current
    val motion: EpistemeMotion @Composable get() = LocalEpistemeMotion.current

    /** Text styles in the app's chosen font. */
    val type: EpistemeType
        @Composable get() {
            val base = MaterialTheme.typography.bodyLarge
            return remember(base) { EpistemeType(base) }
        }
}

@Composable
fun EpistemeDesign(
    darkTheme: Boolean = MaterialTheme.colorScheme.surface.luminance() < 0.5f,
    content: @Composable () -> Unit,
) {
    val animate = rememberReaderMotionPolicy().animationsEnabled
    CompositionLocalProvider(
        LocalEpistemeColors provides if (darkTheme) EpistemeDarkColors else EpistemeLightColors,
        LocalEpistemeMotion provides remember(animate) { EpistemeMotion(animate) },
        content = content,
    )
}

@Immutable
data class EpistemeColors(
    val isDark: Boolean,
    /** Background behind pages and lists; [desk] is a gradient from the first to the second. */
    val deskTop: Color,
    val deskBottom: Color,
    /** Floating bars and trays. No blur behind them. */
    val panel: Color,
    /** Popovers, sheets and cards. */
    val solid: Color,
    val ink: Color,
    val inkSoft: Color,
    val accent: Color,
    val onAccent: Color,
    val line: Color,
    val fill: Color,
    val edge: Color,
    val shadow: Color,
) {
    val desk: Brush get() = Brush.verticalGradient(listOf(deskTop, deskBottom))
}

val EpistemeLightColors = EpistemeColors(
    isDark = false,
    deskTop = Color(0xFFD9E2DC),
    deskBottom = Color(0xFFC5D1CA),
    panel = Color(0xFFFDFFFD).copy(alpha = 0.90f),
    solid = Color(0xFFFDFFFD),
    ink = Color(0xFF121B16),
    inkSoft = Color(0xFF3D4C44),
    accent = Color(0xFF0B5F43),
    onAccent = Color.White,
    line = Color(0xFF121B16).copy(alpha = 0.36f),
    fill = Color(0xFF121B16).copy(alpha = 0.11f),
    edge = Color(0xFF121B16).copy(alpha = 0.20f),
    shadow = Color(0xFF14281E),
)

val EpistemeDarkColors = EpistemeColors(
    isDark = true,
    deskTop = Color(0xFF1E2522),
    deskBottom = Color(0xFF111513),
    panel = Color(0xFF343D38).copy(alpha = 0.93f),
    solid = Color(0xFF343D38),
    ink = Color(0xFFF3F8F4),
    inkSoft = Color(0xFFC3D0C9),
    accent = Color(0xFF8FE3BC),
    onAccent = Color(0xFF0A2A1D),
    line = Color(0xFFF3F8F4).copy(alpha = 0.38f),
    fill = Color(0xFFF3F8F4).copy(alpha = 0.15f),
    edge = Color(0xFFF3F8F4).copy(alpha = 0.22f),
    shadow = Color.Black,
)

object EpistemeShapes {
    val panel = RoundedCornerShape(28.dp)
    val popover = RoundedCornerShape(24.dp)
    val card = RoundedCornerShape(16.dp)
    val highlight = RoundedCornerShape(15.dp)
    val button = RoundedCornerShape(14.dp)
    val preview = RoundedCornerShape(12.dp)
    val page = RoundedCornerShape(10.dp)
}

object EpistemeSizes {
    val button = 48.dp
    val icon = 23.dp
    val topPanel = 56.dp
    val tray = 68.dp
    val penButton = 56.dp
    val row = 52.dp
}

@Immutable
class EpistemeType(base: TextStyle) {
    val title: TextStyle = base.styled(17, FontWeight.SemiBold)
    val heading: TextStyle = base.styled(16, FontWeight.SemiBold)
    val body: TextStyle = base.styled(15, FontWeight.Medium)
    val label: TextStyle = base.styled(14, FontWeight.SemiBold)
    val hint: TextStyle = base.styled(14, FontWeight.Normal)

    private fun TextStyle.styled(size: Int, weight: FontWeight) =
        copy(fontSize = size.sp, lineHeight = (size * 1.35f).sp, fontWeight = weight, letterSpacing = 0.sp)
}

/** Every spec is critically damped or eased, and instant when Android's animations are off. */
@Immutable
class EpistemeMotion(val animationsEnabled: Boolean) {
    fun <T> spring(stiffness: Float, threshold: T? = null): AnimationSpec<T> =
        if (animationsEnabled) spring(1f, stiffness, threshold) else snap()

    fun <T> eased(millis: Int): FiniteAnimationSpec<T> =
        if (animationsEnabled) tween(millis, easing = Easing) else snap()

    companion object {
        val Easing = CubicBezierEasing(0.23f, 1f, 0.32f, 1f)

        const val PenRise = 1100f
        const val Move = 420f
        const val PageTurn = 115f
        const val PageTurnHurried = 900f

        const val PopoverOpenMillis = 220
        const val PopoverCloseMillis = 160
        const val PopoverFromScale = 0.35f
        const val FoldMillis = 320
        const val PressMillis = 130
        const val PressScale = 0.97f

        const val WritingFadeMillis = 120
        const val WritingReturnMillis = 280
        const val WritingReturnDelayMillis = 700L
        const val WritingAlpha = 0.32f
    }
}

private val LocalEpistemeColors = staticCompositionLocalOf { EpistemeLightColors }
private val LocalEpistemeMotion = staticCompositionLocalOf { EpistemeMotion(animationsEnabled = true) }
