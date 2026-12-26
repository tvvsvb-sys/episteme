package com.aryan.reader.library

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.aryan.reader.R

/** An empty desk with a blank book on it, and the two ways to fill it. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun EmptyLibrary(onChooseFiles: () -> Unit, onAddFolder: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp).testTag("UnifiedLibraryHomeEmpty"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        BlankBook(Modifier.widthIn(max = 400.dp).fillMaxWidth().aspectRatio(2f))
        Text(
            stringResource(R.string.library_empty_title),
            Modifier.padding(top = 18.dp),
            style = MaterialTheme.typography.titleLarge,
            color = libraryColors.ink,
        )
        Text(
            stringResource(R.string.library_empty_formats),
            Modifier.padding(top = 4.dp, bottom = 16.dp),
            style = MaterialTheme.typography.bodyLarge,
            color = libraryColors.inkSoft,
            textAlign = TextAlign.Center,
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            LibraryPill(stringResource(R.string.library_choose_files), onChooseFiles, icon = LibraryIcons.File, primary = true)
            LibraryPill(stringResource(R.string.action_select_folder), onAddFolder, icon = LibraryIcons.Folders)
        }
    }
}

private fun art(data: String): Path = PathParser().parsePathString(data).toPath()

/** Drawn on a 420 by 210 field: an open notebook, a line of ink and a pencil. */
@Composable
private fun BlankBook(modifier: Modifier) {
    val colors = libraryColors
    val pages = remember { art("M205 48C160 26 96 26 46 40v136c50-12 114-12 159 10 45-22 109-22 159-10V40C314 26 250 26 205 48Z") }
    val rules = remember { art("M72 78c34-7 72-5 106 5M72 104c34-7 72-5 106 5M72 130c34-7 72-5 106 5M232 83c34-10 72-12 106-5M232 109c34-10 72-12 106-5") }
    val ink = remember { art("M74 74c8-14 14 8 22-4s12-8 16 0 14-10 22-2") }
    val tip = remember { art("M322 146h17l-8.5 26z") }
    val lead = remember { art("M327.5 163h6l-3 9z") }
    Canvas(modifier) {
        scale(size.width / 420f, pivot = Offset.Zero) {
            drawOval(colors.edge, Offset(25f, 178f), Size(360f, 24f))
            drawPath(pages, if (colors.isDark) Color(0xFFDFE4E1) else Color(0xFFFBFCFB))
            drawPath(pages, colors.edge, style = Stroke(2f))
            drawLine(colors.edge, Offset(205f, 48f), Offset(205f, 186f), 3f)
            drawPath(rules, Color(0xFF8FB0D8), style = Stroke(2f, cap = StrokeCap.Round))
            drawPath(ink, Color(0xFF23408E), style = Stroke(4f, cap = StrokeCap.Round, join = StrokeJoin.Round))
            rotate(38f, Offset(330f, 120f)) {
                drawRoundRect(Color(0xFFE98F88), Offset(322f, 22f), Size(17f, 18f), CornerRadius(4f))
                drawRect(Color(0xFF2F7A60), Offset(322f, 34f), Size(17f, 112f))
                drawRect(Color.White.copy(alpha = 0.3f), Offset(322f, 34f), Size(5f, 112f))
                drawPath(tip, Color(0xFFE0BB86))
                drawPath(lead, Color(0xFF1D1F24))
            }
        }
    }
}
