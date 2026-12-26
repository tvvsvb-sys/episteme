package com.aryan.reader.shared

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.aryan.reader.shared.pdf.SharedPagePattern
import com.aryan.reader.shared.ui.sharedReaderPaperIsDark
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ReaderPaperModelsTest {
    @Test
    fun `every surface combines with every colour under a unique id`() {
        val themes = ReaderPaperSurfaces.flatMap { surface ->
            ReaderPaperColor.entries.map { readerPaperTheme(surface, it) }
        }
        assertEquals(10 * 12, themes.size)
        assertEquals(themes.size, themes.map { it.id }.toSet().size)
        themes.forEach { theme ->
            val expected = readerTextureForId(theme.textureId)!!
                .let { if (theme.isDark) it.darkAssetPath else it.assetPath }
            assertEquals(expected, readerTextureAssetPath(theme.textureId), theme.id)
        }
    }

    @Test
    fun `paper colours flag darkness correctly and keep strong text contrast`() {
        ReaderPaperColor.entries.forEach { color ->
            assertEquals(sharedReaderPaperIsDark(color.background), color.isDark, color.id)
            val page = color.background.luminance() + 0.05f
            val text = color.text.luminance() + 0.05f
            assertTrue(maxOf(page, text) / minOf(page, text) >= 7f, color.id)
        }
    }

    @Test
    fun `only neutral papers switch tile with the page and the switch is stable`() {
        assertEquals("paper_linen_dark", readerTextureIdForPage("paper_linen", isDarkPage = true))
        assertEquals("paper_linen_dark", readerTextureIdForPage("paper_linen_dark", isDarkPage = true))
        assertEquals("paper_linen", readerTextureIdForPage("paper_linen_dark", isDarkPage = false))
        listOf(null, "slate", "slate_dark", ReaderTexture.NATURAL_WHITE.id, "file:/x_dark.png").forEach {
            assertEquals(it, readerTextureIdForPage(it, isDarkPage = true))
        }
        assertNull(readerTextureForId("slate_dark"))
        assertEquals("Linen", readerTextureDisplayName("paper_linen_dark"))
    }

    @Test
    fun `saved custom papers survive sanitizing and pick the tile for their page`() {
        val saved = readerPaperTheme(ReaderTexture.LINEN, ReaderPaperColor.SAGE, isCustom = true)
        assertEquals(listOf(saved), listOf(saved, saved).sanitizeCustomReaderThemes())
        val darkened = saved.copy(backgroundColor = Color.Black, textColor = Color.White, isDark = true)
        assertEquals("paper_linen_dark", listOf(darkened).sanitizeCustomReaderThemes().single().textureId)
        val existing = saved.copy(id = "old", textureId = ReaderTexture.CANVAS.id, isDark = true)
        assertEquals(existing, listOf(existing).sanitizeCustomReaderThemes().single())
    }

    @Test
    fun `presets resolve from epub and pdf theme ids`() {
        assertEquals(12, ReaderPaperPreset.entries.size)
        assertEquals(12, ReaderPaperPreset.entries.map { it.theme.copy(id = "", name = "") }.toSet().size)
        ReaderPaperPreset.entries.forEach { preset ->
            assertEquals(preset, ReaderPaperPreset.forThemeId(BuiltInReaderThemes.single { it.id == preset.theme.id }.id))
            assertEquals(preset, ReaderPaperPreset.forThemeId("pdf_${preset.theme.id}"))
        }
        assertEquals(SharedPagePattern.CORNELL, ReaderPaperPreset.CORNELL_NOTES.pattern.pattern)
        assertNull(ReaderPaperPreset.forThemeId("sepia"))
        assertNull(ReaderPaperPreset.forThemeId(null))
    }
}
