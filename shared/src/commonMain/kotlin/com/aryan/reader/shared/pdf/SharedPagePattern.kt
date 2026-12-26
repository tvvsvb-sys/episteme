package com.aryan.reader.shared.pdf

import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

/**
 * Writing layout printed on blank and notes pages.
 *
 * This is separate from `ReaderTexture`: a texture is a repeating surface tiled in
 * screen pixels, while a pattern is geometry fixed to the page that scales with it.
 */
enum class SharedPagePattern(val id: String, val displayName: String) {
    BLANK("blank", "Blank"),
    RULED("ruled", "Ruled"),
    GRID("grid", "Grid"),
    DOTTED("dotted", "Dotted"),
    CORNELL("cornell", "Cornell"),
}

enum class SharedPagePatternSpacing(
    val id: String,
    val displayName: String,
    internal val ruleMm: Float,
    internal val cellMm: Float,
) {
    NARROW("narrow", "Narrow", 6f, 4f),
    MEDIUM("medium", "Medium", 7f, 5f),
    WIDE("wide", "Wide", 9f, 7f),
}

data class SharedPagePatternSpec(
    val pattern: SharedPagePattern = SharedPagePattern.BLANK,
    val spacing: SharedPagePatternSpacing = SharedPagePatternSpacing.MEDIUM,
) {
    /** Persisted form such as `grid:narrow`, or null for a blank page. */
    fun toStorageId(): String? =
        if (pattern == SharedPagePattern.BLANK) null else "${pattern.id}:${spacing.id}"

    companion object {
        /**
         * Tolerant on purpose: page layouts sync between app versions, and an id this
         * version does not know must not stop the rest of the layout from loading.
         */
        fun fromStorageId(id: String?): SharedPagePatternSpec {
            val parts = id.orEmpty().split(':')
            return SharedPagePatternSpec(
                pattern = SharedPagePattern.entries.firstOrNull { it.id == parts[0] } ?: SharedPagePattern.BLANK,
                spacing = SharedPagePatternSpacing.entries.firstOrNull { it.id == parts.getOrNull(1) }
                    ?: SharedPagePatternSpacing.MEDIUM,
            )
        }
    }
}

enum class SharedPagePatternRole { RULE, DIVIDER, DOT }

/** Coordinates are fractions of the page: x of its width, y of its height. */
data class SharedPagePatternLine(
    val startX: Float,
    val startY: Float,
    val endX: Float,
    val endY: Float,
    val role: SharedPagePatternRole = SharedPagePatternRole.RULE,
)

data class SharedPagePatternDot(val x: Float, val y: Float)

data class SharedPagePatternGeometry(
    val lines: List<SharedPagePatternLine> = emptyList(),
    val dots: List<SharedPagePatternDot> = emptyList(),
) {
    val isEmpty: Boolean get() = lines.isEmpty() && dots.isEmpty()
}

// Page units differ by platform (points, pixels), so real-world spacing is anchored to the
// shape instead: the short side counts as the 210 mm of an A4 sheet.
private const val ShortSideMm = 210f
private const val HeaderMm = 25f
private const val FooterMm = 10f
private const val CornellCueMm = 60f
private const val CornellSummaryMm = 50f
private const val RuleWidthMm = 0.22f
private const val DotDiameterMm = 0.55f

/** Builds the pattern for a page whose width divided by height is [aspectRatio]. */
fun sharedPagePatternGeometry(spec: SharedPagePatternSpec, aspectRatio: Float): SharedPagePatternGeometry {
    if (!aspectRatio.isFinite() || aspectRatio <= 0f) return SharedPagePatternGeometry()
    val aspect = aspectRatio.coerceIn(0.1f, 10f)
    val width = ShortSideMm * max(1f, aspect)
    val height = ShortSideMm * max(1f, 1f / aspect)
    return when (spec.pattern) {
        SharedPagePattern.BLANK -> SharedPagePatternGeometry()
        SharedPagePattern.RULED -> SharedPagePatternGeometry(
            lines = steps(HeaderMm, height - FooterMm, spec.spacing.ruleMm).map { horizontal(it / height) },
        )
        SharedPagePattern.GRID -> SharedPagePatternGeometry(
            lines = centredSteps(width, spec.spacing.cellMm).map { vertical(it / width) } +
                centredSteps(height, spec.spacing.cellMm).map { horizontal(it / height) },
        )
        SharedPagePattern.DOTTED -> {
            val xs = centredSteps(width, spec.spacing.cellMm)
            SharedPagePatternGeometry(
                dots = centredSteps(height, spec.spacing.cellMm).flatMap { y ->
                    xs.map { x -> SharedPagePatternDot(x / width, y / height) }
                },
            )
        }
        SharedPagePattern.CORNELL -> {
            val cue = CornellCueMm / width
            val top = HeaderMm / height
            val summaryMm = height - CornellSummaryMm
            val summary = summaryMm / height
            val rule = spec.spacing.ruleMm
            SharedPagePatternGeometry(
                lines = steps(HeaderMm + rule, summaryMm - rule / 2f, rule).map { horizontal(it / height, startX = cue) } +
                    listOf(
                        horizontal(top, role = SharedPagePatternRole.DIVIDER),
                        horizontal(summary, role = SharedPagePatternRole.DIVIDER),
                        SharedPagePatternLine(cue, top, cue, summary, SharedPagePatternRole.DIVIDER),
                    ),
            )
        }
    }
}

private fun horizontal(
    y: Float,
    startX: Float = 0f,
    role: SharedPagePatternRole = SharedPagePatternRole.RULE,
) = SharedPagePatternLine(startX, y, 1f, y, role)

private fun vertical(x: Float) = SharedPagePatternLine(x, 0f, x, 1f)

private fun steps(from: Float, to: Float, step: Float): List<Float> =
    List((floor((to - from) / step).toInt() + 1).coerceAtLeast(0)) { from + it * step }

/** Equal margins on both sides, and no mark hugging the page edge. */
private fun centredSteps(length: Float, step: Float): List<Float> {
    var cells = floor(length / step).toInt()
    if (length - cells * step < step / 2f) cells -= 1
    val margin = (length - cells * step) / 2f
    return List(cells + 1) { margin + it * step }
}

/** Scales with the page, but a thumbnail still gets a visible one-pixel line. */
fun sharedPagePatternRuleWidthPx(pageWidthPx: Float, pageHeightPx: Float): Float =
    (min(pageWidthPx, pageHeightPx) * RuleWidthMm / ShortSideMm).coerceAtLeast(1f)

fun sharedPagePatternDotDiameterPx(pageWidthPx: Float, pageHeightPx: Float): Float =
    (min(pageWidthPx, pageHeightPx) * DotDiameterMm / ShortSideMm).coerceAtLeast(1f)

/** Translucent, so the paper colour and texture show through. */
fun sharedPagePatternColorArgb(role: SharedPagePatternRole, isDarkPaper: Boolean): Int = when (role) {
    SharedPagePatternRole.RULE -> if (isDarkPaper) 0x66A9BCD6 else 0x804A6C94.toInt()
    SharedPagePatternRole.DIVIDER -> if (isDarkPaper) 0x99E08A8A.toInt() else 0x99B84A4A.toInt()
    SharedPagePatternRole.DOT -> if (isDarkPaper) 0x99A9BCD6.toInt() else 0xB3465E7C.toInt()
}
