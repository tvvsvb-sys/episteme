package com.aryan.reader.shared.pdf

import kotlinx.serialization.KSerializer
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlin.math.PI
import kotlin.math.round

/** Pressure or tilt the device did not report. */
const val PDF_INK_UNKNOWN: Float = -1f

/** Outside the -PI..PI range a real orientation can take. */
const val PDF_INK_UNKNOWN_ORIENTATION: Float = -10f

internal const val PDF_INK_KEY_PRESSURE = "p"
internal const val PDF_INK_KEY_TILT = "tl"
internal const val PDF_INK_KEY_ORIENTATION = "o"
internal const val PDF_INK_KEY_PEN_STYLE = "penStyle"

/**
 * The tool name that is safe to put in a saved file.
 *
 * App versions before the extra pens decode `tool` strictly: one unknown name
 * makes them drop every annotation in the document, and their next save would
 * make that permanent. New pens are therefore saved as the closest original
 * pen, with the real name beside it in a `penStyle` key those versions ignore.
 */
fun PdfInkTool.persistedPdfInkTool(): PdfInkTool = when (this) {
    PdfInkTool.GEL_PEN,
    PdfInkTool.MARKER -> PdfInkTool.PEN
    PdfInkTool.CALLIGRAPHY_PEN,
    PdfInkTool.BRUSH -> PdfInkTool.FOUNTAIN_PEN
    else -> this
}

fun PdfInkTool.pdfInkPenStyleNameOrNull(): String? = name.takeIf { persistedPdfInkTool() != this }

/** Undoes [persistedPdfInkTool]. A style this version does not know keeps the stand-in pen. */
fun restoredPdfInkTool(persisted: PdfInkTool, penStyleName: String?): PdfInkTool {
    if (penStyleName == null) return persisted
    val style = PdfInkTool.entries.firstOrNull { it.name == penStyleName } ?: return persisted
    return if (style.persistedPdfInkTool() == persisted) style else persisted
}

/** Applies the stand-in rule wherever a [SharedPdfAnnotation] is serialized, so no caller can forget it. */
internal object SharedPdfAnnotationStorageSerializer : KSerializer<SharedPdfAnnotation> {
    private val delegate by lazy { SharedPdfAnnotation.generatedSerializer() }

    override val descriptor get() = delegate.descriptor

    override fun serialize(encoder: Encoder, value: SharedPdfAnnotation) {
        val style = value.tool.pdfInkPenStyleNameOrNull()
        delegate.serialize(
            encoder,
            if (style == null) value else value.copy(tool = value.tool.persistedPdfInkTool(), penStyle = style),
        )
    }

    override fun deserialize(decoder: Decoder): SharedPdfAnnotation {
        val value = delegate.deserialize(decoder)
        val style = value.penStyle ?: return value
        return value.copy(tool = restoredPdfInkTool(value.tool, style), penStyle = null)
    }
}

internal fun MutableMap<String, JsonElement>.putPdfInkStylusFields(point: PdfPagePoint) {
    if (point.hasPressure) put(PDF_INK_KEY_PRESSURE, JsonPrimitive(point.pressure.roundedTo(1000.0)))
    if (point.tilt >= 0f) put(PDF_INK_KEY_TILT, JsonPrimitive(point.tilt.roundedTo(100.0)))
    if (point.orientation != PDF_INK_UNKNOWN_ORIENTATION) {
        put(PDF_INK_KEY_ORIENTATION, JsonPrimitive(point.orientation.roundedTo(100.0)))
    }
}

/** The point as it comes back from a saved file, so that computed ink looks the same after a reload. */
fun PdfPagePoint.withPdfInkSavedPrecision(): PdfPagePoint = copy(
    x = x.roundedTo(100_000.0).toFloat(),
    y = y.roundedTo(100_000.0).toFloat(),
    pressure = if (hasPressure) pressure.roundedTo(1000.0).toFloat() else pressure,
)

private fun Float.roundedTo(steps: Double): Double = round(toDouble() * steps) / steps

internal fun sharedPdfInkStoredPressure(value: Float?): Float =
    value?.takeIf { it.isFinite() && it >= 0f }?.coerceAtMost(1f) ?: PDF_INK_UNKNOWN

internal fun sharedPdfInkStoredTilt(value: Float?): Float =
    value?.takeIf { it.isFinite() && it >= 0f }?.coerceAtMost((PI / 2).toFloat()) ?: PDF_INK_UNKNOWN

internal fun sharedPdfInkStoredOrientation(value: Float?): Float =
    value?.takeIf { it.isFinite() && it in -3.2f..3.2f } ?: PDF_INK_UNKNOWN_ORIENTATION

/**
 * Puts back the pressure, tilt and pen that an older app version stripped from
 * this copy of a stroke, when [richer] is the same stroke with them intact.
 *
 * Old versions keep every timestamp, even when the stroke is moved or resized,
 * so identical timestamps identify the samples whatever their position now is.
 */
internal fun SharedPdfAnnotation.withPdfInkDetailFrom(richer: SharedPdfAnnotation?): SharedPdfAnnotation {
    if (richer == null || richer.id != id || kind != PdfAnnotationKind.INK || richer.kind != kind) return this
    if (points.isEmpty() || points.size != richer.points.size) return this
    val restoresTool = tool != richer.tool && tool == richer.tool.persistedPdfInkTool()
    if (!restoresTool && tool != richer.tool) return this
    val restoresPressure = richer.points.any { it.hasPressure } && points.none { it.hasPressure }
    if (!restoresTool && !restoresPressure) return this
    if (points.indices.any { points[it].timestamp != richer.points[it].timestamp }) return this
    return copy(
        tool = richer.tool,
        points = if (!restoresPressure) points else points.mapIndexed { index, point ->
            val source = richer.points[index]
            point.copy(pressure = source.pressure, tilt = source.tilt, orientation = source.orientation)
        },
    )
}
