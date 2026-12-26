package com.aryan.reader.shared.pdf

import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

/**
 * A saved favourite pen.
 *
 * [toolId] is a tool's enum name kept as text, and [options] holds settings only some pens
 * have (pressure curve, nib angle and so on), so new pen types need no change here. A pen
 * this version does not know keeps its entry but has a null [tool]; pickers should hide it.
 *
 * [strokeWidth] is a fraction of the page width, as in [PdfToolConfig]. Opacity is the alpha
 * of [colorArgb]; exported highlighters are capped at [SharedPdfHighlighterPalette.DefaultAlpha].
 */
@Serializable
data class SharedPdfPenPreset(
    val id: String,
    val name: String,
    val toolId: String,
    val colorArgb: Int,
    val strokeWidth: Float,
    val options: Map<String, String> = emptyMap(),
) {
    val tool: PdfInkTool? get() = PdfInkTool.entries.firstOrNull { it.name == toolId }

    val opacity: Float get() = (colorArgb ushr 24) / 255f

    fun withOpacity(opacity: Float): SharedPdfPenPreset {
        val alpha = (opacity * 255f).roundToInt().coerceIn(1, 255)
        return copy(colorArgb = (alpha shl 24) or (colorArgb and 0x00FFFFFF))
    }
}

/** Pure operations on the ordered list of favourite pens. */
object SharedPdfPenPresets {
    const val MaxPresets: Int = 24

    private val nonDrawingTools =
        setOf(PdfInkTool.NONE, PdfInkTool.ERASER, PdfInkTool.TEXT, PdfInkTool.SELECT).map { it.name }

    private val json = Json { ignoreUnknownKeys = true }
    private val serializer = ListSerializer(SharedPdfPenPreset.serializer())

    val defaults: List<SharedPdfPenPreset> = listOf(
        preset("default_black_pen", "Fine black pen", PdfInkTool.PEN, 0xFF1A1A1A, 0.003f),
        preset("default_blue_fountain", "Blue fountain pen", PdfInkTool.FOUNTAIN_PEN, 0xFF1F3FA8, 0.005f),
        preset("default_soft_pencil", "Soft pencil", PdfInkTool.PENCIL, 0xFF4A4A4A, 0.006f),
        preset("default_red_pen", "Red correction pen", PdfInkTool.PEN, 0xFFD32F2F, 0.004f),
        preset("default_yellow_highlighter", "Yellow highlighter", PdfInkTool.HIGHLIGHTER, 0x8CFFEB3B, 0.03f),
        preset("default_green_highlighter", "Green highlighter", PdfInkTool.HIGHLIGHTER, 0x8C81C784, 0.03f),
        preset("default_pink_highlighter", "Pink highlighter", PdfInkTool.HIGHLIGHTER, 0x8CF48FB1, 0.03f),
    )

    private fun preset(id: String, name: String, tool: PdfInkTool, argb: Long, width: Float) =
        SharedPdfPenPreset(id, name, tool.name, argb.toInt(), width)

    fun sanitized(presets: List<SharedPdfPenPreset>): List<SharedPdfPenPreset> =
        presets.mapNotNull(::usable).distinctBy { it.id }.take(MaxPresets)

    private fun usable(preset: SharedPdfPenPreset): SharedPdfPenPreset? {
        if (preset.id.isBlank() || preset.toolId.isBlank() || preset.toolId in nonDrawingTools) return null
        if (preset.colorArgb ushr 24 == 0 || !preset.strokeWidth.isFinite() || preset.strokeWidth <= 0f) return null
        // The width of an unknown pen is left for the version that knows its range.
        val range = preset.tool?.sharedPdfStrokeWidthRange() ?: return preset
        return preset.copy(strokeWidth = preset.strokeWidth.coerceIn(range.start, range.endInclusive))
    }

    /** Replaces the pen with the same id, else appends. An unusable pen, or one past the cap, changes nothing. */
    fun save(presets: List<SharedPdfPenPreset>, preset: SharedPdfPenPreset): List<SharedPdfPenPreset> {
        val saved = usable(preset) ?: return presets
        return when {
            presets.any { it.id == saved.id } -> presets.map { if (it.id == saved.id) saved else it }
            presets.size >= MaxPresets -> presets
            else -> presets + saved
        }
    }

    fun remove(presets: List<SharedPdfPenPreset>, id: String): List<SharedPdfPenPreset> =
        presets.filterNot { it.id == id }

    fun move(presets: List<SharedPdfPenPreset>, id: String, toIndex: Int): List<SharedPdfPenPreset> {
        val moved = presets.firstOrNull { it.id == id } ?: return presets
        val rest = presets - moved
        val index = toIndex.coerceIn(0, rest.size)
        return rest.take(index) + moved + rest.drop(index)
    }

    /** The favourite the current tool settings correspond to, for highlighting it in a picker. */
    fun matching(
        presets: List<SharedPdfPenPreset>,
        toolId: String,
        colorArgb: Int,
        strokeWidth: Float,
    ): SharedPdfPenPreset? = presets.firstOrNull {
        it.toolId == toolId && it.colorArgb == colorArgb && abs(it.strokeWidth - strokeWidth) < 0.0001f
    }

    fun encode(presets: List<SharedPdfPenPreset>): String = json.encodeToString(serializer, presets)

    /** Missing or unreadable data gives [defaults]; a deliberately emptied list stays empty. */
    fun decode(raw: String?): List<SharedPdfPenPreset> {
        if (raw.isNullOrBlank()) return defaults
        return runCatching { sanitized(json.decodeFromString(serializer, raw)) }.getOrDefault(defaults)
    }
}
