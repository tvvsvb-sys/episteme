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
package com.aryan.reader.pdf.pages

import android.content.Context
import android.util.LruCache
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.platform.LocalContext
import com.aryan.reader.loadReaderTextureBitmap
import com.aryan.reader.shared.pdf.SharedPagePaper
import com.aryan.reader.shared.readerPaperGrainMatrix
import com.aryan.reader.shared.readerTextureIdForPage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Paper grain for the panels. There are twenty tiles in all, half of them for dark papers. */
private object PaperTiles {
    private val cache = LruCache<String, ImageBitmap>(20)

    fun cached(id: String): ImageBitmap? = cache[id]

    suspend fun load(context: Context, id: String): ImageBitmap? = cached(id)
        ?: withContext(Dispatchers.IO) { loadReaderTextureBitmap(context, id)?.also { cache.put(id, it) } }
}

/** Fills its bounds with paper. [paper] null is the page as printed. */
@Composable
internal fun Modifier.pagePaper(paper: SharedPagePaper?): Modifier {
    val context = LocalContext.current.applicationContext ?: LocalContext.current
    val tileId = paper?.let { readerTextureIdForPage(it.surface.id, it.color.isDark) }
    val tile by produceState(tileId?.let(PaperTiles::cached), tileId) {
        value = tileId?.let { PaperTiles.load(context, it) }
    }
    if (paper == null) return drawBehind { drawRect(Color.White) }
    val brush = tile?.let { ShaderBrush(ImageShader(it, TileMode.Repeated, TileMode.Repeated)) }
    // Applied while drawing, so that moving the strength slider does not make new bitmaps.
    val grain = readerPaperGrainMatrix(paper.theme.textureId)?.let { ColorFilter.colorMatrix(ColorMatrix(it)) }
    return drawBehind {
        drawRect(paper.color.background)
        if (brush != null && paper.textureAlpha > 0f) {
            drawRect(
                brush = brush,
                alpha = paper.textureAlpha,
                colorFilter = grain,
                blendMode = if (paper.color.isDark) BlendMode.Screen else BlendMode.Multiply,
            )
        }
    }
}
