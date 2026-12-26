package com.aryan.reader.library

import androidx.compose.ui.unit.IntSize
import com.aryan.reader.FileType
import com.aryan.reader.data.RecentFileItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LibraryRulesTest {
    private fun book(id: String, opened: Long, progress: Float = 10f, available: Boolean = true) = RecentFileItem(
        bookId = id,
        uriString = null,
        type = FileType.PDF,
        displayName = id,
        timestamp = opened,
        progressPercentage = progress,
        isAvailable = available,
    )

    @Test
    fun `the first page lies open alone and later pages face each other`() {
        assertEquals(null to 0, facingPages(0, 10))
        assertEquals(1 to 2, facingPages(1, 10))
        assertEquals(1 to 2, facingPages(2, 10))
        assertEquals(9 to null, facingPages(9, 10))
        assertEquals(9 to null, facingPages(40, 10))
        assertEquals(null to null, facingPages(0, 0))
    }

    @Test
    fun `books with handwriting come first and the continued book is not repeated`() {
        val books = listOf(book("open", 4), book("read", 3), book("written", 1), book("written-later", 2))
        val recent = recentBooks(books, continued = books[0], writtenIds = setOf("open", "written", "written-later"))
        assertTrue(recent.written)
        assertEquals(listOf("written-later", "written"), recent.books.map { it.bookId })
    }

    @Test
    fun `without handwriting the other started books are offered`() {
        val books = listOf(book("open", 9), book("started", 5), book("untouched", 6, progress = 0f), book("cloud", 7, available = false))
        val recent = recentBooks(books, continued = books[0], writtenIds = emptySet())
        assertFalse(recent.written)
        assertEquals(listOf("started"), recent.books.map { it.bookId })
    }

    @Test
    fun `a book found by name and by its text is in both result lists`() {
        val books = listOf(book("Space atlas", 3), book("Botany", 2), book("Space poems", 1))
        val (byName, inside) = splitSearchResults(books, foundInside = setOf("Space atlas", "Botany"), query = " space ")
        assertEquals(listOf("Space atlas", "Space poems"), byName.map { it.bookId })
        assertEquals(listOf("Space atlas", "Botany"), inside.map { it.bookId })
    }

    @Test
    fun `phones get the dock and landscape tablets the full side bar`() {
        assertEquals(LibraryLayout.COMPACT, libraryLayout(390f))
        assertEquals(LibraryLayout.MEDIUM, libraryLayout(800f))
        assertEquals(LibraryLayout.WIDE, libraryLayout(1280f))
    }

    @Test
    fun `an opening book keeps its shape and stays inside the window`() {
        for (window in listOf(IntSize(1280, 800), IntSize(390, 844))) {
            for (ratio in listOf(BookCoverRatio, SpreadRatio)) {
                val target = openTarget(window, ratio)
                assertEquals(ratio, target.width / target.height, 0.001f)
                assertTrue(target.left >= 0f && target.top >= 0f)
                assertTrue(target.right <= window.width && target.bottom <= window.height)
            }
        }
    }
}
