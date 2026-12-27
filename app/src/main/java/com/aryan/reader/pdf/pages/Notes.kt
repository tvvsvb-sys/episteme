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
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Shader
import android.graphics.pdf.PdfDocument
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.edit
import com.aryan.reader.loadCustomThemes
import com.aryan.reader.loadReaderTextureBitmap
import com.aryan.reader.pdf.SETTINGS_PREFS_NAME
import com.aryan.reader.pdf.loadPdfLocalThemeId
import com.aryan.reader.pdf.loadPdfThemeId
import com.aryan.reader.pdf.loadPdfThemeIsLocal
import com.aryan.reader.shared.BuiltInPdfReaderThemes
import com.aryan.reader.shared.ReaderTheme
import com.aryan.reader.shared.pdf.SharedPagePatternSpec
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

/** Notes are ordinary PDFs of one empty page, so everything a book can do works on them. */
private const val NOTE_IDS_KEY = "note_book_ids"

/** A4, in points. */
private const val NOTE_WIDTH = 595
private const val NOTE_HEIGHT = 842

fun isNote(context: Context, bookId: String): Boolean =
    context.getSharedPreferences(SETTINGS_PREFS_NAME, Context.MODE_PRIVATE)
        .getStringSet(NOTE_IDS_KEY, emptySet()).orEmpty().contains(bookId)

fun rememberNote(context: Context, bookId: String) {
    val prefs = context.getSharedPreferences(SETTINGS_PREFS_NAME, Context.MODE_PRIVATE)
    prefs.edit { putStringSet(NOTE_IDS_KEY, prefs.getStringSet(NOTE_IDS_KEY, emptySet()).orEmpty() + bookId) }
}

/** What a new note is called until its reader names it. */
fun suggestedNoteName(title: String, now: Date = Date()): String = "$title ${SimpleDateFormat("d MMM yyyy", Locale.getDefault()).format(now)}"

/** A name that every file system takes. */
internal fun noteFileName(name: String): String =
    name.map { if (it.isLetterOrDigit() || it in " -_.()") it else ' ' }.joinToString("").trim().trimEnd('.').take(80).ifBlank { "Note" }

/** Writes an empty note called [name]. No two notes have the same bytes, as books are told apart by them. */
fun writeEmptyNote(context: Context, name: String): File {
    val folder = File(context.cacheDir, "notes").apply { mkdirs() }
    val file = File(folder, "${noteFileName(name)}.pdf")
    val document = PdfDocument()
    try {
        document.finishPage(document.startPage(PdfDocument.PageInfo.Builder(NOTE_WIDTH, NOTE_HEIGHT, 1).create()))
        file.outputStream().use {
            document.writeTo(it)
            it.write("\n%${UUID.randomUUID()}\n".toByteArray())
        }
    } finally {
        document.close()
    }
    return file
}

/** The colours [bookId] is read in, or null for the page as printed. */
private fun themeOf(context: Context, bookId: String): ReaderTheme? {
    val local = if (loadPdfThemeIsLocal(context, bookId)) loadPdfLocalThemeId(context, bookId) else null
    val id = local ?: loadPdfThemeId(context)
    return bookPaperTheme(id) ?: (BuiltInPdfReaderThemes + loadCustomThemes(context)).find { it.id == id }
}

/** Paper for exported pages without print, small enough to repeat on every page. */
class ExportPaper(val width: Int, val height: Int, val pixels: IntArray)

/** Null when the page stays white. In books only a real paper counts, as their print is exported unchanged. */
fun exportPaper(context: Context, bookId: String, layout: SharedPagePatternSpec? = null): ExportPaper? {
    val theme = themeOf(context, bookId)?.takeIf { it.backgroundColor.isSpecified && (isNote(context, bookId) || it.isTintingPaper()) }
    val strength = if (theme == null) 0f else bookTextureAlpha(theme, globalTransparency = 0f)
    val tile = if (theme != null && strength > 0f) loadReaderTextureBitmap(context, theme.textureId)?.asAndroidBitmap() else null
    if (tile == null && layout == null && (theme == null || theme.backgroundColor == Color.White)) return null
    // Thin lines need more dots than plain paper.
    val width = if (layout == null) NOTE_WIDTH else NOTE_WIDTH * 3 / 2
    val height = if (layout == null) NOTE_HEIGHT else NOTE_HEIGHT * 3 / 2
    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    canvas.drawColor((theme?.backgroundColor ?: Color.White).toArgb())
    if (tile != null) {
        val paint = Paint().apply {
            shader = BitmapShader(tile, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
            alpha = (strength * 255).toInt()
            xfermode = PorterDuffXfermode(if (theme?.isDark == true) PorterDuff.Mode.SCREEN else PorterDuff.Mode.MULTIPLY)
        }
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)
    }
    if (layout != null) drawLayout(context, bitmap, layout, isDarkPaper = theme?.isDark == true)
    val pixels = IntArray(width * height)
    bitmap.getPixels(pixels, 0, width, 0, 0, width, height)
    bitmap.recycle()
    return ExportPaper(width, height, pixels)
}
