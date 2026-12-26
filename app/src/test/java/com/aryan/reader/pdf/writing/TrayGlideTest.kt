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
import com.aryan.reader.pdf.InkType
import com.google.common.truth.Truth.assertThat
import org.junit.Test

class TrayGlideTest {
    private val space = TraySpace(1280f, 800f)
    private val tools = trayTools(isSmall = false, active = InkType.PEN, guest = null)
    private fun at(edge: TrayEdge) = trayGeometry(space, edge, tools, 3).shown()

    @Test
    fun `a glide starts and ends exactly in place`() {
        val from = at(TrayEdge.BOTTOM)
        val to = at(TrayEdge.LEFT)

        val start = trayBetween(from, to, 0f)
        assertThat(start.bounds).isEqualTo(from.bounds)
        assertThat(start.centers).isEqualTo(from.centers)
        assertThat(trayBetween(from, to, 1f)).isSameInstanceAs(to)
    }

    @Test
    fun `the tool in hand never turns more than half a circle and never fades`() {
        val pen = TrayItem.Tool(InkType.PEN)
        for (a in TrayEdge.entries) for (b in TrayEdge.entries) {
            val from = trayGeometry(space, a, tools, 3).shown(pen)
            val to = trayGeometry(space, b, tools, 3).shown(pen)
            val almost = trayBetween(from, to, 0.999f)
            assertThat(almost.poseOf(pen).turn - from.poseOf(pen).turn).isWithin(180.001f).of(0f)
            for (step in 0..20) assertThat(trayBetween(from, to, step / 20f).alphaOf(pen)).isEqualTo(1f)
        }
    }

    @Test
    fun `buttons never pass over each other while they can be seen`() {
        for (space in listOf(space, TraySpace(411f, 891f))) {
            val tools = trayTools(space.isSmall, InkType.PEN, null)
            for (a in TrayEdge.entries) for (b in TrayEdge.entries) for (step in 0..50) {
                val shown = trayBetween(
                    trayGeometry(space, a, tools, 3).shown(), trayGeometry(space, b, tools, 3).shown(), step / 50f,
                )
                if (shown.othersAlpha < 0.3f) continue
                val tray = shown.centers.filterKeys { it is TrayItem.Tool }.values.toList()
                tray.forEachIndexed { i, one ->
                    tray.drop(i + 1).forEach { assertThat((one - it).getDistance()).isAtLeast(26f) }
                }
            }
        }
    }

    @Test
    fun `turning back halfway continues from where the tray is`() {
        for (progress in listOf(0.2f, 0.4f, 0.7f, 0.95f)) {
            val halfway = trayBetween(at(TrayEdge.BOTTOM), at(TrayEdge.RIGHT), progress)

            val back = trayBetween(halfway, at(TrayEdge.BOTTOM), 0f)

            assertThat(back.bounds).isEqualTo(halfway.bounds)
            assertThat(back.othersAlpha).isWithin(0.0001f).of(halfway.othersAlpha)
            back.centers.forEach { (item, center) ->
                assertThat((center - halfway.centers.getValue(item)).getDistance()).isLessThan(0.01f)
            }
        }
    }

    @Test
    fun `a new button appears in its own place in the moving tray`() {
        val without = trayGeometry(space, TrayEdge.BOTTOM, tools, 0).shown()
        val with = at(TrayEdge.BOTTOM)

        val start = trayBetween(without, with, 0f).centers.getValue(TrayItem.Favourites)

        assertThat(start - without.bounds.center).isEqualTo(with.centers.getValue(TrayItem.Favourites) - with.bounds.center)
        assertThat(start).isNotEqualTo(Offset.Zero)
    }
}
