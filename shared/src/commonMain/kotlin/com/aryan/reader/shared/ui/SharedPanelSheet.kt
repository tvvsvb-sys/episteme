package com.aryan.reader.shared.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SheetState
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

private val PanelEasing = CubicBezierEasing(0.23f, 1f, 0.32f, 1f)

/**
 * The one panel for every menu and settings page: it floats, with the corners, edge and colours of
 * the pen tray, instead of a sheet stuck to the bottom of the screen. It takes the parameters of
 * Material's bottom sheet, so that every caller can use it; those that belong to a sheet are ignored.
 */
@Suppress("UNUSED_PARAMETER")
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SharedPanelSheet(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    sheetState: SheetState? = null,
    sheetMaxWidth: Dp = 520.dp,
    sheetGesturesEnabled: Boolean = true,
    shape: Shape = RoundedCornerShape(24.dp),
    containerColor: Color = Color.Unspecified,
    contentColor: Color = Color.Unspecified,
    tonalElevation: Dp = 0.dp,
    scrimColor: Color = Color.Unspecified,
    dragHandle: (@Composable () -> Unit)? = null,
    contentWindowInsets: @Composable () -> WindowInsets = { WindowInsets.safeDrawing },
    content: @Composable ColumnScope.() -> Unit,
) {
    val currentDismiss by rememberUpdatedState(onDismissRequest)
    val animate = rememberReaderMotionPolicy().animationsEnabled
    val shown = remember { Animatable(if (animate) 0f else 1f) }
    LaunchedEffect(Unit) { shown.animateTo(1f, tween(220, easing = PanelEasing)) }
    Dialog(onDismissRequest, DialogProperties(usePlatformDefaultWidth = false)) {
        Box(
            Modifier
                .fillMaxSize()
                .pointerInput(Unit) { detectTapGestures { currentDismiss() } }
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .imePadding()
                .padding(8.dp),
            contentAlignment = Alignment.BottomCenter,
        ) {
            Surface(
                modifier = Modifier
                    .widthIn(max = if (sheetMaxWidth > 0.dp && sheetMaxWidth < 560.dp) sheetMaxWidth else 560.dp)
                    .fillMaxWidth()
                    .graphicsLayer {
                        alpha = shown.value
                        scaleX = 0.94f + 0.06f * shown.value
                        scaleY = scaleX
                        transformOrigin = TransformOrigin(0.5f, 1f)
                    }
                    // Taps between the controls belong to the panel, not to the area around it.
                    .pointerInput(Unit) { detectTapGestures { } },
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                contentColor = MaterialTheme.colorScheme.onSurface,
                shadowElevation = 12.dp,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.18f)),
            ) {
                Column(modifier) {
                    Spacer(Modifier.height(12.dp))
                    content()
                }
            }
        }
    }
}
