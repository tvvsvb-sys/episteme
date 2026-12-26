package com.aryan.reader.pdf

import androidx.compose.ui.graphics.Color
import com.aryan.reader.pdf.data.PdfAnnotation
import com.aryan.reader.pdf.data.VirtualPage
import com.aryan.reader.shared.ReaderPaperPreset
import com.aryan.reader.shared.pdf.SharedPageStyle
import org.json.JSONArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PdfPageAnnotationRemappingTest {

    @Test
    fun `bookmark follows its pdf page when a blank page is inserted`() {
        val current = listOf(VirtualPage.PdfPage(0), VirtualPage.PdfPage(1))
        val updated = listOf(
            VirtualPage.PdfPage(0),
            VirtualPage.BlankPage("inserted", 595, 842),
            VirtualPage.PdfPage(1),
        )

        val result = remapPdfBookmarksJsonForLayoutChange(
            currentLayout = current,
            updatedLayout = updated,
            currentBookmarksJson = "[{\"pageIndex\":1,\"title\":\"Page\",\"totalPages\":2}]",
        )

        val bookmark = JSONArray(result).getJSONObject(0)
        assertEquals(2, bookmark.getInt("pageIndex"))
        assertEquals(3, bookmark.getInt("totalPages"))
    }

    @Test
    fun `bookmark is retained on the nearest page when its generated page is removed`() {
        val current = listOf(
            VirtualPage.PdfPage(0),
            VirtualPage.BlankPage("generated", 595, 842),
            VirtualPage.PdfPage(1),
        )
        val updated = listOf(VirtualPage.PdfPage(0), VirtualPage.PdfPage(1))

        val result = remapPdfBookmarksJsonForLayoutChange(
            currentLayout = current,
            updatedLayout = updated,
            currentBookmarksJson = "[{\"pageIndex\":1,\"title\":\"Generated\",\"totalPages\":3}]",
        )

        val bookmark = JSONArray(result).getJSONObject(0)
        assertEquals(1, bookmark.getInt("pageIndex"))
        assertEquals(2, bookmark.getInt("totalPages"))
    }

    @Test
    fun `auto pruning refuses to remove a bookmarked generated page`() {
        val page = VirtualPage.BlankPage("generated", 595, 842)

        assertFalse(
            shouldAutoPrunePdfBlankPage(
                lastPage = page,
                currentLastIndex = 2,
                highestRequiredTextPageIndex = 0,
                hasText = false,
                hasAnnotations = false,
                hasTextBoxes = false,
                hasHighlights = false,
                hasBookmark = true,
            )
        )
        assertTrue(
            shouldAutoPrunePdfBlankPage(
                lastPage = page,
                currentLastIndex = 2,
                highestRequiredTextPageIndex = 0,
                hasText = false,
                hasAnnotations = false,
                hasTextBoxes = false,
                hasHighlights = false,
                hasBookmark = false,
            )
        )
    }

    @Test
    fun `page style changes only the chosen added page`() {
        val blank = VirtualPage.BlankPage("a", 595, 842)
        val layout = listOf(VirtualPage.PdfPage(0), blank, VirtualPage.BlankPage("b", 595, 842))
        val style = ReaderPaperPreset.DOT_JOURNAL.style

        val updated = withPdfBlankPageStyle(layout, 1, style)

        assertEquals(style, (updated[1] as VirtualPage.BlankPage).style)
        assertEquals(layout[2], updated[2])
        assertEquals(layout, withPdfBlankPageStyle(layout, 0, style))
        assertEquals(layout, withPdfBlankPageStyle(updated, 1, SharedPageStyle()))
    }

    @Test
    fun `handwriting stays with its added page while pages are added moved and deleted around it`() {
        fun added(id: String) = VirtualPage.BlankPage(id, 595, 842).withStyle(ReaderPaperPreset.NOTEBOOK.style)
        fun written(page: Int, id: String) =
            PdfAnnotation(id = id, type = AnnotationType.INK, inkType = InkType.PEN, pageIndex = page, points = emptyList(), color = Color.Black, strokeWidth = 1f)

        val start = listOf(VirtualPage.PdfPage(0), added("mine"), VirtualPage.PdfPage(1))
        val steps = listOf(
            // Another page before it, one after it, then a page moved past it, then a neighbour deleted.
            listOf(VirtualPage.PdfPage(0), added("before"), added("mine"), VirtualPage.PdfPage(1)),
            listOf(VirtualPage.PdfPage(0), added("before"), added("mine"), added("after"), VirtualPage.PdfPage(1)),
            listOf(VirtualPage.PdfPage(0), added("mine"), added("after"), added("before"), VirtualPage.PdfPage(1)),
            listOf(VirtualPage.PdfPage(0), added("after"), VirtualPage.PdfPage(1), added("mine")),
            // A new look is not a new page.
            listOf(VirtualPage.PdfPage(0), added("after"), VirtualPage.PdfPage(1), added("mine").withStyle(SharedPageStyle())),
        )
        var layout: List<VirtualPage> = start
        var ink = mapOf(1 to listOf(written(1, "answer")), 2 to listOf(written(2, "book note")))
        steps.forEach { next ->
            ink = remapPdfAnnotationsForLayoutChange(layout, next, ink)
            layout = next
            fun pageOf(id: String) = ink.entries.single { (_, list) -> list.any { it.id == id } }.also { (page, list) ->
                assertEquals(page, list.single { it.id == id }.pageIndex)
            }.key
            assertEquals("mine", (layout[pageOf("answer")] as VirtualPage.BlankPage).id)
            assertEquals(VirtualPage.PdfPage(1), layout[pageOf("book note")])
        }

        // Deleting the page itself takes its handwriting along and nothing else.
        val without = layout.dropLast(1)
        assertEquals(listOf("book note"), remapPdfAnnotationsForLayoutChange(layout, without, ink).values.flatten().map { it.id })
    }
}
