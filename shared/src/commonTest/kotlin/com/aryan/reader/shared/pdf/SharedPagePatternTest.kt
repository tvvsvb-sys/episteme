package com.aryan.reader.shared.pdf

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
        SharedPagePattern.entries.filter { it != SharedPagePattern.BLANK }.forEach { pattern ->
            val counts = SharedPagePatternSpacing.entries.map {
                val geometry = sharedPagePatternGeometry(spec(pattern, it), a4)
                geometry.lines.size + geometry.dots.size
            }
            assertEquals(counts.sortedDescending().distinct(), counts, "$pattern")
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
            listOf(light, dark).forEach { assertTrue((it ushr 24) in 0x20..0xC0) }
            assertTrue(((dark shr 8) and 0xFF) > ((light shr 8) and 0xFF))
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
