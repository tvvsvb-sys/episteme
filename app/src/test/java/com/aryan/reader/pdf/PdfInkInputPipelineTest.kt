package com.aryan.reader.pdf

import android.os.Looper
import android.os.SystemClock
import android.view.InputDevice
import android.view.MotionEvent
import android.view.MotionEvent.PointerCoords
import android.view.MotionEvent.PointerProperties
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.motionEventSpy
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.ComposeView
import com.aryan.reader.shared.pdf.SharedPdfInkSample
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import java.time.Duration
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Real [MotionEvent]s through Compose into the pieces both page views build their ink loop from:
 * the pressure spy, the pen-first detector and the wait for a resting pen.
 */
@OptIn(ExperimentalComposeUiApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(application = android.app.Application::class)
class PdfInkInputPipelineTest {

    private val samples = mutableListOf<SharedPdfInkSample>()
    private val drawing = PdfDrawingState()
    private lateinit var view: View
    private lateinit var controller: ActivityController<ComponentActivity>
    private var downMillis = 0L

    @Before
    fun setUp() {
        val application = RuntimeEnvironment.getApplication()
        shadowOf(application.packageManager)
            .addActivityIfNotPresent(android.content.ComponentName(application, ComponentActivity::class.java))
        controller = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        val activity = controller.get()
        val policy = PdfPenInputPolicy()
        val compose = ComposeView(activity)
        compose.setContent {
            val scope = rememberCoroutineScope()
            val axes = PdfStylusAxes()
            Box(
                Modifier.fillMaxSize()
                    .pdfPenInputGuard(policy, { true }, {}, {})
                    .motionEventSpy(axes::record)
                    .pointerInput(Unit) {
                        fun point(sample: SharedPdfInkSample) = PdfPoint(
                            sample.position.x / 1_000f, sample.position.y / 1_000f, sample.eventTimeMillis, sample.pressure,
                        ).also { samples += sample }
                        awaitEachPdfInkDown(policy, isStylusOnlyMode = false) { down ->
                            val isPen = down.type.isPdfPen
                            val hold = PdfShapeHold(down.position, down.uptimeMillis, this.density)
                            drawing.onDrawStart(0, point(axes.sample(down.position, down.uptimeMillis, isPen)), InkType.PEN, Color.Black, 0.008f)
                            while (true) {
                                val event = awaitPdfInkEvent(hold)
                                if (event == null) {
                                    hold.onRested(drawing, 1f, scope)
                                    continue
                                }
                                val change = event.changes.firstOrNull { it.id == down.id } ?: continue
                                hold.onEvent(change.uptimeMillis, change.position)
                                if (!change.pressed) break
                                change.historical.forEach { drawing.onDraw(point(axes.sample(it.position, it.uptimeMillis, isPen))) }
                                drawing.onDraw(point(axes.sample(change.position, change.uptimeMillis, isPen)))
                            }
                        }
                    }
            )
        }
        activity.setContentView(compose)
        idle(100)
        view = compose
        assertTrue(view.width > 0)
    }

    /** Compose keeps one frame dispatcher for all tests: a frame still pending at the end would block the next test. */
    @After
    fun tearDown() {
        controller.pause().stop().destroy()
        repeat(5) { idle(100) }
    }

    private fun idle(millis: Long) = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(millis))

    private fun coords(x: Float, y: Float, pressure: Float) = PointerCoords().apply { this.x = x; this.y = y; this.pressure = pressure }

    /** One event with [points] as its batch; the last one is the current sample. */
    private fun send(action: Int, tool: Int, vararg points: Triple<Float, Float, Float>) {
        val now = SystemClock.uptimeMillis()
        if (action == MotionEvent.ACTION_DOWN) downMillis = now
        val first = now - (points.size - 1) * 2L
        val event = MotionEvent.obtain(
            downMillis, first, action, 1,
            arrayOf(PointerProperties().apply { id = 0; toolType = tool }),
            arrayOf(points[0].let { coords(it.first, it.second, it.third) }),
            0, 0, 1f, 1f, 0, 0, InputDevice.SOURCE_STYLUS or InputDevice.SOURCE_TOUCHSCREEN, 0,
        )
        points.drop(1).forEachIndexed { i, p -> event.addBatch(first + (i + 1) * 2L, arrayOf(coords(p.first, p.second, p.third)), 0) }
        view.dispatchTouchEvent(event)
        event.recycle()
    }

    private fun drawCircle(tool: Int) {
        fun at(i: Int) = (i * 2 * PI / 60).let { Triple((160 + 100 * cos(it)).toFloat(), (200 + 100 * sin(it)).toFloat(), 0.5f) }
        send(MotionEvent.ACTION_DOWN, tool, at(0))
        for (i in 1..60) {
            idle(8)
            send(MotionEvent.ACTION_MOVE, tool, at(i))
        }
    }

    @Test
    fun `coalesced pen samples arrive with their own pressure`() {
        val pen = MotionEvent.TOOL_TYPE_STYLUS
        send(MotionEvent.ACTION_DOWN, pen, Triple(50f, 50f, 0.1f))
        idle(8)
        send(MotionEvent.ACTION_MOVE, pen, Triple(54f, 50f, 0.2f), Triple(58f, 51f, 0.3f), Triple(62f, 52f, 0.4f))
        assertEquals(listOf(0.1f, 0.2f, 0.3f, 0.4f), samples.map { it.pressure })
        assertEquals(listOf(50f, 54f, 58f, 62f), samples.map { it.position.x })
        assertTrue(requireNotNull(drawing.currentAnnotation).points.all { it.pressure >= 0f })
    }

    @Test
    fun `a finger draws without pressure`() {
        val finger = MotionEvent.TOOL_TYPE_FINGER
        send(MotionEvent.ACTION_DOWN, finger, Triple(50f, 50f, 0.7f))
        idle(8)
        send(MotionEvent.ACTION_MOVE, finger, Triple(80f, 50f, 0.8f))
        assertTrue(samples.isNotEmpty() && samples.all { it.pressure < 0f })
        assertTrue(requireNotNull(drawing.currentAnnotation).points.none { it.pressure >= 0f })
    }

    @Test
    fun `a pen resting without sending anything turns the stroke into a shape`() {
        drawCircle(MotionEvent.TOOL_TYPE_STYLUS)
        assertNull(drawing.heldShape)
        // Coroutine timeouts run on the real clock, frames on Robolectric's.
        repeat(30) {
            idle(10)
            Thread.sleep(30)
        }
        assertNotNull(drawing.heldShape)
    }

    @Test
    fun `a pen resting with small movements does so too and a lift never does`() {
        drawCircle(MotionEvent.TOOL_TYPE_STYLUS)
        repeat(70) { i ->
            idle(8)
            send(MotionEvent.ACTION_MOVE, MotionEvent.TOOL_TYPE_STYLUS, Triple(260f + (i % 2), 200f, 0.5f))
        }
        assertNotNull(drawing.heldShape)
    }

    @Test
    fun `an ordinary stroke stays as drawn however long ago it was`() {
        drawCircle(MotionEvent.TOOL_TYPE_STYLUS)
        idle(100)
        send(MotionEvent.ACTION_UP, MotionEvent.TOOL_TYPE_STYLUS, Triple(260f, 200f, 0f))
        idle(2_000)
        assertNull(drawing.heldShape)
        assertNull(requireNotNull(drawing.onDrawEnd()).let { drawing.handDrawnStroke })
    }
}
