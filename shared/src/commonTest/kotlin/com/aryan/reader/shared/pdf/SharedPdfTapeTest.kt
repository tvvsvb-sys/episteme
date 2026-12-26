package com.aryan.reader.shared.pdf

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SharedPdfTapeTest {

    private val aspect = 0.7f

    private fun tape(id: String = "1") = SharedPdfTape.create(
        uniqueId = id,
        pageIndex = 2,
        start = PdfPagePoint(0.2f, 0.4f),
        end = PdfPagePoint(0.6f, 0.41f),
        thickness = 0.05f,
        colorArgb = 0x80FFCC00.toInt(),
        createdAtMillis = 1_234L,
        pageAspectRatio = aspect,
    )

    @Test
    fun tapeIsALevelOpaquePenStroke() {
        val tape = tape()
        assertTrue(SharedPdfTape.isTape(tape.id))
        assertFalse(SharedPdfTape.isTape("plain-stroke"))
        assertEquals(PdfAnnotationKind.INK, tape.kind)
        assertEquals(PdfInkTool.PEN, tape.tool)
        assertEquals(0xFFFFCC00.toInt(), tape.colorArgb)
        assertEquals(tape.points.first().y, tape.points.last().y)
        assertEquals(1_234L, tape.points.first().timestamp)
        assertEquals(1_234L, tape.createdAt)
    }

    @Test
    fun tapHitsTheWholeStripAndTogglesIt() {
        val pen = tape().copy(id = "pen")
        // Half the strip's thickness is 0.025 page widths: 0.0175 in y here.
        assertEquals("tape-1", SharedPdfTape.hit(listOf(tape(), pen), 0.4f, 0.416f, aspect)?.id)
        assertNull(SharedPdfTape.hit(listOf(tape()), 0.4f, 0.43f, aspect))
        assertNull(SharedPdfTape.hit(listOf(pen), 0.4f, 0.4f, aspect))
        val revealed = SharedPdfTape.toggled(emptySet(), "tape-1")
        assertEquals(setOf("tape-1"), revealed)
        assertTrue(SharedPdfTape.toggled(revealed, "tape-1").isEmpty())
    }

    @Test
    fun survivesSidecarAndLegacyRoundTripsUnchanged() {
        val tape = tape()
        val canonical = SharedPdfAnnotationSidecarCodec.encodeAnnotationsElement(listOf(tape))
        assertEquals(listOf(tape), SharedPdfAnnotationSidecarCodec.decodeAnnotationsElement(canonical))
        val data = SharedPdfAnnotationSidecarCodec.legacyAndroidDataFromAnnotations(listOf(tape))
        assertEquals(tape, SharedPdfAnnotationSidecarCodec.annotationsFromData(data).single())
        val android = SharedPdfLegacyInkCodec.decode(data.getValue("ink").toString()) { error("id lost") }
        assertEquals(tape.id, android.annotations.single().id)
    }

    @Test
    fun exportsAsOrdinaryInk() {
        val export = SharedPdfAnnotationExportMapper.build(listOf(tape())).inkAnnotations.single()
        assertEquals(0.05f, export.strokeWidth)
        assertEquals("", export.contents)
    }

    /** Why tape is not a new [PdfInkTool]: one unknown name makes a reader drop every annotation. */
    @Test
    fun unknownToolNameWouldLoseTheWholeStoreInExistingReaders() {
        val encoded = SharedPdfAnnotationSidecarCodec
            .encodeAnnotationsElement(listOf(tape("1"), tape("2").copy(tool = PdfInkTool.PENCIL)))
            .toString()
            .replace("PENCIL", "TAPE")
        val element = Json.parseToJsonElement(encoded)
        assertEquals(2, element.jsonObject.getValue("annotations").jsonArray.size)
        assertTrue(SharedPdfAnnotationSidecarCodec.decodeAnnotationsElement(element).isEmpty())
    }

    @Test
    fun resizingKeepsTapeThickAndDuplicatingKeepsItTape() {
        val tape = tape()
        assertEquals(0.075f, tape.scaledSharedSelectionAround(0.2f, 0.4f, 1.5f).strokeWidth, 1e-5f)
        assertEquals("tape-new", duplicatedSharedPdfSelection(listOf(tape), aspect) { "new" }.single().id)
    }
}
