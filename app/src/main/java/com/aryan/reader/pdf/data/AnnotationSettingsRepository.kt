/*
 * Episteme Reader - A native Android document reader.
 * Copyright (C) 2026 Episteme
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as
 * published by the Free Software Foundation, either version 3 of the
 * License, or (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU Affero General Public License for more details.
 *
 * You should have received a copy of the GNU Affero General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 *
 * mail: epistemereader@gmail.com
 */
package com.aryan.reader.pdf.data

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.aryan.reader.pdf.InkType
import com.aryan.reader.shared.pdf.SharedPdfPenPreset
import com.aryan.reader.shared.pdf.SharedPdfPenPresets
import com.aryan.reader.pdf.toSharedPdfInkTool
import com.aryan.reader.shared.pdf.SharedPdfAnnotationPenTools
import com.aryan.reader.shared.pdf.SharedPdfEraserMode
import com.aryan.reader.shared.pdf.SharedPdfPressureSensitivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.updateAndGet
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import timber.log.Timber
import androidx.core.graphics.toColorInt
import androidx.core.content.edit

@Serializable
data class ToolConfig(
    val colorArgb: Int,
    val thickness: Float
)

@Serializable
data class TextStyleConfig(
    val colorArgb: Int = android.graphics.Color.BLACK,
    val backgroundColorArgb: Int = android.graphics.Color.TRANSPARENT,
    val fontSize: Float = 16f,
    val isBold: Boolean = false,
    val isItalic: Boolean = false,
    val isUnderline: Boolean = false,
    val isStrikeThrough: Boolean = false,
    val fontPath: String? = null,
    val fontName: String? = null
)

@Serializable
data class AnnotationToolSettings(
    val selectedToolName: String = "PEN",
    val lastActivePenType: String = "PEN",
    val lastActiveHighlighterType: String = "HIGHLIGHTER",
    val toolConfigs: Map<String, ToolConfig> = emptyMap(),
    val penPaletteArgb: List<Int> = listOf(
        android.graphics.Color.BLACK,
        android.graphics.Color.RED,
        android.graphics.Color.BLUE,
        android.graphics.Color.rgb(76, 175, 80),
        android.graphics.Color.WHITE
    ),
    val highlighterPaletteArgb: List<Int> = listOf(
        "#8CFF9800".toColorInt(), // Orange (Default)
        "#8CFFEB3B".toColorInt(), // Yellow
        "#8C81C784".toColorInt(), // Green
        "#8C64B5F6".toColorInt(), // Blue
        "#8CE1BEE7".toColorInt(), // Purple
    ),
    val textStyle: TextStyleConfig = TextStyleConfig(),
    val isHighlighterSnapEnabled: Boolean = false,
    val penPresets: List<SharedPdfPenPreset> = SharedPdfPenPresets.defaults,
    /** [SharedPdfPressureSensitivity] name; unknown or missing means normal. */
    val pressureSensitivityName: String = SharedPdfPressureSensitivity.NORMAL.name,
    /** [SharedPdfEraserMode] name; unknown or missing means part of a stroke. */
    val eraserModeName: String = SharedPdfEraserMode.PART.name
) {
    fun getEraserMode(): SharedPdfEraserMode = SharedPdfEraserMode.fromName(eraserModeName)

    fun getPressureSensitivity(): SharedPdfPressureSensitivity =
        SharedPdfPressureSensitivity.fromName(pressureSensitivityName)

    /** Favourites this version can draw with. Pens from a newer version stay stored but hidden. */
    fun getAvailablePenPresets(): List<SharedPdfPenPreset> = penPresets.filter { it.inkType() != null }

    /** The favourite matching the active tool, colour and thickness, if any. */
    fun getActivePenPreset(): SharedPdfPenPreset? {
        val tool = getActiveTool()
        return SharedPdfPenPresets.matching(penPresets, tool.name, getToolColor(tool).toArgb(), getToolThickness(tool))
    }

    /** Selects the preset's tool with its colour and thickness, or changes nothing if the pen is unknown. */
    fun withPenPreset(preset: SharedPdfPenPreset): AnnotationToolSettings {
        val tool = preset.inkType() ?: return this
        return withSelectedTool(tool).copy(
            toolConfigs = toolConfigs + (tool.name to ToolConfig(preset.colorArgb, preset.strokeWidth))
        )
    }

    fun withSelectedTool(tool: InkType): AnnotationToolSettings = when (tool) {
        InkType.HIGHLIGHTER, InkType.HIGHLIGHTER_ROUND ->
            copy(selectedToolName = tool.name, lastActiveHighlighterType = tool.name)
        else -> if (tool.toSharedPdfInkTool() in SharedPdfAnnotationPenTools) {
            copy(selectedToolName = tool.name, lastActivePenType = tool.name)
        } else {
            copy(selectedToolName = tool.name)
        }
    }

    /** A document opens with a pen in hand, not with the eraser, lasso or text tool of the last one. */
    fun withPenInHand(): AnnotationToolSettings = when (getActiveTool()) {
        InkType.ERASER, InkType.SELECT, InkType.TEXT -> withSelectedTool(getLastPenTool())
        else -> this
    }

    fun getActiveTool(): InkType = try {
        InkType.valueOf(selectedToolName)
    } catch (_: Exception) {
        InkType.PEN
    }

    fun getLastPenTool(): InkType = try {
        InkType.valueOf(lastActivePenType)
    } catch (_: Exception) {
        InkType.PEN
    }

    fun getToolColor(type: InkType): Color {
        val config = toolConfigs[type.name] ?: AnnotationSettingsRepository.getDefaultConfig(type)
        return Color(config.colorArgb)
    }

    fun getToolThickness(type: InkType): Float {
        val config = toolConfigs[type.name] ?: AnnotationSettingsRepository.getDefaultConfig(type)
        return config.thickness
    }

    fun getPenPalette(): List<Color> = penPaletteArgb.map { Color(it) }
    fun getHighlighterPalette(): List<Color> = highlighterPaletteArgb.map { Color(it) }

    fun getLastHighlighterTool(): InkType = try {
        InkType.valueOf(lastActiveHighlighterType)
    } catch (_: Exception) {
        InkType.HIGHLIGHTER
    }
}

private fun SharedPdfPenPreset.inkType(): InkType? = InkType.entries.firstOrNull { it.name == toolId }

class AnnotationSettingsRepository(context: Context) {
    private val appContext = context.applicationContext ?: context
    private val scope = CoroutineScope(Dispatchers.IO)
    private val json = Json { ignoreUnknownKeys = true }
    private val hasLocalChanges = AtomicBoolean(false)

    private val keySettings = "tool_settings_v4_defaults"

    private val _settings = MutableStateFlow(AnnotationToolSettings())
    val settings = _settings.asStateFlow()

    init {
        scope.launch {
            val storedSettings = loadSettings()
            if (!hasLocalChanges.get()) {
                // Re-check inside the atomic update so a toggle that lands between the
                // check and the write is never clobbered by the stale disk snapshot.
                _settings.update { current ->
                    if (hasLocalChanges.get()) current else storedSettings
                }
            }
        }
    }

    companion object {
        fun getDefaultConfig(type: InkType): ToolConfig {
            return when (type) {
                InkType.PEN -> ToolConfig(android.graphics.Color.RED, 0.008f)
                InkType.FOUNTAIN_PEN -> ToolConfig(android.graphics.Color.BLUE, 0.008f)
                InkType.PENCIL -> ToolConfig(android.graphics.Color.DKGRAY, 0.008f)
                InkType.GEL_PEN,
                InkType.CALLIGRAPHY_PEN,
                InkType.BRUSH,
                InkType.MARKER -> ToolConfig(android.graphics.Color.BLACK, 0.008f)
                InkType.HIGHLIGHTER -> ToolConfig("#8CFF9800".toColorInt(), 0.035f)
                InkType.HIGHLIGHTER_ROUND -> ToolConfig("#8CFFEB3B".toColorInt(), 0.035f)
                InkType.ERASER -> ToolConfig(android.graphics.Color.WHITE, 0.03f)
                InkType.TEXT -> ToolConfig(android.graphics.Color.BLACK, 0.02f)
                InkType.SELECT -> ToolConfig(android.graphics.Color.BLACK, 0.008f)
            }
        }
    }

    private fun prefs(): SharedPreferences =
        appContext.getSharedPreferences("annotation_settings_global", Context.MODE_PRIVATE)

    private fun loadSettings(): AnnotationToolSettings {
        val jsonString = prefs().getString(keySettings, null)
        return if (jsonString != null) {
            try {
                json.decodeFromString<AnnotationToolSettings>(jsonString)
                    .let { it.copy(penPresets = SharedPdfPenPresets.sanitized(it.penPresets)) }
                    .withPenInHand()
            } catch (e: Exception) {
                Timber.e(e, "Failed to decode annotation settings")
                AnnotationToolSettings()
            }
        } else {
            AnnotationToolSettings()
        }
    }

    private fun saveSettings(transform: (AnnotationToolSettings) -> AnnotationToolSettings) {
        hasLocalChanges.set(true)
        // Atomic read-modify-write: concurrent toggles, color/thickness/tool updates
        // can no longer be lost by overwriting each other with a stale snapshot.
        val newSettings = _settings.updateAndGet(transform)
        scope.launch {
            val jsonString = json.encodeToString(newSettings)
            prefs().edit { putString(keySettings, jsonString) }
        }
    }

    fun updateSelectedTool(tool: InkType) {
        saveSettings { current -> current.withSelectedTool(tool) }
    }

    fun updateToolColor(tool: InkType, color: Color) {
        saveSettings { current ->
            val currentMap = current.toolConfigs.toMutableMap()
            val currentConfig = currentMap[tool.name] ?: getDefaultConfig(tool)
            currentMap[tool.name] = currentConfig.copy(colorArgb = color.toArgb())
            current.copy(toolConfigs = currentMap)
        }
    }

    fun updateToolThickness(tool: InkType, thickness: Float) {
        saveSettings { current ->
            val currentMap = current.toolConfigs.toMutableMap()
            val currentConfig = currentMap[tool.name] ?: getDefaultConfig(tool)
            currentMap[tool.name] = currentConfig.copy(thickness = thickness)
            current.copy(toolConfigs = currentMap)
        }
    }

    fun updatePenPalette(colors: List<Color>) {
        saveSettings { current -> current.copy(penPaletteArgb = colors.map { it.toArgb() }) }
    }

    fun updateHighlighterPalette(colors: List<Color>) {
        saveSettings { current -> current.copy(highlighterPaletteArgb = colors.map { it.toArgb() }) }
    }

    fun applyPenPreset(preset: SharedPdfPenPreset) {
        saveSettings { current -> current.withPenPreset(preset) }
    }

    /** Adds a favourite, or replaces the one with the same id. */
    fun savePenPreset(preset: SharedPdfPenPreset) = updatePenPresets { SharedPdfPenPresets.save(it, preset) }

    fun removePenPreset(id: String) = updatePenPresets { SharedPdfPenPresets.remove(it, id) }

    fun movePenPreset(id: String, toIndex: Int) = updatePenPresets { SharedPdfPenPresets.move(it, id, toIndex) }

    fun resetPenPresets() = updatePenPresets { SharedPdfPenPresets.defaults }

    internal fun updatePenPresets(transform: (List<SharedPdfPenPreset>) -> List<SharedPdfPenPreset>) {
        saveSettings { current -> current.copy(penPresets = transform(current.penPresets)) }
    }

    fun updateHighlighterSnap(enabled: Boolean) {
        saveSettings { current -> current.copy(isHighlighterSnapEnabled = enabled) }
    }

    fun updatePressureSensitivity(sensitivity: SharedPdfPressureSensitivity) {
        saveSettings { current -> current.copy(pressureSensitivityName = sensitivity.name) }
    }

    fun updateEraserMode(mode: SharedPdfEraserMode) {
        saveSettings { current -> current.copy(eraserModeName = mode.name) }
    }

    fun updateTextStyle(style: TextStyleConfig) {
        saveSettings { current -> current.copy(textStyle = style) }
    }
}