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
package com.aryan.reader.pdf.view

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import com.google.common.truth.Truth.assertThat
import kotlin.random.Random
import org.junit.Test

class PageCameraMathTest {
    private val area = Size(2560f, 1600f)
    private val spread = PageSpace(area, Size(2460f, 1600f), PageInsets(top = 160f, bottom = 190f, side = 16f))
    private val portraitPhone = PageSpace(Size(1080f, 2340f), Size(1080f, 1400f), PageInsets(top = 200f, bottom = 330f, side = 16f))

    private fun assertClose(actual: Offset, expected: Offset, tolerance: Float = 0.05f) {
        assertThat((actual - expected).getDistance()).isLessThan(tolerance)
    }

    @Test
    fun `beside the bars the whole page is in sight`() {
        for (space in listOf(spread, portraitPhone)) {
            val fit = space.fit
            val half = Offset(space.content.width / 2f, space.content.height / 2f)
            val middle = Offset(space.area.width / 2f, space.area.height / 2f)
            val topLeft = fit.toScreen(middle - half, space.area)
            val bottomRight = fit.toScreen(middle + half, space.area)
            assertThat(topLeft.y).isAtLeast(space.insets.top - 0.05f)
            assertThat(topLeft.x).isAtLeast(space.insets.side - 0.05f)
            assertThat(bottomRight.y).isAtMost(space.area.height - space.insets.bottom + 0.05f)
        }
    }

    @Test
    fun `full screen grows the page until it fills the area`() {
        assertThat(spread.fit.scale).isLessThan(0.8f)
        val full = spread.copy(fullness = 1f)
        assertThat(full.fit).isEqualTo(PageTransform(1f, Offset.Zero))
        var last = 0f
        for (step in 0..10) {
            val scale = spread.copy(fullness = step / 10f).fit.scale
            assertThat(scale).isGreaterThan(last)
            last = scale
        }
    }

    @Test
    fun `the point under the fingers stays under them`() {
        val random = Random(4)
        repeat(500) {
            val space = spread.copy(fullness = random.nextFloat())
            val start = space.zoomedTo(PageZoom(), 1f + random.nextFloat() * 3f, Offset(random.nextFloat() * 2560f, random.nextFloat() * 1600f))
            val from = Offset(random.nextFloat() * 2560f, random.nextFloat() * 1600f)
            val to = from + Offset(random.nextFloat() * 40f, random.nextFloat() * 40f)
            val held = space.transform(start).toLayout(from, area)
            val zoom = 1f + random.nextFloat() * 3.9f

            val free = PageZoom(zoom, space.panKeeping(start, zoom, from) + (to - from))

            assertClose(space.transform(free).toScreen(held, area), to, 0.2f)
        }
    }

    @Test
    fun `screen and page positions map both ways`() {
        val transform = spread.transform(spread.zoomedTo(PageZoom(), 2.7f, Offset(500f, 300f)))
        val pen = Offset(1234f, 567f)
        assertClose(transform.toScreen(transform.toLayout(pen, area), area), pen)
    }

    @Test
    fun `zoomed page never leaves a gap and the fitted page never moves`() {
        assertThat(spread.zoomedTo(PageZoom(), 1f, Offset.Zero, glide = Offset(900f, 900f)).pan.getDistance()).isLessThan(0.05f)
        val zoomed = spread.zoomedTo(PageZoom(), 3f, Offset(100f, 100f), glide = Offset(9000f, 9000f))
        val middle = Offset(area.width / 2f, area.height / 2f)
        val topLeft = spread.transform(zoomed).toScreen(middle - Offset(1230f, 800f), area)
        assertClose(topLeft, Offset(16f, 160f), 0.2f)
    }

    @Test
    fun `letting go of a pinch below the fit returns to the fit`() {
        val pinched = spread.dragged(PageZoom(), 0.6f, area.middle, area.middle, giveWay = 180f)
        assertThat(pinched.zoom).isWithin(0.001f).of(0.88f)

        assertThat(spread.zoomedTo(pinched, pinched.zoom, area.middle).zoom).isEqualTo(1f)
        assertThat(spread.zoomedTo(pinched, pinched.zoom, area.middle).pan.getDistance()).isLessThan(0.05f)
    }

    @Test
    fun `past the edge the page follows less and less`() {
        val start = spread.zoomedTo(PageZoom(), 2f, area.middle)
        var last = start.pan.x
        var lastStep = Float.MAX_VALUE
        val limit = spread.panRange(2f).x.endInclusive
        for (drag in 2000..8000 step 500) {
            val pan = spread.dragged(start, 1f, Offset.Zero, Offset(drag.toFloat(), 0f), giveWay = 180f).pan.x
            assertThat(pan).isGreaterThan(last)
            assertThat(pan).isLessThan(limit + 180f)
            if (last > limit) {
                assertThat(pan - last).isLessThan(lastStep)
                lastStep = pan - last
            }
            last = pan
        }
    }

    @Test
    fun `a saved view comes back exactly`() {
        val saved = PageTransform(2.4f, Offset(-300f, 120f))
        val shown = spread.transform(spread.stateFor(saved))
        assertThat(shown.scale).isWithin(0.0001f).of(saved.scale)
        assertClose(shown.offset, saved.offset)
    }

    @Test
    fun `springs settle without swinging past`() {
        val spring = CalmSpring(0f, 420f).apply { aim(100f) }
        var last = 0f
        repeat(120) {
            spring.step(1 / 120f)
            assertThat(spring.value).isAtLeast(last)
            assertThat(spring.value).isAtMost(100.001f)
            last = spring.value
        }
        assertThat(spring.isNearTarget(0.05f)).isTrue()
    }

    @Test
    fun `while settling the focus stays put`() {
        val start = spread.dragged(PageZoom(), 6.5f, Offset(900f, 700f), Offset(900f, 700f), 180f)
        val end = spread.zoomedTo(start, start.zoom, Offset(900f, 700f))
        val held = spread.transform(start).toLayout(Offset(900f, 700f), area)
        val springs = listOf(start.zoom to end.zoom, start.pan.x to end.pan.x, start.pan.y to end.pan.y)
            .map { (a, b) -> CalmSpring(a, 420f).apply { aim(b) } }
        repeat(60) {
            springs.forEach { it.step(1 / 60f) }
            val now = PageZoom(springs[0].value, Offset(springs[1].value, springs[2].value))
            assertClose(spread.transform(now).toScreen(held, area), Offset(900f, 700f), 0.5f)
        }
    }

    private val Size.middle get() = Offset(width / 2f, height / 2f)
}
