package com.aryan.reader.shared.pdf

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Saved ink has to survive in both directions: files from before pressure
 * existed, and new files opened by app versions that never heard of it.
 */
class SharedPdfInkStorageCompatibilityTest {

    /** The strict models shipped in 1.0.62, copied here so the test keeps reading as that version did. */
    @Suppress("unused")
    private enum class OldTool { NONE, PEN, HIGHLIGHTER, HIGHLIGHTER_ROUND, ERASER, FOUNTAIN_PEN, PENCIL, TEXT, SELECT }

    @Serializable
    private data class OldPoint(val x: Float, val y: Float, val timestamp: Long = 0L)

    @Serializable
    private data class OldAnnotation(
        val id: String,
        val pageIndex: Int,
        val kind: PdfAnnotationKind,
        val tool: OldTool = OldTool.PEN,
        val points: List<OldPoint> = emptyList(),
        val colorArgb: Int,
        val strokeWidth: Float = 2f,
    )

    @Serializable
    private data class OldStore(val version: Int = 1, val annotations: List<OldAnnotation> = emptyList())

    private val oldJson = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    private fun stroke(tool: PdfInkTool, pressure: Boolean = true, id: String = "s") = SharedPdfAnnotation(
        id = id,
        pageIndex = 0,
        kind = PdfAnnotationKind.INK,
        tool = tool,
        points = List(4) { i ->
            PdfPagePoint(
                x = 0.1f + i * 0.01f,
                y = 0.2f,
                timestamp = 1_700_000_000_000L + i * 4,
                pressure = if (pressure) 0.25f + i * 0.125f else PDF_INK_UNKNOWN,
                tilt = if (pressure && tool == PdfInkTool.PENCIL) 0.5f else PDF_INK_UNKNOWN,
            )
        },
        colorArgb = 0xFF000000.toInt(),
        strokeWidth = 0.008f,
    )

    private val inkTools = listOf(
        PdfInkTool.PEN, PdfInkTool.FOUNTAIN_PEN, PdfInkTool.PENCIL, PdfInkTool.HIGHLIGHTER, PdfInkTool.HIGHLIGHTER_ROUND,
        PdfInkTool.GEL_PEN, PdfInkTool.CALLIGRAPHY_PEN, PdfInkTool.BRUSH, PdfInkTool.MARKER,
    )

    @Test
    fun `every pen with pressure and tilt survives both save formats`() {
        val annotations = inkTools.mapIndexed { i, tool -> stroke(tool, id = "s$i") }

        assertEquals(annotations, SharedPdfAnnotationSerializer.decode(SharedPdfAnnotationSerializer.encode(annotations)))

        val legacy = SharedPdfAnnotationSidecarCodec.legacyAndroidDataFromAnnotations(annotations)
        val back = SharedPdfAnnotationSidecarCodec.annotationsFromData(legacy)
        assertEquals(annotations.map { it.tool }, back.map { it.tool })
        assertEquals(annotations.map { it.points }, back.map { it.points })
    }

    @Test
    fun `android ink file keeps pressure and pen style`() {
        val point = PdfPagePoint(0.12345f, 0.5f, 42L, pressure = 0.537f, tilt = 0.61f, orientation = -1.25f)
        val saved = SharedPdfLegacyInkAnnotation(
            id = "a", pageIndex = 1, inkTypeName = "FOUNTAIN_PEN", penStyleName = "BRUSH",
            colorArgb = -1, strokeWidth = 0.008f, points = listOf(point),
        )
        assertEquals(saved, SharedPdfLegacyInkCodec.decode(SharedPdfLegacyInkCodec.encode(listOf(saved))) { "x" }.annotations.single())
    }

    @Test
    fun `strokes without pressure are written byte for byte as before`() {
        val legacy = SharedPdfLegacyInkCodec.encode(
            listOf(
                SharedPdfLegacyInkAnnotation(
                    id = "a", pageIndex = 0, colorArgb = -16777216, strokeWidth = 0.5f,
                    points = listOf(PdfPagePoint(0.25f, 0.5f, 7L)),
                )
            )
        )
        assertEquals(
            """[{"id":"a","pageIndex":0,"annotationType":"INK","inkType":"PEN","color":-16777216,"strokeWidth":0.5,"points":[{"x":0.25,"y":0.5,"t":7}]}]""",
            legacy,
        )
        val canonical = SharedPdfAnnotationSerializer.encode(listOf(stroke(PdfInkTool.PEN, pressure = false)))
        val saved = Json.parseToJsonElement(canonical).jsonObject.getValue("annotations").jsonArray.single().jsonObject
        assertFalse("penStyle" in saved)
        assertEquals(setOf("x", "y", "timestamp"), saved.getValue("points").jsonArray.first().jsonObject.keys)
    }

    @Test
    fun `files saved before pressure existed load with it unknown`() {
        val raw = oldJson.encodeToString(
            OldStore.serializer(),
            OldStore(annotations = listOf(OldAnnotation("o", 0, PdfAnnotationKind.INK, OldTool.FOUNTAIN_PEN, listOf(OldPoint(.1f, .2f, 3L)), -1))),
        )
        val loaded = SharedPdfAnnotationSerializer.decode(raw).single()
        assertEquals(PdfInkTool.FOUNTAIN_PEN, loaded.tool)
        assertEquals(PdfPagePoint(.1f, .2f, 3L), loaded.points.single())
        assertFalse(loaded.points.single().hasPressure)

        val legacy = """[{"pageIndex":0,"color":-1,"strokeWidth":0.01,"inkType":"PENCIL","points":[{"x":0.1,"y":0.2,"t":3}]}]"""
        val ink = SharedPdfLegacyInkCodec.decode(legacy) { "id" }.annotations.single()
        assertNull(ink.penStyleName)
        assertFalse(ink.points.single().hasPressure)
    }

    @Test
    fun `the previous app version still reads every new pen`() {
        val annotations = inkTools.mapIndexed { i, tool -> stroke(tool, id = "s$i") }
        val old = oldJson.decodeFromString(OldStore.serializer(), SharedPdfAnnotationSerializer.encode(annotations)).annotations
        assertEquals(annotations.map { it.id }, old.map { it.id })
        assertEquals(annotations.map { it.points.map { p -> p.x } }, old.map { it.points.map { p -> p.x } })
        assertEquals(OldTool.FOUNTAIN_PEN, old[inkTools.indexOf(PdfInkTool.BRUSH)].tool)

        // Android's own file: 1.0.62 turned an unknown inkType into PEN and saved that back.
        val legacy = SharedPdfAnnotationSidecarCodec.legacyAndroidDataFromAnnotations(annotations)
        legacy.getValue("ink").jsonArray.forEach { element ->
            OldTool.valueOf(element.jsonObject.getValue("inkType").jsonPrimitive.content)
        }
    }

    @Test
    fun `the previous version would lose the whole document if a new name were written`() {
        // Documents why the stand-in exists. If this ever stops failing, the rule can go.
        val bad = SharedPdfAnnotationSerializer.encode(listOf(stroke(PdfInkTool.BRUSH), stroke(PdfInkTool.PEN)))
            .replace("\"tool\":\"FOUNTAIN_PEN\"", "\"tool\":\"BRUSH\"")
        assertTrue(runCatching { oldJson.decodeFromString(OldStore.serializer(), bad) }.isFailure)
    }

    @Test
    fun `sync restores pressure and pen after an older device saved over them`() {
        val mine = stroke(PdfInkTool.BRUSH)
        val stripped = mine.copy(
            tool = PdfInkTool.FOUNTAIN_PEN,
            colorArgb = 0xFFFF0000.toInt(),
            points = mine.points.map { PdfPagePoint(it.x + 0.1f, it.y, it.timestamp) },
        )
        fun data(a: SharedPdfAnnotation) =
            JsonObject(mapOf("pdfAnnotations" to SharedPdfAnnotationSidecarCodec.encodeAnnotationsElement(listOf(a)))).toString()

        val merged = SharedPdfAnnotationSidecarCodec.mergeAnnotationDataJson(data(mine), data(stripped), preferRemoteOnConflict = true)
        val result = SharedPdfAnnotationSidecarCodec.annotationsFromData(Json.parseToJsonElement(merged).jsonObject).single()

        assertEquals(PdfInkTool.BRUSH, result.tool)
        assertEquals(mine.points.map { it.pressure }, result.points.map { it.pressure })
        assertEquals(stripped.points.map { it.x }, result.points.map { it.x })
        assertEquals(0xFFFF0000.toInt(), result.colorArgb)
    }

    @Test
    fun `sync never borrows pressure from a different stroke`() {
        val mine = stroke(PdfInkTool.PEN)
        val redrawn = mine.copy(points = mine.points.map { PdfPagePoint(it.x, it.y, it.timestamp + 1) })
        assertEquals(redrawn, redrawn.withPdfInkDetailFrom(mine))
    }

    @Test
    fun `damaged stylus values load as unknown instead of breaking the stroke`() {
        val raw = """[{"id":"a","pageIndex":0,"color":-1,"strokeWidth":0.01,"penStyle":"FUTURE_PEN","inkType":"PEN","points":[{"x":0.1,"y":0.2,"t":3,"p":-4,"tl":"no","o":99},{"x":0.1,"y":0.2,"t":3,"p":7}]}]"""
        val annotation = SharedPdfLegacyInkCodec.decode(raw) { "id" }.annotations.single()
        assertEquals(PDF_INK_UNKNOWN, annotation.points[0].pressure)
        assertEquals(PDF_INK_UNKNOWN, annotation.points[0].tilt)
        assertEquals(PDF_INK_UNKNOWN_ORIENTATION, annotation.points[0].orientation)
        assertEquals(1f, annotation.points[1].pressure)
        assertEquals(PdfInkTool.PEN, restoredPdfInkTool(PdfInkTool.PEN, annotation.penStyleName))
    }

    @Test
    fun `pressure adds little to the size of a saved point`() {
        fun size(pressure: Float) = SharedPdfLegacyInkCodec.encode(
            listOf(
                SharedPdfLegacyInkAnnotation(
                    id = "a", pageIndex = 0, colorArgb = -1, strokeWidth = 0.01f,
                    points = List(100) { PdfPagePoint(0.12345f, 0.54321f, 1_700_000_000_000L + it, pressure) },
                )
            )
        ).length
        assertEquals(10, (size(0.537f) - size(PDF_INK_UNKNOWN)) / 100)
    }
}
