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

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import android.graphics.RectF
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import com.aryan.reader.shared.pdf.SharedBoldStrength
import com.aryan.reader.shared.pdf.SharedBoldWordStarts
import com.aryan.reader.shared.pdf.boldWordStartRanges
import timber.log.Timber

private const val BOLD_ON_KEY = "pdf_bold_word_starts"
private const val BOLD_STRENGTH_KEY = "pdf_bold_word_strength"
private const val BOLD_AMOUNT_KEY = "pdf_bold_word_amount"

/** The setting for all PDFs. Pages read it, so changing it draws them again. */
object BoldWordStarts {
    var settings: SharedBoldWordStarts by mutableStateOf(SharedBoldWordStarts())
        private set
    private var isLoaded = false

    fun load(context: Context) {
        if (isLoaded) return
        isLoaded = true
        val prefs = context.getSharedPreferences(SETTINGS_PREFS_NAME, Context.MODE_PRIVATE)
        settings = SharedBoldWordStarts(
            isOn = prefs.getBoolean(BOLD_ON_KEY, false),
            strength = SharedBoldStrength.fromId(prefs.getString(BOLD_STRENGTH_KEY, null)),
            amount = prefs.getFloat(BOLD_AMOUNT_KEY, SharedBoldWordStarts.DEFAULT_AMOUNT).let {
                it.coerceIn(SharedBoldWordStarts.AmountRange.start, SharedBoldWordStarts.AmountRange.endInclusive)
            },
        )
    }

    fun change(context: Context, value: SharedBoldWordStarts) {
        settings = value
        context.getSharedPreferences(SETTINGS_PREFS_NAME, Context.MODE_PRIVATE).edit {
            putBoolean(BOLD_ON_KEY, value.isOn)
            putString(BOLD_STRENGTH_KEY, value.strength.id)
            putFloat(BOLD_AMOUNT_KEY, value.amount)
        }
    }
}

/** The boxes of one page, looked up once and used for the page and all its enlarged parts. */
internal class BoldWordBoxes(private val amount: Float) {
    private val mutex = kotlinx.coroutines.sync.Mutex()
    private var boxes: List<RectF>? = null

    suspend fun of(page: ReaderPage): List<RectF> {
        mutex.lock()
        try {
            return boxes ?: page.boldWordBoxes(amount).also { boxes = it }
        } finally {
            mutex.unlock()
        }
    }
}

/** Fine enough that a rounded box is never off by a visible amount. */
private const val UNIT = 20_000

/**
 * Where the bold parts are on this page, as shares of its width and height. Empty for scans, which
 * have no text, and for rotated pages, where the letters are not thickened along the line.
 */
internal suspend fun ReaderPage.boldWordBoxes(amount: Float): List<RectF> = try {
    if (getPageRotation() != 0) emptyList() else openTextPage().use { textPage ->
        val count = textPage.textPageCountChars()
        val text = if (count > 0) textPage.textPageGetText(0, count).orEmpty() else ""
        boldWordStartRanges(text, amount).mapNotNull { letters ->
            val first = textPage.textPageGetCharBox(letters.first) ?: return@mapNotNull null
            val last = textPage.textPageGetCharBox(letters.last) ?: return@mapNotNull null
            // A word broken over two lines has its end before its start.
            if (last.right <= first.left) return@mapNotNull null
            val area = RectF(
                first.left, maxOf(first.top, first.bottom, last.top, last.bottom),
                last.right, minOf(first.top, first.bottom, last.top, last.bottom),
            )
            val box = mapRectToDevice(0, 0, UNIT, UNIT, 0, area)
            RectF(
                minOf(box.left, box.right) / UNIT.toFloat(), minOf(box.top, box.bottom) / UNIT.toFloat(),
                maxOf(box.left, box.right) / UNIT.toFloat(), maxOf(box.top, box.bottom) / UNIT.toFloat(),
            )
        }
    }
} catch (e: Exception) {
    if (e is kotlinx.coroutines.CancellationException) throw e
    Timber.w(e, "No word boxes for bold word starts")
    emptyList()
}

/**
 * Thickens the letters inside [boxes] by drawing them again, moved a little to both sides, and keeping
 * the darker dot, or the lighter one where the print is light on dark. It works on the finished picture,
 * so it suits any font and never touches the text, the search or the file.
 *
 * [bitmap] shows a part of a page of [pageWidth] by [pageHeight], beginning at [left] and [top].
 */
internal fun thickenWordStarts(
    bitmap: Bitmap, left: Int, top: Int, pageWidth: Int, pageHeight: Int, boxes: List<RectF>, weight: Float,
) {
    if (boxes.isEmpty() || bitmap.width == 0 || bitmap.height == 0) return
    val source = bitmap.copy(Bitmap.Config.ARGB_8888, false) ?: return
    try {
        val canvas = Canvas(bitmap)
        val darker = Paint(Paint.FILTER_BITMAP_FLAG).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.DARKEN) }
        val lighter = Paint(Paint.FILTER_BITMAP_FLAG).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.LIGHTEN) }
        val from = Rect()
        val to = RectF()
        for (box in boxes) {
            val height = (box.bottom - box.top) * pageHeight
            from.set(
                (box.left * pageWidth - left).toInt(), (box.top * pageHeight - top).toInt() - 1,
                (box.right * pageWidth - left).toInt() + 1, (box.bottom * pageHeight - top).toInt() + 1,
            )
            if (!from.intersect(0, 0, source.width, source.height)) continue
            val shift = maxOf(0.5f, weight * height)
            val paint = if (isLight(source, from)) darker else lighter
            to.set(from)
            to.offset(shift, 0f)
            canvas.drawBitmap(source, from, to, paint)
            to.set(from)
            to.offset(-shift / 3f, 0f)
            canvas.drawBitmap(source, from, to, paint)
        }
    } finally {
        source.recycle()
    }
}

/** Whether the paper behind the letters is light. A few dots along the middle and edges tell. */
private fun isLight(bitmap: Bitmap, area: Rect): Boolean {
    var sum = 0f
    var count = 0
    val stepX = maxOf(1, area.width() / 8)
    val stepY = maxOf(1, area.height() / 4)
    var y = area.top
    while (y < area.bottom) {
        var x = area.left
        while (x < area.right) {
            val color = bitmap.getPixel(x, y)
            sum += 0.2126f * (color shr 16 and 0xFF) + 0.7152f * (color shr 8 and 0xFF) + 0.0722f * (color and 0xFF)
            count++
            x += stepX
        }
        y += stepY
    }
    return count == 0 || sum / count >= 128f
}
