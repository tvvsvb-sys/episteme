package com.aryan.reader.pdf.pages

import com.aryan.reader.pdf.data.VirtualPage
import com.aryan.reader.shared.pdf.SharedPagePattern
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PageLayoutsTest {
    @Test
    fun `an added page looks like the page before it`() {
        val layouts = layoutsWithNewPages(mapOf("pdf:0" to "grid:wide"), listOf("pdf:0", "blank:a", "blank:b"))
        assertEquals("grid:wide", layouts["blank:a"])
        assertEquals("grid:wide", layouts["blank:b"])
    }

    @Test
    fun `a page that has a layout keeps it`() {
        val layouts = mapOf("pdf:0" to "grid:wide", "blank:a" to "blank")
        assertEquals(layouts, layoutsWithNewPages(layouts, listOf("pdf:0", "blank:a")))
    }

    @Test
    fun `export uses the chosen lines and leaves empty pages empty`() {
        val page = VirtualPage.BlankPage("a", 1, 1, patternId = "ruled:narrow")
        assertEquals(SharedPagePattern.DOTTED, exportLayout(mapOf("blank:a" to "dotted:wide"), page, 1)?.pattern)
        assertEquals(SharedPagePattern.RULED, exportLayout(emptyMap(), page, 1)?.pattern)
        assertNull(exportLayout(mapOf("blank:a" to "blank"), page, 1))
        assertNull(exportLayout(emptyMap(), VirtualPage.PdfPage(0), 0))
    }
}
