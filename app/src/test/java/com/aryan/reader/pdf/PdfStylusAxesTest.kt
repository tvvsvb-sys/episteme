package com.aryan.reader.pdf

import android.view.InputDevice
import android.view.MotionEvent
import android.view.MotionEvent.PointerCoords
import android.view.MotionEvent.PointerProperties
import androidx.compose.ui.geometry.Offset
import com.aryan.reader.shared.pdf.PDF_INK_UNKNOWN
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class PdfStylusAxesTest {

    private fun properties(id: Int, tool: Int) = PointerProperties().apply { this.id = id; toolType = tool }

    private fun coords(pressure: Float, tilt: Float = 0f, orientation: Float = 0f) = PointerCoords().apply {
        x = 10f; y = 20f
        this.pressure = pressure
        this.orientation = orientation
        setAxisValue(MotionEvent.AXIS_TILT, tilt)
    }

    /** A palm (first pointer) and a pen, with two older samples in one batch. */
    private fun batch(): MotionEvent {
        val event = MotionEvent.obtain(
            1_000L, 1_010L, MotionEvent.ACTION_MOVE, 2,
            arrayOf(properties(0, MotionEvent.TOOL_TYPE_FINGER), properties(7, MotionEvent.TOOL_TYPE_STYLUS)),
            arrayOf(coords(0.9f), coords(0.1f, tilt = 0.5f, orientation = -1f)),
            0, 0, 1f, 1f, 0, 0, InputDevice.SOURCE_STYLUS, 0,
        )
        event.addBatch(1_014L, arrayOf(coords(0.9f), coords(0.2f, 0.6f)), 0)
        event.addBatch(1_018L, arrayOf(coords(0.9f), coords(0.3f, 0.7f)), 0)
        return event
    }

    @Test
    fun `every coalesced pen sample keeps its own pressure tilt and orientation`() {
        val axes = PdfStylusAxes().apply { record(batch()) }
        val samples = listOf(1_010L, 1_014L, 1_018L).map { axes.sample(Offset(1f, 2f), it, isPen = true) }
        assertEquals(listOf(0.1f, 0.2f, 0.3f), samples.map { it.pressure })
        assertEquals(listOf(0.5f, 0.6f, 0.7f), samples.map { it.tilt })
        assertEquals(-1f, samples[0].orientation, 1e-6f)
    }

    @Test
    fun `fingers get no pressure and neither does an unknown time`() {
        val axes = PdfStylusAxes().apply { record(batch()) }
        assertEquals(PDF_INK_UNKNOWN, axes.sample(Offset.Zero, 1_014L, isPen = false).pressure)
        assertEquals(PDF_INK_UNKNOWN, axes.sample(Offset.Zero, 999L, isPen = true).pressure)
    }
}
