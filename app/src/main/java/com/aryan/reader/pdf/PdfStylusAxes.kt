package com.aryan.reader.pdf

import android.view.MotionEvent
import androidx.compose.ui.geometry.Offset
import com.aryan.reader.shared.pdf.PDF_INK_UNKNOWN
import com.aryan.reader.shared.pdf.PDF_INK_UNKNOWN_ORIENTATION
import com.aryan.reader.shared.pdf.SharedPdfInkSample

/**
 * Pressure, tilt and orientation of every pen sample in the current input event.
 *
 * Compose reports the pressure of an event's last sample only, and no tilt at all, so these are
 * read from the [MotionEvent] itself: put [record] in a `motionEventSpy` around the ink detector.
 * It runs before the detector sees the same event. The arrays are reused, as the event is.
 */
internal class PdfStylusAxes {
    private var times = LongArray(INITIAL_CAPACITY)
    private var pressures = FloatArray(INITIAL_CAPACITY)
    private var tilts = FloatArray(INITIAL_CAPACITY)
    private var orientations = FloatArray(INITIAL_CAPACITY)
    private var count = 0

    fun record(event: MotionEvent) {
        val pen = (0 until event.pointerCount).firstOrNull { index ->
            val type = event.getToolType(index)
            type == MotionEvent.TOOL_TYPE_STYLUS || type == MotionEvent.TOOL_TYPE_ERASER
        } ?: return
        count = 0
        for (i in 0 until event.historySize) {
            add(
                event.getHistoricalEventTime(i),
                event.getHistoricalPressure(pen, i),
                event.getHistoricalAxisValue(MotionEvent.AXIS_TILT, pen, i),
                event.getHistoricalOrientation(pen, i),
            )
        }
        add(
            event.eventTime,
            event.getPressure(pen),
            event.getAxisValue(MotionEvent.AXIS_TILT, pen),
            event.getOrientation(pen),
        )
    }

    /** [position] at [eventTimeMillis] with what the pen reported then; unknown for any other pointer. */
    fun sample(position: Offset, eventTimeMillis: Long, isPen: Boolean): SharedPdfInkSample {
        val index = if (isPen) (0 until count).firstOrNull { times[it] == eventTimeMillis } else null
        return SharedPdfInkSample(
            position = position,
            eventTimeMillis = eventTimeMillis,
            pressure = index?.let { pressures[it] } ?: PDF_INK_UNKNOWN,
            tilt = index?.let { tilts[it] } ?: PDF_INK_UNKNOWN,
            orientation = index?.let { orientations[it] } ?: PDF_INK_UNKNOWN_ORIENTATION,
        )
    }

    private fun add(time: Long, pressure: Float, tilt: Float, orientation: Float) {
        if (count == times.size) {
            times = times.copyOf(count * 2)
            pressures = pressures.copyOf(count * 2)
            tilts = tilts.copyOf(count * 2)
            orientations = orientations.copyOf(count * 2)
        }
        times[count] = time
        pressures[count] = pressure
        tilts[count] = tilt
        orientations[count] = orientation
        count++
    }

    private companion object {
        const val INITIAL_CAPACITY = 32
    }
}
