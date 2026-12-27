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
package com.aryan.reader.pdf.pictures

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.util.LruCache
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import com.aryan.reader.data.withSidecarIoLock
import com.aryan.reader.data.writeJsonAtomically
import com.aryan.reader.pdf.data.VirtualPage
import java.io.File
import java.security.MessageDigest
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import timber.log.Timber

/**
 * A picture the reader put on a page. [x] and [width] are shares of the page's width, [y] of its
 * height; [aspect] is width by height, so the picture never gets out of shape.
 *
 * [page] names the page itself, not its place in the book, so adding or deleting other pages does
 * not move the picture.
 */
@Immutable
data class PagePicture(
    val id: String,
    val page: String,
    val x: Float,
    val y: Float,
    val width: Float,
    val aspect: Float,
)

const val MIN_PICTURE_WIDTH = 0.08f

/** Enough of a picture stays on the page to take hold of it. */
private const val HOLD = 0.04f

fun pageKey(page: VirtualPage?, pageIndex: Int): String = when (page) {
    is VirtualPage.BlankPage -> "blank:${page.id}"
    is VirtualPage.PdfPage -> "pdf:${page.pdfIndex}"
    null -> "pdf:$pageIndex"
}

fun PagePicture.movedBy(dx: Float, dy: Float): PagePicture =
    copy(x = (x + dx).coerceIn(HOLD - width, 1f - HOLD), y = (y + dy).coerceIn(-0.9f, 1f - HOLD))

fun PagePicture.resizedBy(dx: Float): PagePicture = copy(width = (width + dx).coerceIn(MIN_PICTURE_WIDTH, 1f))

/** In the middle of the page and never larger than most of it. [pageAspect] is width by height. */
fun newPicture(id: String, page: String, aspect: Float, pageAspect: Float): PagePicture {
    val width = minOf(0.6f, 0.6f * aspect / pageAspect)
    val height = width * pageAspect / aspect
    return PagePicture(id, page, (1f - width) / 2f, (1f - height) / 2f, width, aspect)
}

fun picturesToJson(pictures: List<PagePicture>): String = JSONArray().apply {
    pictures.forEach {
        put(
            JSONObject().put("id", it.id).put("page", it.page).put("x", it.x.toDouble()).put("y", it.y.toDouble())
                .put("width", it.width.toDouble()).put("aspect", it.aspect.toDouble())
        )
    }
}.toString()

fun picturesFromJson(json: String): List<PagePicture> {
    val array = JSONArray(json)
    return (0 until array.length()).mapNotNull { index ->
        val item = array.optJSONObject(index) ?: return@mapNotNull null
        val aspect = item.optDouble("aspect", 1.0).toFloat()
        PagePicture(
            id = item.optString("id").ifBlank { return@mapNotNull null },
            page = item.optString("page").ifBlank { return@mapNotNull null },
            x = item.optDouble("x", 0.2).toFloat(),
            y = item.optDouble("y", 0.2).toFloat(),
            width = item.optDouble("width", 0.6).toFloat().coerceIn(MIN_PICTURE_WIDTH, 1f),
            aspect = if (aspect.isFinite() && aspect > 0f) aspect else 1f,
        )
    }
}

/** The files behind the pictures: one list and one folder of images for each book. */
class PictureStore(context: Context, bookId: String) {
    private val folder = File(
        File(context.filesDir, "pictures"),
        MessageDigest.getInstance("SHA-256").digest(bookId.toByteArray()).joinToString("") { "%02x".format(it) }.take(40),
    )
    private val list = File(folder, "pictures.json")

    fun imageFile(id: String) = File(folder, "$id.img")

    fun load(): List<PagePicture> = list.withSidecarIoLock {
        if (list.exists()) runCatching { picturesFromJson(list.readText()) }.onFailure { Timber.e(it, "Unreadable pictures") }.getOrDefault(emptyList())
        else emptyList()
    }

    fun save(pictures: List<PagePicture>) = list.withSidecarIoLock {
        folder.mkdirs()
        list.writeJsonAtomically(picturesToJson(pictures))
    }

    /** Keeps an own, smaller copy, so the picture stays when the original is deleted. */
    fun import(context: Context, uri: Uri): Pair<String, Float>? {
        val bitmap = decode(context, uri) ?: return null
        val id = UUID.randomUUID().toString()
        folder.mkdirs()
        val format = if (bitmap.hasAlpha()) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG
        imageFile(id).outputStream().use { bitmap.compress(format, 90, it) }
        return id to bitmap.width.toFloat() / bitmap.height
    }

    private fun decode(context: Context, uri: Uri): Bitmap? = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val largest = maxOf(info.size.width, info.size.height)
                if (largest > MAX_SIDE) {
                    val scale = MAX_SIDE.toFloat() / largest
                    decoder.setTargetSize((info.size.width * scale).toInt().coerceAtLeast(1), (info.size.height * scale).toInt().coerceAtLeast(1))
                }
            }
        } else {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            var sample = 1
            while (maxOf(bounds.outWidth, bounds.outHeight) / sample > MAX_SIDE) sample *= 2
            context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
            }
        }
    }.onFailure { Timber.e(it, "Unable to read the picture") }.getOrNull()

    fun bitmap(id: String): Bitmap? = cache[id] ?: BitmapFactory.decodeFile(imageFile(id).path)?.also { cache.put(id, it) }

    fun delete(id: String) {
        cache.remove(id)
        imageFile(id).delete()
    }

    companion object {
        private const val MAX_SIDE = 1600

        /** Counted in kilobytes. */
        private val cache = object : LruCache<String, Bitmap>(48 * 1024) {
            override fun sizeOf(key: String, value: Bitmap) = value.byteCount / 1024
        }
    }
}

/** The pictures of the open book, and the one being arranged. */
@Stable
class PagePictures(private val context: Context, bookId: String, private val scope: CoroutineScope) {
    val store = PictureStore(context, bookId)
    var all: List<PagePicture> by mutableStateOf(emptyList())
        private set
    var selected: String? by mutableStateOf(null)
    private var saving: Job? = null

    init {
        scope.launch { all = withContext(Dispatchers.IO) { store.load() } + all }
    }

    fun add(uri: Uri, page: String, pageAspect: Float, onFailure: () -> Unit) {
        scope.launch {
            val (id, aspect) = withContext(Dispatchers.IO) { store.import(context, uri) } ?: return@launch onFailure()
            all = all + newPicture(id, page, aspect, pageAspect)
            selected = id
            save(wait = false)
        }
    }

    fun change(id: String, change: (PagePicture) -> PagePicture) {
        all = all.map { if (it.id == id) change(it) else it }
        save(wait = true)
    }

    fun delete(id: String) {
        all = all.filterNot { it.id == id }
        if (selected == id) selected = null
        save(wait = false)
        scope.launch(Dispatchers.IO) { store.delete(id) }
    }

    /** A picture being dragged is written once it rests. */
    private fun save(wait: Boolean) {
        saving?.cancel()
        saving = scope.launch {
            if (wait) delay(300)
            val pictures = all
            withContext(Dispatchers.IO + kotlinx.coroutines.NonCancellable) { store.save(pictures) }
        }
    }
}

/** Null outside the reader, and for documents that take no pictures. */
val LocalPagePictures = staticCompositionLocalOf<PagePictures?> { null }
