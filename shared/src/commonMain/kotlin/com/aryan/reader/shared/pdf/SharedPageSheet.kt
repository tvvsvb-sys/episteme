package com.aryan.reader.shared.pdf

import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

// Page units differ by platform (points, pixels), so real-world spacing is anchored to the
// shape instead: the short side counts as the 210 mm of an A4 sheet.
internal const val SharedPageShortSideMm = 210f
private const val Margin = 12f
private const val HeaderMm = 25f
private const val FooterMm = 10f
private const val CornellCueMm = 60f
private const val CornellSummaryMm = 50f
private const val TitleMm = 4f
private const val SmallMm = 3f

/** A page laid out in millimetres. Each template is one function that draws on it. */
internal class SharedPageSheet(aspect: Float) {
    private val width = SharedPageShortSideMm * max(1f, aspect)
    private val height = SharedPageShortSideMm * max(1f, 1f / aspect)
    private val isWide = width > height * 1.15f
    private val lines = mutableListOf<SharedPagePatternLine>()
    private val dots = mutableListOf<SharedPagePatternDot>()
    private val labels = mutableListOf<SharedPagePatternLabel>()

    fun build() = SharedPagePatternGeometry(lines, dots, labels)

    fun draw(spec: SharedPagePatternSpec) {
        val rule = spec.spacing.ruleMm
        val cell = spec.spacing.cellMm
        when (spec.pattern) {
            SharedPagePattern.BLANK -> Unit
            SharedPagePattern.RULED -> steps(HeaderMm, height - FooterMm, rule).forEach { across(it) }
            SharedPagePattern.GRID -> {
                centredSteps(width, cell).forEach { down(it) }
                centredSteps(height, cell).forEach { across(it) }
            }
            SharedPagePattern.DOTTED -> {
                val xs = centredSteps(width, cell)
                centredSteps(height, cell).forEach { y -> xs.forEach { dots += SharedPagePatternDot(it / width, y / height) } }
            }
            SharedPagePattern.CORNELL -> cornell(rule)
            SharedPagePattern.HANDWRITING -> handwriting(rule)
            SharedPagePattern.VOCABULARY -> vocabulary(rule + 2f, withExamples = false)
            SharedPagePattern.VOCABULARY_EXAMPLES -> vocabulary(rule + 2f, withExamples = true)
            SharedPagePattern.VERB_TABLE -> verbTables(rule + 2f)
            SharedPagePattern.CHECKLIST -> checklist(Margin, width - Margin, HeaderMm, height - FooterMm, rule + 3f, if (isWide) 2 else 1)
            SharedPagePattern.MUSIC -> music(space = rule * 0.3f)
            SharedPagePattern.ISOMETRIC -> isometric(cell)
            SharedPagePattern.DAY_PLAN -> dayPlan(rule)
            SharedPagePattern.WEEK_PLAN -> weekPlan(rule)
        }
    }

    private fun cornell(rule: Float) {
        val summary = height - CornellSummaryMm
        steps(HeaderMm + rule, summary - rule / 2f, rule).forEach { across(it, CornellCueMm) }
        across(HeaderMm, role = SharedPagePatternRole.DIVIDER)
        across(summary, role = SharedPagePatternRole.DIVIDER)
        down(CornellCueMm, HeaderMm, summary, SharedPagePatternRole.DIVIDER)
    }

    /** Ascender, middle, base and descender lines an equal height apart, as in school copybooks. */
    private fun handwriting(rule: Float) {
        val zone = rule * 0.62f
        val row = zone * 4f
        steps(HeaderMm - 5f, height - FooterMm - 3 * zone, row).forEach { top ->
            across(top, Margin, width - Margin, SharedPagePatternRole.GUIDE)
            across(top + zone, Margin, width - Margin, SharedPagePatternRole.RULE)
            across(top + 2 * zone, Margin, width - Margin, SharedPagePatternRole.STRONG)
            across(top + 3 * zone, Margin, width - Margin, SharedPagePatternRole.GUIDE)
        }
    }

    private fun vocabulary(row: Float, withExamples: Boolean) {
        val titles = if (withExamples) {
            listOf(SharedPageLabel.WORD to 0.27f, SharedPageLabel.MEANING to 0.27f, SharedPageLabel.EXAMPLE to 0.46f)
        } else {
            val share = if (isWide) 0.25f else 0.5f
            List(if (isWide) 2 else 1) { listOf(SharedPageLabel.WORD to share, SharedPageLabel.MEANING to share) }.flatten()
        }
        val top = 14f + row
        val rows = steps(top, height - FooterMm, row)
        var x = Margin
        titles.forEachIndexed { column, (title, share) ->
            val columnWidth = (width - 2 * Margin) * share
            label(title, x + 2f, top - row / 2f, columnWidth - 4f, TitleMm)
            if (column > 0) {
                down(x, top - row, rows.last(), if (title == SharedPageLabel.WORD) SharedPagePatternRole.DIVIDER else SharedPagePatternRole.RULE)
            }
            x += columnWidth
        }
        rows.forEachIndexed { index, y ->
            across(y, Margin, width - Margin, if (index == 0) SharedPagePatternRole.STRONG else SharedPagePatternRole.RULE)
        }
    }

    /** One table per verb: the six persons down the side, tenses across the top. */
    private fun verbTables(row: Float) {
        val titleRow = 12f
        val gap = 9f
        val table = titleRow + 7 * row
        val count = floor((height - 14f - FooterMm + gap) / (table + gap)).toInt().coerceAtLeast(1)
        // A page too short for one table at this spacing gets lower rows instead of a cut-off table.
        val scale = min(1f, (height - 14f - FooterMm) / table)
        val tenses = if (isWide) 4 else 3
        val persons = 30f
        val tense = (width - 2 * Margin - persons) / tenses
        repeat(count) { index ->
            val top = 14f + index * (table + gap)
            val head = top + titleRow * scale
            label(SharedPageLabel.VERB, Margin + 2f, top + titleRow * scale / 2f, persons - 4f, TitleMm)
            across(head - 2f, Margin + persons, Margin + persons + tense, SharedPagePatternRole.RULE)
            val rows = List(8) { head + it * row * scale }
            rows.forEachIndexed { line, y ->
                across(y, Margin, width - Margin, if (line <= 1 || line == 7) SharedPagePatternRole.STRONG else SharedPagePatternRole.RULE)
            }
            for (column in 0..tenses) {
                val x = Margin + persons + column * tense
                down(x, rows.first(), rows.last(), if (column == 0 || column == tenses) SharedPagePatternRole.STRONG else SharedPagePatternRole.RULE)
                if (column < tenses) label(SharedPageLabel.TENSE, x + 1.5f, rows[0] + 2.4f, tense - 3f, SmallMm * 0.85f)
            }
            down(Margin, rows.first(), rows.last(), SharedPagePatternRole.STRONG)
            repeat(6) { person ->
                label(SharedPageLabel.PERSON, Margin + 2f, rows[person + 1] + row * scale / 2f, persons - 4f, SmallMm, person)
            }
        }
    }

    private fun checklist(left: Float, right: Float, top: Float, bottom: Float, row: Float, columns: Int) {
        val box = min(row * 0.5f, 5.5f)
        val gap = 10f
        val columnWidth = (right - left - gap * (columns - 1)) / columns
        repeat(columns) { column ->
            val x = left + column * (columnWidth + gap)
            steps(top, bottom, row).forEach { y ->
                val base = y - row * 0.16f
                across(base - box, x, x + box, SharedPagePatternRole.STRONG)
                across(base, x, x + box, SharedPagePatternRole.STRONG)
                down(x, base - box, base, SharedPagePatternRole.STRONG)
                down(x + box, base - box, base, SharedPagePatternRole.STRONG)
                across(y, x + box + 3f, x + columnWidth)
            }
        }
    }

    private fun music(space: Float) {
        steps(20f, height - 12f - 4 * space, space * 9.5f).forEach { top ->
            repeat(5) { across(top + it * space, Margin, width - Margin, SharedPagePatternRole.RULE) }
        }
    }

    /** Verticals and both 30 degree slopes meet in equilateral triangles with sides of [side]. */
    private fun isometric(side: Float) {
        val step = side * sqrt(3f) / 2f
        val xs = centredSteps(width, step)
        xs.forEach { down(it, role = SharedPagePatternRole.GUIDE) }
        val slope = 1f / sqrt(3f)
        val rise = width * slope
        val origin = height / 2f - xs.first() * slope
        for (direction in listOf(1f, -1f)) {
            val from = if (direction > 0) -rise else 0f
            val anchor = if (direction > 0) origin else height / 2f + xs.first() * slope
            var y = anchor - floor((anchor - from) / side) * side
            while (y < if (direction > 0) height else height + rise) {
                slanted(y, slope * direction)
                y += side
            }
        }
    }

    /** The part inside the page of y = [atLeft] + x * [slope]. */
    private fun slanted(atLeft: Float, slope: Float) {
        val a = -atLeft / slope
        val b = (height - atLeft) / slope
        val start = max(0f, min(a, b))
        val end = min(width, max(a, b))
        if (end - start < 0.5f) return
        line(start, (atLeft + start * slope).coerceIn(0f, height), end, (atLeft + end * slope).coerceIn(0f, height), SharedPagePatternRole.GUIDE)
    }

    private fun dayPlan(rule: Float) {
        val top = 24f
        val bottom = height - FooterMm
        label(SharedPageLabel.DATE, Margin, 15f, 40f, TitleMm)
        across(18f, Margin + 22f, Margin + 90f)
        val split = width * (if (isWide) 0.52f else 0.6f)
        // Seven in the morning to nine at night, plus a line to close the last hour.
        val hours = 7..21
        val row = (bottom - top) / hours.count()
        hours.forEachIndexed { index, hour ->
            val y = top + index * row
            across(y, Margin, split, SharedPagePatternRole.RULE)
            if (row > 11f) across(y + row / 2f, Margin + 16f, split, SharedPagePatternRole.GUIDE)
            label(SharedPageLabel.HOUR, Margin, y + min(row / 2f, 4f), 14f, SmallMm, hour)
        }
        across(bottom, Margin, split, SharedPagePatternRole.RULE)
        down(Margin + 16f, top, bottom, SharedPagePatternRole.DIVIDER)

        val left = split + 8f
        val right = width - Margin
        val middle = top + (bottom - top) * 0.52f
        label(SharedPageLabel.TASKS, left, top + 2f, right - left, TitleMm)
        checklist(left, right, top + 8f + rule, middle - 4f, rule + 2f, 1)
        label(SharedPageLabel.NOTES, left, middle + 4f, right - left, TitleMm)
        steps(middle + 8f + rule, bottom, rule).forEach { across(it, left, right) }
    }

    /** Seven days and a box for notes, two across on tall pages and four across on wide ones. */
    private fun weekPlan(rule: Float) {
        val columns = if (isWide) 4 else 2
        val rows = 8 / columns
        val gap = 5f
        val top = 14f
        val boxWidth = (width - 2 * Margin - gap * (columns - 1)) / columns
        val boxHeight = (height - top - FooterMm - gap * (rows - 1)) / rows
        repeat(8) { index ->
            val x = Margin + index % columns * (boxWidth + gap)
            val y = top + index / columns * (boxHeight + gap)
            if (index < 7) {
                label(SharedPageLabel.DAY, x + 1f, y + 3f, boxWidth - 2f, TitleMm, index)
            } else {
                label(SharedPageLabel.NOTES, x + 1f, y + 3f, boxWidth - 2f, TitleMm)
            }
            across(y + 7f, x, x + boxWidth, SharedPagePatternRole.STRONG)
            steps(y + 7f + rule, y + boxHeight, rule).forEach { across(it, x, x + boxWidth) }
        }
    }

    private fun across(y: Float, from: Float = 0f, to: Float = width, role: SharedPagePatternRole = SharedPagePatternRole.RULE) =
        line(from, y, to, y, role)

    private fun down(x: Float, from: Float = 0f, to: Float = height, role: SharedPagePatternRole = SharedPagePatternRole.RULE) =
        line(x, from, x, to, role)

    private fun line(x1: Float, y1: Float, x2: Float, y2: Float, role: SharedPagePatternRole) {
        lines += SharedPagePatternLine(x1 / width, y1 / height, x2 / width, y2 / height, role)
    }

    private fun label(text: SharedPageLabel, x: Float, centreY: Float, maxWidth: Float, size: Float, index: Int = 0) {
        labels += SharedPagePatternLabel(text, index, x / width, centreY / height, maxWidth / width, size / SharedPageShortSideMm)
    }
}

private fun steps(from: Float, to: Float, step: Float): List<Float> =
    List((floor((to - from) / step + 0.001f).toInt() + 1).coerceAtLeast(0)) { from + it * step }

/** Equal margins on both sides, and no mark hugging the page edge. */
private fun centredSteps(length: Float, step: Float): List<Float> {
    var cells = floor(length / step).toInt()
    if (length - cells * step < step / 2f) cells -= 1
    val margin = (length - cells * step) / 2f
    return List(cells + 1) { margin + it * step }
}
