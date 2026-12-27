package com.aryan.reader.shared.pdf

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import com.aryan.reader.shared.ReaderPaperColor
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SharedPagePatternTest {
    private val a4 = 210f / 297f

    private fun spec(
        pattern: SharedPagePattern,
        spacing: SharedPagePatternSpacing = SharedPagePatternSpacing.MEDIUM,
    ) = SharedPagePatternSpec(pattern, spacing)

    private fun assertNear(expected: Float, actual: Float, tolerance: Float = 0.0005f) =
        assertTrue(abs(expected - actual) <= tolerance, "expected $expected but was $actual")

    @Test
    fun `blank and unusable pages have no geometry`() {
        assertTrue(sharedPagePatternGeometry(spec(SharedPagePattern.BLANK), a4).isEmpty)
        assertTrue(sharedPagePatternGeometry(spec(SharedPagePattern.GRID), 0f).isEmpty)
        assertTrue(sharedPagePatternGeometry(spec(SharedPagePattern.GRID), Float.NaN).isEmpty)
        assertTrue(sharedPagePatternGeometry(spec(SharedPagePattern.GRID), Float.POSITIVE_INFINITY).isEmpty)
    }

    @Test
    fun `every pattern stays inside the page for portrait landscape and extreme pages`() {
        listOf(a4, 1f / a4, 1f, 0.01f, 100f).forEach { aspect ->
            SharedPagePattern.entries.forEach { pattern ->
                SharedPagePatternSpacing.entries.forEach { spacing ->
                    val geometry = sharedPagePatternGeometry(spec(pattern, spacing), aspect)
                    geometry.lines.forEach { line ->
                        listOf(line.startX, line.startY, line.endX, line.endY).forEach {
                            assertTrue(it in 0f..1f, "$pattern/$spacing at $aspect: $line")
                        }
                    }
                    geometry.labels.forEach { label ->
                        assertTrue(label.x in 0f..1f && label.centreY in 0f..1f, "$pattern at $aspect: $label")
                        assertTrue(label.x + label.maxWidth <= 1.0001f, "$pattern at $aspect: $label")
                    }
                    geometry.dots.forEach { dot ->
                        assertTrue(dot.x in 0f..1f && dot.y in 0f..1f, "$pattern/$spacing at $aspect: $dot")
                    }
                    assertTrue(geometry.lines.size + geometry.dots.size < 30_000)
                }
            }
        }
    }

    @Test
    fun `ruled page has evenly spaced full width lines below a header`() {
        val lines = sharedPagePatternGeometry(spec(SharedPagePattern.RULED), a4).lines
        assertTrue(lines.size in 30..40, "was ${lines.size}")
        lines.forEach {
            assertEquals(0f, it.startX)
            assertEquals(1f, it.endX)
            assertEquals(it.startY, it.endY)
        }
        assertTrue(lines.first().startY > 0.05f)
        lines.zipWithNext { first, second -> assertNear(7f / 297f, second.startY - first.startY) }
    }

    @Test
    fun `grid cells are physically square and centred in both orientations`() {
        listOf(a4, 1f / a4).forEach { aspect ->
            val lines = sharedPagePatternGeometry(spec(SharedPagePattern.GRID), aspect).lines
            val xs = lines.filter { it.startX == it.endX }.map { it.startX }
            val ys = lines.filter { it.startY == it.endY }.map { it.startY }
            // x is a fraction of the width, y of the height: aspect converts one to the other.
            assertNear((xs[1] - xs[0]) * aspect, ys[1] - ys[0])
            assertNear(xs.first(), 1f - xs.last())
            assertNear(ys.first(), 1f - ys.last())
        }
    }

    @Test
    fun `dots sit on the same lattice as the grid`() {
        val grid = sharedPagePatternGeometry(spec(SharedPagePattern.GRID), a4)
        val dotted = sharedPagePatternGeometry(spec(SharedPagePattern.DOTTED), a4)
        val xs = grid.lines.filter { it.startX == it.endX }.map { it.startX }
        val ys = grid.lines.filter { it.startY == it.endY }.map { it.startY }
        assertTrue(dotted.lines.isEmpty())
        assertEquals(xs.size * ys.size, dotted.dots.size)
        assertEquals(xs, dotted.dots.map { it.x }.distinct())
        assertEquals(ys, dotted.dots.map { it.y }.distinct())
    }

    @Test
    fun `cornell page keeps rules in the notes area between its dividers`() {
        val lines = sharedPagePatternGeometry(spec(SharedPagePattern.CORNELL), a4).lines
        val dividers = lines.filter { it.role == SharedPagePatternRole.DIVIDER }
        val rules = lines.filter { it.role == SharedPagePatternRole.RULE }
        assertEquals(3, dividers.size)
        val cue = dividers.single { it.startX == it.endX }
        val (header, summary) = dividers.filter { it.startY == it.endY }.sortedBy { it.startY }
        assertEquals(header.startY, cue.startY)
        assertEquals(summary.startY, cue.endY)
        assertTrue(rules.size > 15)
        rules.forEach {
            assertEquals(cue.startX, it.startX)
            assertTrue(it.startY > header.startY && it.startY < summary.startY)
        }
    }

    @Test
    fun `wider spacing gives fewer marks`() {
        (SharedPagePattern.entries - SharedPagePattern.BLANK).forEach { pattern ->
            val counts = SharedPagePatternSpacing.entries.map {
                val geometry = sharedPagePatternGeometry(spec(pattern, it), a4)
                geometry.lines.size + geometry.dots.size
            }
            assertEquals(counts.sortedDescending(), counts, "$pattern")
            assertTrue(counts.first() > counts.last(), "$pattern")
        }
    }

    @Test
    fun `line width scales with the page but never drops below a pixel`() {
        assertNear(2f * sharedPagePatternRuleWidthPx(1000f, 1400f), sharedPagePatternRuleWidthPx(2000f, 2800f))
        assertEquals(sharedPagePatternRuleWidthPx(2000f, 2800f), sharedPagePatternRuleWidthPx(2800f, 2000f))
        assertEquals(1f, sharedPagePatternRuleWidthPx(100f, 140f))
    }

    @Test
    fun `ink is darker than light paper and lighter than dark paper but stays subtle`() {
        SharedPagePatternRole.entries.forEach { role ->
            val light = sharedPagePatternColorArgb(role, isDarkPaper = false)
            val dark = sharedPagePatternColorArgb(role, isDarkPaper = true)
            assertNotEquals(light, dark)
            listOf(light, dark).forEach { assertTrue((it ushr 24) in 0x20..0xF2) }
            assertTrue(((dark shr 8) and 0xFF) > ((light shr 8) and 0xFF))
        }
    }

    @Test
    fun `marks and labels can be read on every paper colour`() {
        val minimum = mapOf(
            SharedPagePatternRole.GUIDE to 1.15f,
            SharedPagePatternRole.RULE to 1.45f,
            SharedPagePatternRole.DOT to 1.45f,
            SharedPagePatternRole.DIVIDER to 1.6f,
            SharedPagePatternRole.STRONG to 2f,
            SharedPagePatternRole.LABEL to 4.5f,
        )
        ReaderPaperColor.entries.forEach { paper ->
            SharedPagePatternRole.entries.forEach { role ->
                val mark = Color(sharedPagePatternColorArgb(role, paper.isDark)).compositeOver(paper.background)
                val a = mark.luminance() + 0.05f
                val b = paper.background.luminance() + 0.05f
                val contrast = maxOf(a, b) / minOf(a, b)
                assertTrue(contrast >= minimum.getValue(role), "$role on ${paper.id}: $contrast")
            }
        }
    }

    @Test
    fun `handwriting lines put the baseline two thirds down and leave room between rows`() {
        val lines = sharedPagePatternGeometry(spec(SharedPagePattern.HANDWRITING), a4).lines
        assertEquals(0, lines.size % 4)
        lines.chunked(4).forEach { (top, middle, base, bottom) ->
            assertEquals(SharedPagePatternRole.STRONG, base.role)
            assertNear(middle.startY - top.startY, base.startY - middle.startY)
            assertNear(middle.startY - top.startY, bottom.startY - base.startY)
        }
        lines.chunked(4).zipWithNext { a, b -> assertTrue(b.first().startY > a.last().startY) }
    }

    @Test
    fun `vocabulary has two or three titled columns and doubles up on wide pages`() {
        fun titles(pattern: SharedPagePattern, aspect: Float) =
            sharedPagePatternGeometry(spec(pattern), aspect).labels.map { it.text }
        val pair = listOf(SharedPageLabel.WORD, SharedPageLabel.MEANING)
        assertEquals(pair, titles(SharedPagePattern.VOCABULARY, a4))
        assertEquals(pair + pair, titles(SharedPagePattern.VOCABULARY, 1f / a4))
        assertEquals(pair + SharedPageLabel.EXAMPLE, titles(SharedPagePattern.VOCABULARY_EXAMPLES, a4))
    }

    @Test
    fun `verb tables list the six persons under every verb`() {
        listOf(a4 to 3, 1f / a4 to 4).forEach { (aspect, tenses) ->
            val labels = sharedPagePatternGeometry(spec(SharedPagePattern.VERB_TABLE), aspect).labels
            val verbs = labels.count { it.text == SharedPageLabel.VERB }
            assertTrue(verbs >= 1)
            assertEquals(List(verbs) { (0..5).toList() }.flatten(), labels.filter { it.text == SharedPageLabel.PERSON }.map { it.index })
            assertEquals(verbs * tenses, labels.count { it.text == SharedPageLabel.TENSE })
        }
    }

    @Test
    fun `checklist boxes are physically square`() {
        listOf(a4, 1f / a4).forEach { aspect ->
            val box = sharedPagePatternGeometry(spec(SharedPagePattern.CHECKLIST), aspect).lines
                .filter { it.role == SharedPagePatternRole.STRONG }.take(4)
            val width = (box.maxOf { it.endX } - box.minOf { it.startX }) * aspect
            assertNear(width, box.maxOf { it.endY } - box.minOf { it.startY })
        }
    }

    @Test
    fun `music staves have five lines each with a wider gap between staves`() {
        val ys = sharedPagePatternGeometry(spec(SharedPagePattern.MUSIC), a4).lines.map { it.startY }
        assertEquals(0, ys.size % 5)
        val gaps = ys.chunked(5).map { staff -> staff[1] - staff[0] }
        gaps.forEach { assertNear(gaps.first(), it) }
        ys.chunked(5).zipWithNext { a, b -> assertTrue(b[0] - a[4] > 2.5f * gaps.first()) }
    }

    @Test
    fun `isometric lines run in three directions sixty degrees apart`() {
        listOf(a4, 1f / a4).forEach { aspect ->
            val slopes = sharedPagePatternGeometry(spec(SharedPagePattern.ISOMETRIC), aspect).lines
                .filter { abs(it.endX - it.startX) > 0.05f || it.endX == it.startX }
                .map { if (it.endX == it.startX) 99f else (it.endY - it.startY) / ((it.endX - it.startX) * aspect) }
            assertEquals(3, slopes.map { (it * 100).toInt() }.distinct().size)
            assertTrue(slopes.filter { it != 99f }.all { abs(abs(it) - 0.57735f) < 0.01f })
        }
    }

    @Test
    fun `planners name every hour and day once`() {
        listOf(a4, 1f / a4, 16f / 9f).forEach { aspect ->
            val day = sharedPagePatternGeometry(spec(SharedPagePattern.DAY_PLAN), aspect).labels
            val hours = day.filter { it.text == SharedPageLabel.HOUR }.map { it.index }
            assertEquals((hours.first()..hours.last()).toList(), hours)
            assertTrue(hours.first() <= 8 && hours.last() >= 20, "$hours")
            val week = sharedPagePatternGeometry(spec(SharedPagePattern.WEEK_PLAN), aspect).labels
            assertEquals((0..6).toList(), week.filter { it.text == SharedPageLabel.DAY }.map { it.index })
            assertEquals(1, week.count { it.text == SharedPageLabel.NOTES })
        }
    }

    @Test
    fun `stored ids round trip and unknown ids mean blank`() {
        SharedPagePattern.entries.filter { it != SharedPagePattern.BLANK }.forEach { pattern ->
            SharedPagePatternSpacing.entries.forEach { spacing ->
                val value = spec(pattern, spacing)
                assertEquals(value, SharedPagePatternSpec.fromStorageId(value.toStorageId()))
            }
        }
        assertEquals("grid:narrow", spec(SharedPagePattern.GRID, SharedPagePatternSpacing.NARROW).toStorageId())
        // Blank is stored as "nothing", so untouched pages keep their existing payload.
        assertNull(spec(SharedPagePattern.BLANK).toStorageId())
        listOf(null, "", "hexagons:medium", ":", "blank").forEach {
            assertEquals(SharedPagePattern.BLANK, SharedPagePatternSpec.fromStorageId(it).pattern)
        }
        assertEquals(spec(SharedPagePattern.RULED), SharedPagePatternSpec.fromStorageId("ruled:future"))
        assertEquals(spec(SharedPagePattern.RULED), SharedPagePatternSpec.fromStorageId("ruled"))
    }
}
