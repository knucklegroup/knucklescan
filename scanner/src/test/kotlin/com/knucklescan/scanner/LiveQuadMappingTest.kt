/*
 * Copyright 2025-2026 The FairScan authors
 *
 * This program is free software: you can redistribute it and/or modify it
 * under the terms of the GNU General Public License as published by the Free
 * Software Foundation, either version 3 of the License, or (at your option)
 * any later version.
 * This program is distributed in the hope that it will be useful, but WITHOUT
 * ANY WARRANTY; without even the implied warranty of MERCHANTABILITY or
 * FITNESS FOR A PARTICULAR PURPOSE. See the GNU General Public License for
 * more details.
 * You should have received a copy of the GNU General Public License along with
 * this program. If not, see <https://www.gnu.org/licenses/>.
 *
 * Adapted for knucklescan from FairScan (https://github.com/pynicolas/FairScan),
 * used under GPL-3.0-or-later. See THIRD_PARTY_NOTICES.md.
 */
package com.knucklescan.scanner

import org.assertj.core.api.Assertions.assertThat
import org.junit.Test

/**
 * The live overlay normalizes the mask-space quad into display coordinates.
 * Odd quarter-turns swap the frame axes, so normalization must divide by
 * the rotated size; dividing by the mask size stretches the box whenever
 * the phone is held sideways. Non-square mask so the axis swap is visible.
 */
class LiveQuadMappingTest {

    // Mask-space document corners on a 120x80 mask.
    private val quad = Quad(Point(30, 20), Point(90, 20), Point(90, 60), Point(30, 60))

    private fun cornersOf(q: Quad) = setOf(q.topLeft, q.topRight, q.bottomRight, q.bottomLeft)

    @Test
    fun `upright frame normalizes by mask size`() {
        val got = quad.toDisplayNormalized(120, 80, 0)
        assertThat(cornersOf(got)).containsExactlyInAnyOrder(
            Point(0.25, 0.25),
            Point(0.75, 0.25),
            Point(0.75, 0.75),
            Point(0.25, 0.75),
        )
    }

    @Test
    fun `ninety degree turn normalizes by swapped size`() {
        // CW: (x, y) -> (H - y, x); display frame is 80x120.
        val got = quad.toDisplayNormalized(120, 80, 90)
        assertThat(cornersOf(got)).containsExactlyInAnyOrder(
            Point(0.75, 0.25),
            Point(0.75, 0.75),
            Point(0.25, 0.75),
            Point(0.25, 0.25),
        )
    }

    @Test
    fun `one-eighty turn stays inside the unit square`() {
        // (x, y) -> (W - x, H - y).
        val got = quad.toDisplayNormalized(120, 80, 180)
        assertThat(cornersOf(got)).containsExactlyInAnyOrder(
            Point(0.75, 0.75),
            Point(0.25, 0.75),
            Point(0.25, 0.25),
            Point(0.75, 0.25),
        )
    }

    @Test
    fun `two-seventy turn normalizes by swapped size`() {
        // CW 270: (x, y) -> (y, W - x); display frame is 80x120.
        val got = quad.toDisplayNormalized(120, 80, 270)
        assertThat(cornersOf(got)).containsExactlyInAnyOrder(
            Point(0.25, 0.75),
            Point(0.25, 0.25),
            Point(0.75, 0.25),
            Point(0.75, 0.75),
        )
    }
}
