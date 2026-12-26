package com.aryan.reader.shared.pdf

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
    HANDWRITING("handwriting", "Handwriting lines"),
    VOCABULARY("vocabulary", "Vocabulary"),
    VOCABULARY_EXAMPLES("vocabulary_examples", "Vocabulary with examples"),
    VERB_TABLE("verb_table", "Verb table"),
    CHECKLIST("checklist", "Checklist"),
    MUSIC("music", "Music staves"),
    ISOMETRIC("isometric", "Isometric grid"),
    DAY_PLAN("day_plan", "Day plan"),
    WEEK_PLAN("week_plan", "Week plan"),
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

/** Weight and colour of a mark, faintest first. */
enum class SharedPagePatternRole { GUIDE, RULE, DOT, DIVIDER, STRONG, LABEL }

/** Coordinates are fractions of the page: x of its width, y of its height. */
data class SharedPagePatternLine(
    val startX: Float,
    val startY: Float,
    val endX: Float,
    val endY: Float,
    val role: SharedPagePatternRole = SharedPagePatternRole.RULE,
)

data class SharedPagePatternDot(val x: Float, val y: Float)

/** Words printed on a template. The platform supplies the text, in the reader's language. */
enum class SharedPageLabel { DATE, WORD, MEANING, EXAMPLE, VERB, TENSE, PERSON, HOUR, TASKS, NOTES, DAY }

data class SharedPagePatternLabel(
    val text: SharedPageLabel,
    /** Which person (0 to 5), hour (0 to 23) or day of the week (0 is its first day). */
    val index: Int,
    /** Left edge, vertical centre and room for the text. */
    val x: Float,
    val centreY: Float,
    val maxWidth: Float,
    /** Letter height as a fraction of the page's short side. */
    val size: Float,
)

data class SharedPagePatternGeometry(
    val lines: List<SharedPagePatternLine> = emptyList(),
    val dots: List<SharedPagePatternDot> = emptyList(),
    val labels: List<SharedPagePatternLabel> = emptyList(),
) {
    val isEmpty: Boolean get() = lines.isEmpty() && dots.isEmpty() && labels.isEmpty()
}

private const val RuleWidthMm = 0.22f
private const val DotDiameterMm = 0.55f

/** Builds the pattern for a page whose width divided by height is [aspectRatio]. */
fun sharedPagePatternGeometry(spec: SharedPagePatternSpec, aspectRatio: Float): SharedPagePatternGeometry {
    if (!aspectRatio.isFinite() || aspectRatio <= 0f) return SharedPagePatternGeometry()
    return SharedPageSheet(aspectRatio.coerceIn(0.1f, 10f)).apply { draw(spec) }.build()
}

/** Scales with the page, but a thumbnail still gets a visible one-pixel line. */
fun sharedPagePatternRuleWidthPx(pageWidthPx: Float, pageHeightPx: Float): Float =
    (min(pageWidthPx, pageHeightPx) * RuleWidthMm / SharedPageShortSideMm).coerceAtLeast(1f)

fun sharedPagePatternDotDiameterPx(pageWidthPx: Float, pageHeightPx: Float): Float =
    (min(pageWidthPx, pageHeightPx) * DotDiameterMm / SharedPageShortSideMm).coerceAtLeast(1f)

fun sharedPagePatternLineWidthPx(role: SharedPagePatternRole, pageWidthPx: Float, pageHeightPx: Float): Float =
    sharedPagePatternRuleWidthPx(pageWidthPx, pageHeightPx) * when (role) {
        SharedPagePatternRole.DIVIDER -> 1.5f
        SharedPagePatternRole.STRONG -> 1.35f
        else -> 1f
    }

/** Translucent, so the paper colour and texture show through. */
fun sharedPagePatternColorArgb(role: SharedPagePatternRole, isDarkPaper: Boolean): Int = when (role) {
    SharedPagePatternRole.GUIDE -> if (isDarkPaper) 0x40A9BCD6 else 0x4D4A6C94
    SharedPagePatternRole.RULE -> if (isDarkPaper) 0x66A9BCD6 else 0x804A6C94.toInt()
    SharedPagePatternRole.DOT -> if (isDarkPaper) 0x99A9BCD6.toInt() else 0xB3465E7C.toInt()
    SharedPagePatternRole.DIVIDER -> if (isDarkPaper) 0x99E08A8A.toInt() else 0x99B84A4A.toInt()
    SharedPagePatternRole.STRONG -> if (isDarkPaper) 0xB3B4C4DA.toInt() else 0xBF34506F.toInt()
    SharedPagePatternRole.LABEL -> if (isDarkPaper) 0xF2C2CFE0.toInt() else 0xF22B435E.toInt()
}
