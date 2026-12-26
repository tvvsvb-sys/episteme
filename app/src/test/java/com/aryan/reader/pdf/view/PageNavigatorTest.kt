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
import com.google.common.truth.Truth.assertThat
import org.junit.Test

class PageNavigatorTest {
    private var rules = PageGestureRules(isZoomLocked = false, isHeld = false, mayPanWithOneFinger = true, isZoomed = false)
    private val navigator = PageNavigator(density = 1f, touchSlop = 8f)
    private var time = 0L

    private fun send(a: Offset? = null, b: Offset? = null, c: Offset? = null): List<PageGestureStep> {
        time += 16
        val touches = listOf(a, b, c).mapIndexedNotNull { i, p -> p?.let { PageTouch(i.toLong(), it) } }
        return navigator.onTouches(touches, time, rules)
    }

    private fun twoFingers(steps: Int, move: (Float) -> Pair<Offset, Offset>): List<PageGestureStep> =
        (0..steps).flatMap { i -> move(i / steps.toFloat()).let { send(it.first, it.second) } } + send()

    private val left = Offset(300f, 400f)
    private val right = Offset(600f, 400f)

    @Test
    fun `an uneven two finger swipe turns one page and never zooms`() {
        // The right finger is faster, so the distance between them changes on the way.
        val steps = twoFingers(20) { left + Offset(-200f * it, 10f * it) to right + Offset(-260f * it, -8f * it) }

        assertThat(steps).containsExactly(PageGestureStep.Swipe(-1))
    }

    @Test
    fun `a pinch that drifts zooms and never turns the page`() {
        val steps = twoFingers(20) { left + Offset(-150f * it, 0f) to right + Offset(210f * it, 20f * it) }

        assertThat(steps.filterIsInstance<PageGestureStep.Swipe>()).isEmpty()
        assertThat(steps.first()).isInstanceOf(PageGestureStep.Begin::class.java)
        assertThat(steps.last()).isInstanceOf(PageGestureStep.End::class.java)
        val last = steps.filterIsInstance<PageGestureStep.Move>().last()
        assertThat(last.stretch).isGreaterThan(1.9f)
    }

    @Test
    fun `the page does not jump when a gesture is recognised`() {
        val steps = twoFingers(30) { left + Offset(-150f * it, 0f) to right + Offset(150f * it, 0f) }

        val first = steps.filterIsInstance<PageGestureStep.Move>().first()
        assertThat(first.stretch).isWithin(0.05f).of(1f)
        assertThat((first.to - first.from).getDistance()).isLessThan(8f)
    }

    @Test
    fun `one finger only moves a zoomed page`() {
        fun drag() = listOf(send(left), send(left + Offset(20f, 0f)), send(left + Offset(60f, 0f)), send()).flatten()
        assertThat(drag()).isEmpty()

        rules = rules.copy(isZoomed = true)
        assertThat(drag().map { it::class }).containsExactly(
            PageGestureStep.Begin::class, PageGestureStep.Move::class, PageGestureStep.End::class,
        ).inOrder()

        for (still in listOf(rules.copy(isHeld = true), rules.copy(isZoomLocked = true), rules.copy(mayPanWithOneFinger = false))) {
            rules = still
            assertThat(drag()).isEmpty()
        }
    }

    @Test
    fun `a finger that something on the page took does not move it`() {
        rules = rules.copy(isZoomed = true)
        send(left)
        time += 16
        val touch = listOf(PageTouch(0L, left + Offset(30f, 0f)))
        assertThat(navigator.onTouches(touch, time, rules, isTaken = true)).isEmpty()
        assertThat(send(left + Offset(90f, 0f))).isEmpty()
    }

    @Test
    fun `a held page still zooms and moves with two fingers`() {
        rules = rules.copy(isHeld = true, isZoomed = true)

        val steps = twoFingers(10) { left + Offset(0f, 80f * it) to right + Offset(0f, 80f * it) }

        assertThat(steps.filterIsInstance<PageGestureStep.Move>()).isNotEmpty()
        assertThat(steps.filterIsInstance<PageGestureStep.Swipe>()).isEmpty()
    }

    @Test
    fun `a locked page turns but never zooms or moves`() {
        rules = rules.copy(isZoomLocked = true, isZoomed = true)

        val swipe = twoFingers(20) { left + Offset(180f * it, 0f) to right + Offset(200f * it, 0f) }
        assertThat(swipe).containsExactly(PageGestureStep.Swipe(1))

        val pinch = twoFingers(20) { left + Offset(-120f * it, 0f) to right + Offset(120f * it, 0f) }
        assertThat(pinch).containsExactly(PageGestureStep.ZoomIsLocked)
    }

    @Test
    fun `the finger left after a pinch does nothing`() {
        rules = rules.copy(isZoomed = true)
        send(left, right)
        send(left + Offset(-60f, 0f), right + Offset(60f, 0f))
        val lifted = send(left + Offset(-60f, 0f), null)
        assertThat(lifted.single()).isInstanceOf(PageGestureStep.End::class.java)
        assertThat(send(left + Offset(-300f, 0f), null)).isEmpty()
        assertThat(navigator.ownsFingers).isTrue()
        send()
        assertThat(navigator.ownsFingers).isFalse()
    }

    @Test
    fun `three fingers and a resting hand do nothing`() {
        rules = rules.copy(isHeld = true)
        send(left, right, Offset(700f, 700f))
        assertThat(send(left + Offset(-90f, 0f), right + Offset(-90f, 0f), Offset(610f, 700f))).isEmpty()
        assertThat(send(left + Offset(-190f, 0f), right + Offset(-190f, 0f), null)).isEmpty()
        send()
        repeat(40) { assertThat(send(left + Offset(it * 5f, it.toFloat()))).isEmpty() }
    }

    @Test
    fun `the pen landing stops the page where it is`() {
        rules = rules.copy(isZoomed = true)
        send(left)
        send(left + Offset(20f, 0f))
        send(left + Offset(90f, 0f))
        val steps = navigator.cancel()
        assertThat(steps).containsExactly(PageGestureStep.End(left + Offset(90f, 0f), Offset.Zero))
    }
}
