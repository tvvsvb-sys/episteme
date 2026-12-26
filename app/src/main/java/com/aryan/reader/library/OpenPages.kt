package com.aryan.reader.library

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.ParcelFileDescriptor
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.graphics.createBitmap
import com.aryan.reader.FileType
import com.aryan.reader.data.RecentFileItem
import com.aryan.reader.pdf.PdfAnnotationLayer
import com.aryan.reader.pdf.PdfiumCoreProvider
import com.aryan.reader.pdf.PdfiumEngineProvider
import com.aryan.reader.pdf.data.PageLayoutRepository
import com.aryan.reader.pdf.data.PdfAnnotation
import com.aryan.reader.pdf.data.PdfAnnotationRepository
import com.aryan.reader.pdf.data.VirtualPage
import com.aryan.reader.shared.LocalEInkDisplay
import com.aryan.reader.shared.LocalEInkImageColorFilter
import io.legere.pdfiumandroid.suspend.PdfDocumentKt
import java.io.File
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import timber.log.Timber

/** One page as it was left: the printed page, with the reader's own ink drawn over it. */
internal class OpenPage(val index: Int, val image: Bitmap?, val ink: List<PdfAnnotation>)

internal class OpenPages(val left: OpenPage?, val right: OpenPage?, val pageCount: Int, val lastPage: Int)

/** The pair that lies open at [page] when pages 2 and 3 face each other. The first page is alone. */
internal fun facingPages(page: Int, pageCount: Int): Pair<Int?, Int?> {
    if (pageCount <= 0) return null to null
    val open = page.coerceIn(0, pageCount - 1)
    val left = if (open % 2 == 1) open else open - 1
    return left.takeIf { it >= 0 } to (left + 1).takeIf { it < pageCount }
}

/** [loading] keeps the place of the pages with blank paper, so nothing moves when they arrive. */
internal data class OpenPagesState(val pages: OpenPages? = null, val loading: Boolean = false)

/** The last pair shown, so coming back from a book never starts with empty paper. */
private var lastShown: Pair<String, OpenPages>? = null

@Composable
internal fun rememberOpenPages(item: RecentFileItem?): State<OpenPagesState> {
    val context = LocalContext.current.applicationContext
    val first = remember(item?.bookId) {
        OpenPagesState(lastShown?.takeIf { it.first == item?.bookId }?.second, loading = item.canShowPages())
    }
    return produceState(first, item?.bookId, item?.lastPage, item?.timestamp) {
        val pages = item?.let { loadOpenPages(context, it) }
        if (pages != null) lastShown = item.bookId to pages
        value = OpenPagesState(pages)
    }
}

private fun RecentFileItem?.canShowPages() = this != null && type == FileType.PDF && isAvailable && uriString != null

private const val PagePixels = 760

internal suspend fun loadOpenPages(context: Context, item: RecentFileItem): OpenPages? {
    if (!item.canShowPages()) return null
    val uri = item.uriString?.let(Uri::parse) ?: return null
    return withContext(Dispatchers.IO) {
        try {
            val ink = PdfAnnotationRepository(context).loadAnnotations(item.bookId)
            openPdf(context, uri)?.use { file ->
                PdfiumEngineProvider.withPdfiumBackground {
                    val document = PdfiumCoreProvider.core.newDocument(file)
                    try {
                        val layout = PageLayoutRepository(context).loadLayout(item.bookId, document.getPageCount())
                        val last = (item.lastPage ?: 0).coerceIn(0, (layout.size - 1).coerceAtLeast(0))
                        val (left, right) = facingPages(last, layout.size)
                        val images = listOf(left, right).map { index ->
                            // Pages the reader added are blank paper; only their ink is shown.
                            (index?.let(layout::get) as? VirtualPage.PdfPage)?.let { drawPage(document, it.pdfIndex) }
                        }
                        OpenPages(
                            left?.let { OpenPage(it, images[0], ink[it].orEmpty()) },
                            right?.let { OpenPage(it, images[1], ink[it].orEmpty()) },
                            layout.size,
                            last,
                        )
                    } finally {
                        document.close()
                    }
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Locked or missing files simply show their cover instead.
            Timber.w(e, "Open pages unavailable for ${item.bookId}")
            null
        }
    }
}

private suspend fun drawPage(document: PdfDocumentKt, index: Int): Bitmap? {
    val page = document.openPage(index) ?: return null
    return try {
        val ratio = page.getPageWidthPoint().toFloat() / page.getPageHeightPoint().coerceAtLeast(1)
        val width = (PagePixels * ratio).roundToInt().coerceIn(1, PagePixels * 2)
        createBitmap(width, PagePixels).also {
            it.eraseColor(android.graphics.Color.WHITE)
            page.renderPageBitmap(it, 0, 0, width, PagePixels, false)
        }
    } finally {
        page.close()
    }
}

private fun openPdf(context: Context, uri: Uri): ParcelFileDescriptor? =
    if (uri.scheme == "file") {
        uri.path?.let(::File)?.takeIf(File::isFile)?.let { ParcelFileDescriptor.open(it, ParcelFileDescriptor.MODE_READ_ONLY) }
    } else {
        context.contentResolver.openFileDescriptor(uri, "r")
    }

private val SpreadShape = RoundedCornerShape(5.dp)
internal const val SpreadRatio = BookCoverRatio * 2

/** Paper keeping the place of pages that are still being read from the file. */
@Composable
internal fun BlankPagesPreview(modifier: Modifier = Modifier) {
    Box(modifier.aspectRatio(SpreadRatio).clip(SpreadShape).background(Color.White.copy(alpha = 0.6f)))
}

/** The open book in miniature. The caller gives it a height; its width follows the pages. */
@Composable
internal fun OpenPagesPreview(pages: OpenPages, modifier: Modifier = Modifier) {
    val shadow = libraryColors.shadow
    val plain = LocalEInkDisplay.current.enabled
    val sample = pages.left?.image ?: pages.right?.image
    val ratio = sample?.let { it.width.toFloat() / it.height } ?: BookCoverRatio
    val shown = listOfNotNull(pages.left, pages.right)
    Box(modifier.aspectRatio(ratio * shown.size.coerceAtLeast(1)), contentAlignment = Alignment.Center) {
        Row(
            Modifier.fillMaxSize()
                .then(if (plain) Modifier else Modifier.shadow(7.dp, SpreadShape, ambientColor = shadow, spotColor = shadow))
                .clip(SpreadShape)
                .background(Color.White),
        ) {
            shown.forEachIndexed { position, page ->
                PageFace(page, spine = shown.size == 2 && !plain, onLeft = position == 0, Modifier.weight(1f).fillMaxHeight())
            }
        }
    }
}

@Composable
private fun PageFace(page: OpenPage, spine: Boolean, onLeft: Boolean, modifier: Modifier) {
    BoxWithConstraints(
        modifier.drawWithContent {
            drawContent()
            if (spine) {
                val dark = Color(0xFF121A16)
                val stops = arrayOf(0f to dark.copy(alpha = 0.22f), 0.04f to dark.copy(alpha = 0.07f), 0.13f to Color.Transparent)
                drawRect(
                    if (onLeft) {
                        Brush.horizontalGradient(*stops, startX = size.width, endX = 0f)
                    } else {
                        Brush.horizontalGradient(*stops)
                    },
                )
            }
        },
    ) {
        page.image?.let {
            Image(
                it.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.FillBounds,
                colorFilter = LocalEInkImageColorFilter.current,
                modifier = Modifier.fillMaxSize(),
            )
        }
        PdfAnnotationLayer(
            actualBitmapWidthPx = constraints.maxWidth,
            actualBitmapHeightPx = constraints.maxHeight,
            annotationsProvider = { page.ink },
            drawingState = null,
            centeringOffsetX = 0f,
            centeringOffsetY = 0f,
            pageIndex = page.index,
        )
    }
}
