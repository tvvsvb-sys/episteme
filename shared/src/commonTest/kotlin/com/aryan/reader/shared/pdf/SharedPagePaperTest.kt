package com.aryan.reader.shared.pdf

import com.aryan.reader.shared.ReaderPaperColor
import com.aryan.reader.shared.ReaderPaperPreset
import com.aryan.reader.shared.ReaderPaperSurfaces
import com.aryan.reader.shared.ReaderTexture
import com.aryan.reader.shared.readerTextureGrain
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class SharedPagePaperTest {
    private val sage = SharedPagePaper(ReaderTexture.LINEN, ReaderPaperColor.SAGE)

    @Test
    fun `every paper round trips through one short id`() {
        ReaderPaperSurfaces.forEach { surface ->
            ReaderPaperColor.entries.forEach { color ->
                listOf(0, 100, 200).forEach { strength ->
                    val paper = SharedPagePaper(surface, color, strength)
                    assertEquals(paper, SharedPagePaper.fromStorageId(paper.toStorageId()))
                }
            }
        }
        assertEquals("paper_linen/sage/100", sage.toStorageId())
    }

    @Test
    fun `ids from other versions fall back softly and missing ones follow the book`() {
        assertNull(SharedPagePaper.fromStorageId(null))
        assertNull(SharedPagePaper.fromStorageId(""))
        assertEquals(sage, SharedPagePaper.fromStorageId("paper_linen/sage"))
        assertEquals(sage.copy(strength = 200), SharedPagePaper.fromStorageId("paper_linen/sage/950"))
        assertEquals(
            SharedPagePaper(ReaderTexture.FINE_TOOTH, ReaderPaperColor.SAGE),
            SharedPagePaper.fromStorageId("paper_from_2030/sage/100/extra"),
        )
        assertEquals(ReaderPaperColor.WHITE, SharedPagePaper.fromStorageId("paper_linen/ultraviolet/50")!!.color)
    }

    @Test
    fun `strength up to 100 is opacity and beyond that is stronger grain`() {
        listOf(0 to 0f, 60 to 0.6f, 100 to 1f, 150 to 1f, 200 to 1f).forEach { (strength, alpha) ->
            val paper = sage.copy(strength = strength)
            assertEquals(alpha, paper.textureAlpha)
            assertEquals(maxOf(1f, strength / 100f), readerTextureGrain(paper.theme.textureId))
        }
    }

    @Test
    fun `a book paper is recognised from its theme id alone`() {
        val paper = SharedPagePaper(ReaderTexture.MATTE, ReaderPaperColor.NEAR_BLACK, 170)
        assertEquals(paper, SharedPagePaper.fromThemeId(paper.theme.id))
        ReaderPaperPreset.entries.forEach { preset ->
            assertEquals(preset.paper, SharedPagePaper.fromThemeId(preset.theme.id))
            assertEquals(preset.paper, SharedPagePaper.fromThemeId("pdf_${preset.theme.id}"))
        }
        listOf(null, "", "no_theme", "sepia", "pdf_fabric_texture").forEach { assertNull(SharedPagePaper.fromThemeId(it)) }
    }

    @Test
    fun `a page style keeps template spacing and paper in one id`() {
        val style = SharedPageStyle(SharedPagePatternSpec(SharedPagePattern.MUSIC, SharedPagePatternSpacing.WIDE), sage)
        assertEquals(style, SharedPageStyle.fromStorageId(style.toStorageId()))
        val plain = SharedPageStyle()
        assertEquals(plain, SharedPageStyle.fromStorageId(plain.toStorageId()))
        assertEquals(plain, SharedPageStyle.fromStorageId("nonsense"))
    }
}
