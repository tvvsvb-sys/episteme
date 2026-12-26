package com.aryan.reader.library

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.platform.LocalContext
import com.aryan.reader.FileType
import com.aryan.reader.data.RecentFileItem
import com.aryan.reader.pdf.data.PdfAnnotationRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Books shown beside the one being continued. [written] is true when they hold the reader's ink. */
internal data class RecentBooks(val books: List<RecentFileItem>, val written: Boolean)

/**
 * Exercise books are the ones the reader has written in, newest first. Until there are any, the
 * place is used for the other books that were opened last.
 */
internal fun recentBooks(
    all: List<RecentFileItem>,
    continued: RecentFileItem?,
    writtenIds: Set<String>,
    limit: Int = 6,
): RecentBooks {
    val others = all.filter { it.bookId != continued?.bookId && it.isAvailable }.sortedByDescending { it.timestamp }
    val written = others.filter { it.bookId in writtenIds }
    if (written.isNotEmpty()) return RecentBooks(written.take(limit), written = true)
    val opened = others.filter { it.isRecent && (it.progressPercentage ?: 0f) > 0f }
    return RecentBooks(opened.take(limit), written = false)
}

@Composable
internal fun rememberRecentBooks(all: List<RecentFileItem>, continued: RecentFileItem?): RecentBooks {
    val context = LocalContext.current.applicationContext
    val writtenIds by produceState(emptySet<String>(), all) { value = booksWithInk(context, all) }
    return recentBooks(all, continued, writtenIds)
}

private suspend fun booksWithInk(context: Context, all: List<RecentFileItem>): Set<String> =
    withContext(Dispatchers.IO) {
        val notes = PdfAnnotationRepository(context)
        all.asSequence()
            .filter { it.type == FileType.PDF }
            .map { it.bookId }
            .filterTo(HashSet()) { notes.getAnnotationFilePath(it).length() > 0L }
    }
