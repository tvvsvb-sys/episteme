package com.aryan.reader.pdf.pages

import androidx.compose.ui.graphics.Color
import com.aryan.reader.shared.BuiltInPdfReaderThemes
import com.aryan.reader.shared.ReaderPaperColor
import com.aryan.reader.shared.ReaderTexture
import com.aryan.reader.shared.pdf.SharedPagePaper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BookPaperTest {
    private val paperId = DefaultBookPaper.theme.id

    @Test
    fun `a book opens on textured paper until something else is chosen`() {
        assertEquals(paperId, initialBookThemeId(null, isPaperKnown = false))
        assertNotNull(bookPaperTheme(paperId)?.textureId)
        assertTrue(DefaultBookPaper.textureAlpha > 0f)
    }

    @Test
    fun `an old no theme gives way once and a real choice never does`() {
        assertEquals(paperId, initialBookThemeId("no_theme", isPaperKnown = false))
        assertEquals("no_theme", initialBookThemeId("no_theme", isPaperKnown = true))
        listOf("reverse", "sepia", "pdf_fabric_texture", AS_PRINTED_THEME_ID).forEach {
            assertEquals(it, initialBookThemeId(it, isPaperKnown = false))
        }
    }

    @Test
    fun `as printed names no theme so the page stays plain`() {
        assertNull(bookPaperTheme(AS_PRINTED_THEME_ID))
        assertNull(BuiltInPdfReaderThemes.find { it.id == AS_PRINTED_THEME_ID })
    }

    @Test
    fun `light papers tint the page and leave white alone`() {
        val white = DefaultBookPaper.theme
        assertTrue(white.isTintingPaper())
        assertNull(white.paperTintFilter())
        val cream = SharedPagePaper(ReaderTexture.LAID, ReaderPaperColor.CREAM).theme
        assertTrue(cream.isTintingPaper())
        assertNotNull(cream.paperTintFilter())
        assertFalse(SharedPagePaper(color = ReaderPaperColor.NEAR_BLACK).theme.isTintingPaper())
        assertFalse(BuiltInPdfReaderThemes.any { it.isTintingPaper() })
        assertEquals(Color.White, white.backgroundColor)
    }

    @Test
    fun `a paper keeps its own strength and older themes the shared one`() {
        assertEquals(0.4f, bookTextureAlpha(DefaultBookPaper.copy(strength = 40).theme, globalTransparency = 0.9f))
        assertEquals(1f, bookTextureAlpha(DefaultBookPaper.copy(strength = 200).theme, globalTransparency = 0.9f))
        assertEquals(0.75f, bookTextureAlpha(BuiltInPdfReaderThemes.last(), globalTransparency = 0.25f))
    }

    @Test
    fun `light paper lies on the desk and does not light up the screen`() {
        val desk = Color(0xFF1E2522)
        assertEquals(desk, DefaultBookPaper.theme.colorAroundPage(desk))
        assertEquals(desk, BuiltInPdfReaderThemes.first { it.id == "no_theme" }.colorAroundPage(desk))
        assertTrue(BuiltInPdfReaderThemes.first { it.id == "sepia" }.colorAroundPage(desk) != desk)
    }
}
