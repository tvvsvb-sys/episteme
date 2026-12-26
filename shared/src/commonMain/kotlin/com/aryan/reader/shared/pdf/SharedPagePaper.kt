package com.aryan.reader.shared.pdf

import com.aryan.reader.shared.ReaderPaperColor
import com.aryan.reader.shared.ReaderPaperPreset
import com.aryan.reader.shared.ReaderPaperSurfaces
import com.aryan.reader.shared.ReaderTexture
import com.aryan.reader.shared.ReaderTheme
import com.aryan.reader.shared.readerPaperTheme
import com.aryan.reader.shared.readerTextureIdWithGrain

/**
 * A paper chosen for one page or for a book: surface, colour and texture strength in percent.
 *
 * 100 is the texture as designed, 0 leaves the bare colour and 200 doubles the grain. The strength
 * belongs to the paper, so the reader's older texture transparency setting is neither read nor changed.
 */
data class SharedPagePaper(
    val surface: ReaderTexture = ReaderTexture.FINE_TOOTH,
    val color: ReaderPaperColor = ReaderPaperColor.WHITE,
    val strength: Int = 100,
) {
    /** How opaquely to draw the texture of [theme]; beyond 100% the texture itself carries more grain. */
    val textureAlpha: Float get() = (strength / 100f).coerceIn(0f, 1f)

    /** Its id holds the whole paper, so a book's choice needs no entry among the custom themes. */
    val theme: ReaderTheme
        get() = readerPaperTheme(surface, color, id = ThemeIdPrefix + toStorageId())
            .let { it.copy(textureId = readerTextureIdWithGrain(it.textureId, strength / 100f)) }

    fun toStorageId(): String = "${surface.id}/${color.id}/$strength"

    companion object {
        const val MaxStrength = 200
        private const val ThemeIdPrefix = "paper:"

        /** Null when there is no paper. Parts this version does not know fall back to their defaults. */
        fun fromStorageId(id: String?): SharedPagePaper? {
            if (id.isNullOrBlank()) return null
            val parts = id.split('/')
            val default = SharedPagePaper()
            return SharedPagePaper(
                surface = ReaderPaperSurfaces.firstOrNull { it.id == parts[0] } ?: default.surface,
                color = ReaderPaperColor.entries.firstOrNull { it.id == parts.getOrNull(1) } ?: default.color,
                strength = parts.getOrNull(2)?.toIntOrNull()?.coerceIn(0, MaxStrength) ?: default.strength,
            )
        }

        /** The paper in a theme id made by [theme]. Such a theme always draws at its own strength. */
        fun fromPaperThemeId(themeId: String?): SharedPagePaper? =
            themeId?.takeIf { it.startsWith(ThemeIdPrefix) }?.let { fromStorageId(it.removePrefix(ThemeIdPrefix)) }

        /** The paper behind any theme, ready-made ones included, or null for themes that are not papers. */
        fun fromThemeId(themeId: String?): SharedPagePaper? =
            fromPaperThemeId(themeId) ?: ReaderPaperPreset.forThemeId(themeId)?.paper
    }
}

/** What an added page looks like. Without a [paper] it follows the book, as pages did before papers. */
data class SharedPageStyle(
    val template: SharedPagePatternSpec = SharedPagePatternSpec(),
    val paper: SharedPagePaper? = null,
) {
    fun toStorageId(): String = "${template.toStorageId().orEmpty()}|${paper?.toStorageId().orEmpty()}"

    companion object {
        fun fromStorageId(id: String?): SharedPageStyle {
            val parts = id.orEmpty().split('|')
            return SharedPageStyle(
                SharedPagePatternSpec.fromStorageId(parts[0]),
                SharedPagePaper.fromStorageId(parts.getOrNull(1)),
            )
        }
    }
}
