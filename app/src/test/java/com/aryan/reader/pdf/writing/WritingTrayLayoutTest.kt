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

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import com.aryan.reader.pdf.InkType
import com.google.common.truth.Truth.assertThat
import org.junit.Test

class WritingTrayLayoutTest {
    private val tablet = TraySpace(1280f, 800f)
    private val portraitTablet = TraySpace(800f, 1280f)
    private val phone = TraySpace(411f, 891f)
    private val tabletTools = trayTools(isSmall = false, active = InkType.PEN, guest = null)
    private val phoneTools = trayTools(isSmall = true, active = InkType.PEN, guest = null)

    @Test
    fun `tablet tray is one row at the bottom middle`() {
        val tray = trayGeometry(tablet, TrayEdge.BOTTOM, tabletTools, favouriteCount = 3)

        assertThat(tray.bounds.height).isEqualTo(68f)
        assertThat(tray.bounds.bottom).isEqualTo(792f)
        assertThat(tray.bounds.center.x).isWithin(0.01f).of(640f)
        assertThat(tray.slots.values.map { it.center.y }.distinct()).hasSize(1)
    }

    @Test
    fun `phone tray uses two rows with the pens on top`() {
        val tray = trayGeometry(phone, TrayEdge.BOTTOM, phoneTools, favouriteCount = 7)

        assertThat(tray.bounds.width).isAtMost(411f - 12f)
        val pen = tray.slots.getValue(TrayItem.Tool(InkType.PEN))
        val undo = tray.slots.getValue(TrayItem.Undo)
        assertThat(pen.bottom).isAtMost(undo.top)
        assertThat(tray.slots).doesNotContainKey(TrayItem.Fold)
    }

    @Test
    fun `pens of a top tray are nearest to the page`() {
        val tray = trayGeometry(phone, TrayEdge.TOP, phoneTools, favouriteCount = 3)

        val pen = tray.slots.getValue(TrayItem.Tool(InkType.PEN))
        assertThat(pen.top).isAtLeast(tray.slots.getValue(TrayItem.Undo).bottom)
        assertThat(pen.bottom).isEqualTo(tray.bounds.height)
    }

    @Test
    fun `every control stays inside the tray and keeps a full touch target`() {
        for (space in listOf(
            tablet, portraitTablet, phone, TraySpace(360f, 640f), TraySpace(640f, 360f),
            TraySpace(1280f, 800f, top = 104f, bottom = 104f), TraySpace(1280f, 800f, top = 112f, bottom = 104f),
        )) {
            for (edge in TrayEdge.entries) {
                val tools = trayTools(space.isSmall, InkType.PEN, null)
                for (favourites in 0..8) {
                    val tray = trayGeometry(space, edge, tools, favourites)
                    val inside = Rect(Offset.Zero, tray.bounds.size)
                    tray.slots.forEach { (item, slot) ->
                        val name = "$space $edge $favourites $item $slot in $inside"
                        assertWithin(name, slot, inside)
                        if (item != TrayItem.Favourites) {
                            assertThat(slot.height).isAtLeast(47.99f)
                            assertThat(slot.width).isAtLeast(if (space.width < 400f) 40f else 47.99f)
                        }
                    }
                    val slots = tray.slots.values.toList()
                    slots.forEachIndexed { i, a ->
                        slots.drop(i + 1).forEach { b ->
                            assertThat(a.deflate(0.01f).overlaps(b.deflate(0.01f))).isFalse()
                        }
                    }
                    assertWithin("tray on screen $space $edge $favourites ${tray.bounds}", tray.bounds, Rect(0f, space.top, space.width, space.height - space.bottom))
                }
            }
        }
    }

    private fun assertWithin(name: String, inner: Rect, outer: Rect) {
        val fits = inner.left >= outer.left - 0.01f && inner.top >= outer.top - 0.01f &&
            inner.right <= outer.right + 0.01f && inner.bottom <= outer.bottom + 0.01f
        com.google.common.truth.Truth.assertWithMessage(name).that(fits).isTrue()
    }

    @Test
    fun `side edges are only for screens with room`() {
        assertThat(trayEdgeFor(TrayEdge.LEFT, tablet)).isEqualTo(TrayEdge.LEFT)
        assertThat(trayEdgeFor(TrayEdge.LEFT, phone)).isEqualTo(TrayEdge.BOTTOM)
        assertThat(trayEdgeFor(TrayEdge.RIGHT, TraySpace(1000f, 480f))).isEqualTo(TrayEdge.BOTTOM)
        assertThat(trayEdgeFor(TrayEdge.TOP, phone)).isEqualTo(TrayEdge.TOP)
    }

    @Test
    fun `a dropped tray goes to the nearest edge`() {
        assertThat(nearestTrayEdge(Offset(60f, 400f), tablet)).isEqualTo(TrayEdge.LEFT)
        assertThat(nearestTrayEdge(Offset(1230f, 380f), tablet)).isEqualTo(TrayEdge.RIGHT)
        assertThat(nearestTrayEdge(Offset(640f, 90f), tablet)).isEqualTo(TrayEdge.TOP)
        assertThat(nearestTrayEdge(Offset(640f, 700f), tablet)).isEqualTo(TrayEdge.BOTTOM)
        assertThat(nearestTrayEdge(Offset(10f, 300f), phone)).isEqualTo(TrayEdge.TOP)
    }

    @Test
    fun `insets keep the tray and pen button clear of bars`() {
        val space = TraySpace(1280f, 800f, top = 80f, bottom = 104f)

        assertThat(trayGeometry(space, TrayEdge.BOTTOM, tabletTools, 3).bounds.bottom).isEqualTo(800f - 104f - 8f)
        assertThat(trayGeometry(space, TrayEdge.TOP, tabletTools, 3).bounds.top).isEqualTo(88f)
        assertThat(penButtonBounds(space, TrayEdge.BOTTOM).bottom).isAtMost(800f - 104f)
        assertThat(penButtonBounds(space, TrayEdge.LEFT).left).isEqualTo(14f)
        assertThat(penButtonBounds(space, TrayEdge.TOP).top).isAtLeast(80f)
    }

    @Test
    fun `a pen picked from the shelf joins the tray in its place`() {
        val tools = trayTools(isSmall = false, active = InkType.MARKER, guest = null)

        assertThat(tools).contains(InkType.MARKER)
        assertThat(tools).doesNotContain(InkType.BRUSH)
        assertThat(tools.indexOf(InkType.MARKER)).isEqualTo(tools.indexOf(InkType.PENCIL) + 1)
        // Going back to a pen of the tray keeps the guest.
        assertThat(trayTools(isSmall = false, active = InkType.PEN, guest = InkType.MARKER)).isEqualTo(tools)
    }

    @Test
    fun `a tool that does not work in this view is left out`() {
        val tools = trayTools(isSmall = false, active = InkType.PEN, guest = null, hidden = setOf(InkType.SELECT))

        assertThat(tools).isEqualTo(tabletTools - InkType.SELECT)
    }

    @Test
    fun `tray holds the default pens`() {
        assertThat(tabletTools).containsExactly(
            InkType.PEN, InkType.FOUNTAIN_PEN, InkType.BRUSH, InkType.PENCIL, InkType.HIGHLIGHTER,
            InkType.HIGHLIGHTER_ROUND, InkType.ERASER, InkType.SELECT, InkType.TEXT,
        ).inOrder()
        assertThat(phoneTools).hasSize(7)
        assertThat(phoneTools).containsAtLeast(InkType.ERASER, InkType.SELECT, InkType.TEXT)
    }

    @Test
    fun `tray moves aside only for a pen that comes near`() {
        val tray = trayGeometry(tablet, TrayEdge.BOTTOM, tabletTools, 3).bounds

        assertThat(isNearTray(Offset(640f, tray.top - 109f), tray)).isTrue()
        assertThat(isNearTray(Offset(640f, tray.top - 111f), tray)).isFalse()
        assertThat(isNearTray(Offset(tray.left - 111f, tray.center.y), tray)).isFalse()
    }

    @Test
    fun `a panel of the lower phone row does not cover the pens`() {
        val tray = trayGeometry(phone, TrayEdge.BOTTOM, phoneTools, 3)
        val button = tray.slots.getValue(TrayItem.Settings).translate(tray.bounds.topLeft)

        val panel = placeTrayPanel(button, tray.bounds, Size(328f, 380f), phone, tray.edge)

        assertThat(panel.offset.y + 380f).isAtMost(tray.bounds.top)
    }

    @Test
    fun `panels open beside their button and stay on screen`() {
        val button = Rect(Offset(300f, 724f), Size(48f, 68f))
        val bar = Rect(160f, 724f, 1120f, 792f)
        val panel = placeTrayPanel(button, bar, Size(328f, 330f), tablet, TrayEdge.BOTTOM)

        assertThat(panel.offset.y + 330f).isAtMost(button.top)
        assertThat(panel.offset.x + 164f).isWithin(0.01f).of(button.center.x)
        // It grows out of the middle of the button.
        assertThat(panel.offset + panel.origin).isEqualTo(button.center)

        val corner = placeTrayPanel(Rect(1240f, 724f, 1280f, 792f), bar, Size(328f, 330f), tablet, TrayEdge.BOTTOM)
        assertThat(corner.offset.x + 328f).isAtMost(1280f - 8f)
        val left = placeTrayPanel(Rect(16f, 300f, 64f, 348f), Rect(10f, 150f, 118f, 650f), Size(328f, 330f), tablet, TrayEdge.LEFT)
        assertThat(left.offset.x).isAtLeast(118f)
        val tall = placeTrayPanel(button, bar, Size(328f, 900f), tablet, TrayEdge.BOTTOM)
        assertThat(tall.offset.y).isEqualTo(8f)
    }

    @Test
    fun `others keep clear of the tray, and folding it never moves the page`() {
        val open = trayRoom(tablet, TrayEdge.BOTTOM, isFolded = false)
        val folded = trayRoom(tablet, TrayEdge.BOTTOM, isFolded = true)

        assertThat(open.overlays).isEqualTo(76f)
        assertThat(folded.overlays).isEqualTo(0f)
        assertThat(folded.scroll).isEqualTo(open.scroll)
        assertThat(trayRoom(tablet, TrayEdge.TOP, isFolded = false)).isEqualTo(TrayRoom(top = 76f))
        assertThat(trayRoom(tablet, TrayEdge.LEFT, isFolded = false)).isEqualTo(TrayRoom())
        assertThat(trayRoom(phone, TrayEdge.BOTTOM, isFolded = true).overlays).isEqualTo(70f)
    }
}
