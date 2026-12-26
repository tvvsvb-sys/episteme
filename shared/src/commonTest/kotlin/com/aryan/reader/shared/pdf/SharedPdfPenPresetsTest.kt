package com.aryan.reader.shared.pdf

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SharedPdfPenPresetsTest {
    private val custom = SharedPdfPenPreset(
        id = "mine",
        name = "Mine",
        toolId = PdfInkTool.PEN.name,
        colorArgb = 0xFF123456.toInt(),
        strokeWidth = 0.01f,
    )

    @Test
    fun `defaults are the seven exercise pens in order`() {
        val defaults = SharedPdfPenPresets.defaults
        assertEquals(
            listOf(
                PdfInkTool.PEN,
                PdfInkTool.FOUNTAIN_PEN,
                PdfInkTool.PENCIL,
                PdfInkTool.PEN,
                PdfInkTool.HIGHLIGHTER,
                PdfInkTool.HIGHLIGHTER,
                PdfInkTool.HIGHLIGHTER,
            ),
            defaults.map { it.tool },
        )
        assertEquals(defaults, SharedPdfPenPresets.sanitized(defaults))
    }

    @Test
    fun `default highlighters are translucent and default pens are opaque`() {
        SharedPdfPenPresets.defaults.forEach { preset ->
            val expected = if (preset.tool in SharedPdfAnnotationHighlighterTools) {
                SharedPdfHighlighterPalette.DefaultAlpha
            } else {
                0xFF
            }
            assertEquals(expected, preset.colorArgb ushr 24, preset.id)
        }
    }

    @Test
    fun `sanitizing drops unusable entries and keeps the rest`() {
        val result = SharedPdfPenPresets.sanitized(
            listOf(
                custom,
                custom.copy(name = "Duplicate id"),
                custom.copy(id = "eraser", toolId = PdfInkTool.ERASER.name),
                custom.copy(id = " "),
                custom.copy(id = "invisible", colorArgb = 0x00123456),
                custom.copy(id = "nan", strokeWidth = Float.NaN),
            ),
        )
        assertEquals(listOf(custom), result)
    }

    @Test
    fun `pens and options from another version are stored untouched`() {
        val future = custom.copy(toolId = "CALLIGRAPHY", strokeWidth = 0.05f, options = mapOf("nibAngle" to "45"))
        val restored = SharedPdfPenPresets.decode(SharedPdfPenPresets.encode(listOf(future))).single()
        assertEquals(future, restored)
        assertNull(restored.tool)
    }

    @Test
    fun `sanitizing clamps thickness and caps the count`() {
        val huge = SharedPdfPenPresets.sanitized(listOf(custom.copy(strokeWidth = 9f))).single()
        assertEquals(PdfInkTool.PEN.sharedPdfStrokeWidthRange().endInclusive, huge.strokeWidth)
        val many = List(SharedPdfPenPresets.MaxPresets + 5) { custom.copy(id = "p$it") }
        assertEquals(SharedPdfPenPresets.MaxPresets, SharedPdfPenPresets.sanitized(many).size)
    }

    @Test
    fun `opacity is the alpha of the colour`() {
        val half = custom.withOpacity(0.5f)
        assertEquals(0x80123456.toInt(), half.colorArgb)
        assertEquals(0.5f, half.opacity, 0.01f)
        assertTrue(custom.withOpacity(0f).opacity > 0f)
    }

    @Test
    fun `saving replaces in place and appends new pens`() {
        val defaults = SharedPdfPenPresets.defaults
        val edited = defaults[1].copy(name = "Renamed")
        assertEquals(edited, SharedPdfPenPresets.save(defaults, edited)[1])
        assertEquals(defaults + custom, SharedPdfPenPresets.save(defaults, custom))
        assertEquals(defaults, SharedPdfPenPresets.save(defaults, custom.copy(toolId = "ERASER")))
    }

    @Test
    fun `a full list refuses another pen instead of dropping one`() {
        val full = List(SharedPdfPenPresets.MaxPresets) { custom.copy(id = "p$it") }
        assertEquals(full, SharedPdfPenPresets.save(full, custom))
    }

    @Test
    fun `presets can be moved and removed`() {
        val ids = { list: List<SharedPdfPenPreset> -> list.map { it.id } }
        val list = listOf("a", "b", "c").map { custom.copy(id = it) }
        assertEquals(listOf("b", "c", "a"), ids(SharedPdfPenPresets.move(list, "a", 2)))
        assertEquals(listOf("c", "a", "b"), ids(SharedPdfPenPresets.move(list, "c", -4)))
        assertEquals(list, SharedPdfPenPresets.move(list, "missing", 0))
        assertEquals(listOf("a", "c"), ids(SharedPdfPenPresets.remove(list, "b")))
        assertTrue(SharedPdfPenPresets.remove(list.take(1), "a").isEmpty())
    }

    @Test
    fun `the active pen is matched by tool colour and thickness`() {
        val all = SharedPdfPenPresets.defaults
        val pen = all.first()
        assertEquals(pen, SharedPdfPenPresets.matching(all, "PEN", pen.colorArgb, pen.strokeWidth + 0.00001f))
        assertNull(SharedPdfPenPresets.matching(all, "PEN", pen.colorArgb, 0.1f))
        assertNull(SharedPdfPenPresets.matching(all, "PENCIL", pen.colorArgb, pen.strokeWidth))
    }

    @Test
    fun `codec round trips keeps an emptied list and falls back on bad data`() {
        val list = SharedPdfPenPresets.defaults + custom
        assertEquals(list, SharedPdfPenPresets.decode(SharedPdfPenPresets.encode(list)))
        assertEquals(emptyList(), SharedPdfPenPresets.decode(SharedPdfPenPresets.encode(emptyList())))
        assertEquals(SharedPdfPenPresets.defaults, SharedPdfPenPresets.decode(null))
        assertEquals(SharedPdfPenPresets.defaults, SharedPdfPenPresets.decode("{not json"))
    }
}
