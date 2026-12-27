package com.aryan.reader.shared

import androidx.compose.ui.graphics.Color
import com.aryan.reader.shared.pdf.SharedPagePaper
import com.aryan.reader.shared.pdf.SharedPagePattern
import com.aryan.reader.shared.pdf.SharedPagePatternSpec

/**
 * Paper colours offered with every [ReaderPaperSurfaces] entry.
 *
 * scripts/generate_paper_textures.py reads the colour columns below to check that text stays
 * at 7:1 or better and that the grain shows on each of them; rerun it with `--check` after an edit.
 */
enum class ReaderPaperColor(
    val id: String,
    val displayName: String,
    val background: Color,
    val text: Color,
    val isDark: Boolean = false,
) {
    WHITE("white", "White", Color(0xFFFFFFFF), Color(0xFF1C1C1E)),
    IVORY("ivory", "Ivory", Color(0xFFFFFCF2), Color(0xFF24221D)),
    CREAM("cream", "Cream", Color(0xFFFCF1D9), Color(0xFF2A241A)),
    SAND("sand", "Sand", Color(0xFFEEE1C8), Color(0xFF282117)),
    KRAFT("kraft", "Kraft", Color(0xFFDDBF93), Color(0xFF1F150B)),
    SOFT_YELLOW("soft_yellow", "Soft Yellow", Color(0xFFFFF3B0), Color(0xFF29250F)),
    BLUSH("blush", "Blush", Color(0xFFFBE4E0), Color(0xFF2E1F1D)),
    SAGE("sage", "Sage", Color(0xFFDDE8D5), Color(0xFF1C261A)),
    PALE_BLUE("pale_blue", "Pale Blue", Color(0xFFDFEBF7), Color(0xFF17222E)),
    LAVENDER_GREY("lavender_grey", "Lavender Grey", Color(0xFFE4E1EC), Color(0xFF221F2B)),
    SLATE("slate", "Slate", Color(0xFF2A313B), Color(0xFFF7F9FB), isDark = true),
    NEAR_BLACK("near_black", "Near Black", Color(0xFF17171A), Color(0xFFEFEDE8), isDark = true),
}

/** Colour-neutral surfaces: the grain comes from the texture, the colour from the theme's page. */
val ReaderPaperSurfaces: List<ReaderTexture> = ReaderTexture.entries.filter { it.darkAssetPath != null }

/**
 * A theme for any surface and colour. Blending is the existing texture path, so nothing else
 * needs to know about papers. Pass `isCustom = true` to keep a user's own combination with
 * their saved custom themes; the id is stable, so saving it twice does not add a second copy.
 */
fun readerPaperTheme(
    surface: ReaderTexture,
    color: ReaderPaperColor,
    id: String = "paper_${surface.id.removePrefix("paper_")}_${color.id}",
    name: String = "${color.displayName} ${surface.displayName}",
    isCustom: Boolean = false,
): ReaderTheme = ReaderTheme(
    id = id,
    name = name,
    backgroundColor = color.background,
    textColor = color.text,
    isDark = color.isDark,
    textureId = readerTextureIdForPage(surface.id, color.isDark),
    isCustom = isCustom,
)

/** One-tap paper. [pattern] is the layout for new blank pages; it is never drawn over book pages. */
enum class ReaderPaperPreset(
    val id: String,
    val displayName: String,
    val surface: ReaderTexture,
    val color: ReaderPaperColor,
    val pattern: SharedPagePatternSpec = SharedPagePatternSpec(),
) {
    NOTEBOOK("notebook", "Notebook", ReaderTexture.FINE_TOOTH, ReaderPaperColor.WHITE, patternOf(SharedPagePattern.RULED)),
    EXERCISE_BOOK("exercise_book", "Exercise Book", ReaderTexture.PRESSED_COTTON, ReaderPaperColor.IVORY, patternOf(SharedPagePattern.GRID)),
    CLASSIC_NOVEL("classic_novel", "Classic Novel", ReaderTexture.VELLUM, ReaderPaperColor.CREAM),
    SKETCHBOOK("sketchbook", "Sketchbook", ReaderTexture.COLD_PRESS, ReaderPaperColor.WHITE),
    CORNELL_NOTES("cornell_notes", "Cornell Notes", ReaderTexture.LAID, ReaderPaperColor.IVORY, patternOf(SharedPagePattern.CORNELL)),
    LEGAL_PAD("legal_pad", "Legal Pad", ReaderTexture.FINE_TOOTH, ReaderPaperColor.SOFT_YELLOW, patternOf(SharedPagePattern.RULED)),
    DOT_JOURNAL("dot_journal", "Dot Journal", ReaderTexture.LINEN, ReaderPaperColor.SAND, patternOf(SharedPagePattern.DOTTED)),
    KRAFT_WRAP("kraft_wrap", "Kraft Wrap", ReaderTexture.KRAFT, ReaderPaperColor.KRAFT),
    GARDEN_JOURNAL("garden_journal", "Garden Journal", ReaderTexture.HANDMADE, ReaderPaperColor.SAGE),
    LAB_BOOK("lab_book", "Lab Book", ReaderTexture.RECYCLED, ReaderPaperColor.PALE_BLUE, patternOf(SharedPagePattern.GRID)),
    SLATE_BOARD("slate_board", "Slate Board", ReaderTexture.LINEN, ReaderPaperColor.SLATE, patternOf(SharedPagePattern.DOTTED)),
    NIGHT_STUDY("night_study", "Night Study", ReaderTexture.MATTE, ReaderPaperColor.NEAR_BLACK, patternOf(SharedPagePattern.RULED));

    val paper: SharedPagePaper get() = SharedPagePaper(surface, color)
    val theme: ReaderTheme get() = readerPaperTheme(surface, color, id = "${id}_paper", name = displayName)

    companion object {
        /** Accepts EPUB and PDF theme ids; PDF ones carry the `pdf_` prefix. */
        fun forThemeId(themeId: String?): ReaderPaperPreset? =
            entries.firstOrNull { "${it.id}_paper" == themeId?.removePrefix("pdf_") }
    }
}

private fun patternOf(pattern: SharedPagePattern) = SharedPagePatternSpec(pattern)
