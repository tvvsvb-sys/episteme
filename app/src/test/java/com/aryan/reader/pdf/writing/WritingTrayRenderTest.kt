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
package com.aryan.reader.pdf.writing

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import com.aryan.reader.pdf.InkType
import com.aryan.reader.shared.pdf.SharedPdfEraserMode
import com.aryan.reader.shared.pdf.SharedPdfPenPreset
import com.aryan.reader.shared.pdf.SharedPdfPenPresets
import com.aryan.reader.ui.theme.EpistemeDesign
import com.google.common.truth.Truth.assertThat
import java.io.File
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private const val TABLET = "w1280dp-h800dp-land-xhdpi"
private const val PHONE = "w411dp-h891dp-port-xhdpi"

/** Uses the real tray, and saves pictures of it to build/reports/writing-tray. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = android.app.Application::class, qualifiers = TABLET)
class WritingTrayRenderTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val state = WritingTrayState()
    private var isDark by mutableStateOf(false)
    private var model by mutableStateOf(sampleModel())
    private val actions = FakeActions()

    private fun show() {
        compose.setContent {
            MaterialTheme(if (isDark) darkColorScheme() else lightColorScheme()) {
                EpistemeDesign {
                    Box(Modifier.fillMaxSize().background(EpistemeDesign.colors.desk)) {
                        val paper = if (isDark) Color(0xFFD5D7D4) else Color(0xFFF7F8F6)
                        Box(Modifier.align(Alignment.Center).padding(24.dp).width(1060.dp).fillMaxHeight().background(paper))
                    }
                }
                WritingTray(model, actions, state)
            }
        }
    }

    private fun save(name: String) {
        compose.waitForIdle()
        snap(name)
    }

    private fun snap(name: String) {
        val view = compose.activity.window.decorView
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        compose.runOnUiThread { view.draw(Canvas(bitmap)) }
        val folder = File("build/reports/writing-tray").apply { mkdirs() }
        File(folder, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun saveAllPanels(device: String) {
        show()
        for (dark in listOf(false, true)) {
            isDark = dark
            val name = "$device-${if (dark) "dark" else "light"}"
            save("$name-tray")
            for (panel in WritingPanel.entries) {
                state.panel = panel
                save("$name-${panel.name.lowercase()}")
            }
            state.panel = null
            model = model.copy(tool = InkType.HIGHLIGHTER)
            state.panel = WritingPanel.TOOL
            save("$name-highlighter")
            model = model.copy(tool = InkType.ERASER)
            save("$name-eraser")
            state.panel = null
            model = model.copy(tool = InkType.PEN, isFolded = true)
            save("$name-folded")
            model = model.copy(isFolded = false)
        }
    }

    private fun thicknessNow() = actions.lastWidth

    @Test
    fun `size opens from its own button and follows a drag that starts downward`() {
        show()
        compose.onNodeWithContentDescription("Thickness and color").performClick()
        compose.waitForIdle()
        assertThat(state.panel).isEqualTo(WritingPanel.TOOL)
        val slider = compose.onNodeWithContentDescription("Thickness")
        slider.performTouchInput { down(centerLeft); up() }
        compose.waitForIdle()
        val thin = thicknessNow()
        slider.performTouchInput {
            down(centerLeft)
            moveBy(Offset(2f, 60f))
            moveBy(Offset(2f, 60f))
            moveTo(centerRight + Offset(0f, 140f))
            up()
        }
        compose.waitForIdle()
        assertThat(thicknessNow()).isGreaterThan(thin)
    }

    @Test
    fun tablet() = saveAllPanels("tablet")

    @Test
    @Config(qualifiers = PHONE)
    fun phone() = saveAllPanels("phone")

    @Test
    fun `tray on every edge`() {
        show()
        for (edge in TrayEdge.entries) {
            model = model.copy(edge = edge)
            save("tablet-edge-${edge.name.lowercase()}")
        }
        state.panel = WritingPanel.TOOL
        save("tablet-edge-right-options")
    }

    @Test
    @Config(qualifiers = "w800dp-h1280dp-port-xhdpi")
    fun `portrait tablet has two rows`() {
        show()
        save("tablet-portrait-tray")
    }

    @Test
    @Config(qualifiers = PHONE)
    fun `phone tray at the top`() {
        model = model.copy(edge = TrayEdge.TOP)
        show()
        save("phone-edge-top")
    }

    @Test
    fun `key movements`() {
        show()
        save("motion-start")
        record("rise", 220) { model = model.copy(tool = InkType.PENCIL) }
        record("options", 220) { state.panel = WritingPanel.TOOL }
        record("options-close", 160) { state.panel = null }
        record("fold", 320) { model = model.copy(isFolded = true) }
        record("unfold", 320) { model = model.copy(isFolded = false) }
        record("dock", 400) { model = model.copy(edge = TrayEdge.LEFT) }
        model = model.copy(edge = TrayEdge.BOTTOM)
        compose.waitForIdle()
        record("aside", 300) {
            state.onPointerAt(Offset(1280f, 1400f))
            state.onStrokeActive(true)
        }
    }

    private fun record(name: String, millis: Long, change: () -> Unit) {
        compose.mainClock.autoAdvance = false
        compose.runOnUiThread(change)
        // The first frame composes the change, the second one starts its clock.
        compose.mainClock.advanceTimeByFrame()
        compose.mainClock.advanceTimeByFrame()
        snap("motion-$name-000")
        for (quarter in 1..4) {
            compose.mainClock.advanceTimeBy(millis / 4)
            snap("motion-$name-${"%03d".format(quarter * 25)}")
        }
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
    }

    @Test
    fun `tapping a pen picks it and tapping it again opens its options`() {
        show()
        compose.onNodeWithContentDescription("Pencil").performClick()
        assertThat(actions.log).containsExactly("pick PENCIL")
        assertThat(state.panel).isNull()

        model = model.copy(tool = InkType.PENCIL)
        compose.onNodeWithContentDescription("Pencil").assertIsSelected().performClick()
        assertThat(state.panel).isEqualTo(WritingPanel.TOOL)
        compose.onNodeWithText("Add to favorites").performClick()
        compose.onNodeWithContentDescription("green").performClick()
        assertThat(actions.log).containsExactly("pick PENCIL", "favourite Pencil", "look PENCIL").inOrder()
    }

    @Test
    fun `undo redo and fold report to the reader`() {
        show()
        compose.onNodeWithContentDescription("Undo").performClick()
        compose.onNodeWithContentDescription("Redo").performClick()
        compose.onNodeWithContentDescription("Fold the pen tray away").performClick()
        // Redo has nothing to do in the sample.
        assertThat(actions.log).containsExactly("undo", "fold true").inOrder()

        model = model.copy(isFolded = true)
        compose.onNodeWithContentDescription("Show the pen tray").performClick()
        assertThat(actions.log.last()).isEqualTo("fold false")
    }

    @Test
    fun `dragging the handle docks the tray to the nearest edge`() {
        show()
        compose.onNodeWithContentDescription("Pen tray handle. Drag to move the tray to another edge.").performTouchInput {
            down(center)
            repeat(20) { moveBy(Offset(30f, -40f)) }
            up()
        }
        compose.waitForIdle()
        assertThat(actions.log).containsExactly("move RIGHT")
    }

    @Test
    fun `tray returns a moment after the last stroke`() {
        show()
        compose.mainClock.autoAdvance = false
        compose.runOnUiThread {
            state.onPointerAt(Offset(1280f, 1400f))
            state.onStrokeActive(true)
        }
        compose.mainClock.advanceTimeBy(200)
        assertThat(state.isAside).isTrue()
        compose.runOnUiThread { state.onStrokeActive(false) }
        // The manual clock does not announce state changes by itself.
        Snapshot.sendApplyNotifications()
        compose.mainClock.advanceTimeBy(600)
        assertThat(state.isAside).isTrue()
        compose.mainClock.advanceTimeBy(200)
        assertThat(state.isAside).isFalse()
        assertThat(state.isWriting).isFalse()
    }
}

private class FakeActions : WritingTrayActions {
    val log = mutableListOf<String>()
    override fun pickTool(tool: InkType) { log += "pick $tool" }
    var lastWidth = 0f
    override fun changeLook(tool: InkType, look: ToolLook) {
        log += "look $tool"
        lastWidth = look.width
    }
    override fun changeEraser(mode: SharedPdfEraserMode) { log += "eraser $mode" }
    override fun changeStraightHighlighter(isStraight: Boolean) { log += "straight $isStraight" }
    override fun pickFavourite(favourite: SharedPdfPenPreset) { log += "pick favourite ${favourite.id}" }
    override fun toggleFavourite(name: String) { log += "favourite $name" }
    override fun undo() { log += "undo" }
    override fun redo() { log += "redo" }
    override fun moveTo(edge: TrayEdge) { log += "move $edge" }
    override fun fold(isFolded: Boolean) { log += "fold $isFolded" }
    override fun changeSettings(settings: WritingSettings) { log += "settings" }
}

private fun sampleModel(): WritingTrayModel {
    val yellow = highlighterColors[0].color.withInkOpacity(InkType.HIGHLIGHTER, 1f)
    val sky = highlighterColors[2].color.withInkOpacity(InkType.HIGHLIGHTER, 1f)
    fun look(color: Int, units: Float) = ToolLook(penColors[color].color, units / WIDTH_UNITS_PER_PAGE)
    return WritingTrayModel(
        tool = InkType.PEN,
        looks = mapOf(
            InkType.PEN to look(1, 2.2f), InkType.GEL_PEN to look(6, 2.6f), InkType.FOUNTAIN_PEN to look(0, 3.2f),
            InkType.CALLIGRAPHY_PEN to look(0, 6f), InkType.BRUSH to look(10, 6f), InkType.PENCIL to look(9, 2.8f),
            InkType.MARKER to look(5, 8f), InkType.HIGHLIGHTER to ToolLook(yellow, 20f / WIDTH_UNITS_PER_PAGE),
            InkType.HIGHLIGHTER_ROUND to ToolLook(sky, 20f / WIDTH_UNITS_PER_PAGE), InkType.ERASER to look(0, 26f),
            InkType.SELECT to look(0, 2f), InkType.TEXT to look(0, 2f),
        ),
        favourites = listOf(
            SharedPdfPenPreset("blue", "", "PEN", 0xFF23408E.toInt(), 2.2f / WIDTH_UNITS_PER_PAGE),
        ) + SharedPdfPenPresets.defaults.takeLast(4),
        canUndo = true,
        canRedo = false,
        edge = TrayEdge.BOTTOM,
        isFolded = false,
    )
}
