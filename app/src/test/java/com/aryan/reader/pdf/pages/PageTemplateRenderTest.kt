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

import android.graphics.Bitmap
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.font.createFontFamilyResolver
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.test.core.app.ApplicationProvider
import com.aryan.reader.androidSharedStringResolver
import com.aryan.reader.shared.ReaderPaperColor
import com.aryan.reader.shared.pdf.SharedPagePattern
import com.aryan.reader.shared.pdf.SharedPagePatternSpec
import com.aryan.reader.shared.ui.sharedPagePatternDrawing
import java.io.File
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Saves every template at real size, in the shapes and colours that strain it most. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = android.app.Application::class)
class PageTemplateRenderTest {
    private val context = ApplicationProvider.getApplicationContext<android.app.Application>()
    private val density = Density(1f)
    private val measurer = TextMeasurer(createFontFamilyResolver(context), density, LayoutDirection.Ltr, cacheSize = 0)

    private fun render(pattern: SharedPagePattern, paper: ReaderPaperColor, width: Int, height: Int, name: String) {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val size = Size(width.toFloat(), height.toFloat())
        val drawing = sharedPagePatternDrawing(
            SharedPagePatternSpec(pattern), paper.isDark, size, density, measurer, androidSharedStringResolver(context),
        )
        CanvasDrawScope().draw(density, LayoutDirection.Ltr, Canvas(bitmap.asImageBitmap()), size) {
            drawRect(paper.background)
            drawing.draw(this, Offset.Zero)
        }
        val folder = File("build/reports/page-templates").apply { mkdirs() }
        File(folder, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test
    fun `every template in every shape`() {
        SharedPagePattern.entries.drop(1).forEach { pattern ->
            render(pattern, ReaderPaperColor.WHITE, 900, 1273, "${pattern.id}-portrait")
            render(pattern, ReaderPaperColor.KRAFT, 1273, 900, "${pattern.id}-landscape")
            render(pattern, ReaderPaperColor.NEAR_BLACK, 1273, 716, "${pattern.id}-slide")
            render(pattern, ReaderPaperColor.SLATE, 700, 1273, "${pattern.id}-narrow")
        }
    }
}
