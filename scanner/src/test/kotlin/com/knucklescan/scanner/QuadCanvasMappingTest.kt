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
import org.assertj.core.data.Offset.offset
import org.junit.Test

/**
 * Overlay mapping must use the same transform as the preview: fill covers
 * the canvas and crops the overflow, fit keeps the whole frame visible and
 * letterboxes the rest. A sideways phone inside the portrait lock gets the
 * fit path, so a spread filling the sensor frame maps fully on-screen.
 */
class QuadCanvasMappingTest {

    private val fullFrame = Quad(Point(0, 0), Point(1, 0), Point(1, 1), Point(0, 1))

    @Test
    fun `fill covers portrait canvas and crops landscape sides`() {
        // 1080x2000 canvas, 3:2 landscape frame.
        val pts = mapQuadToCanvas(fullFrame, 1.5f, 1080.0, 2000.0, fill = true)
        assertThat(pts[0].x).isCloseTo(-960.0, offset(0.001))
        assertThat(pts[0].y).isCloseTo(0.0, offset(0.001))
        assertThat(pts[2].x).isCloseTo(2040.0, offset(0.001))
        assertThat(pts[2].y).isCloseTo(2000.0, offset(0.001))
    }

    @Test
    fun `fit keeps the whole landscape frame on portrait canvas`() {
        val pts = mapQuadToCanvas(fullFrame, 1.5f, 1080.0, 2000.0, fill = false)
        for (p in pts) {
            assertThat(p.x).isBetween(0.0, 1080.0)
            assertThat(p.y).isBetween(0.0, 2000.0)
        }
        // Letterboxed: full width, vertically centered 720px band.
        assertThat(pts[0].x).isCloseTo(0.0, offset(0.001))
        assertThat(pts[0].y).isCloseTo(640.0, offset(0.001))
        assertThat(pts[2].x).isCloseTo(1080.0, offset(0.001))
        assertThat(pts[2].y).isCloseTo(1360.0, offset(0.001))
    }

    @Test
    fun `missing aspect falls back to a naive stretch`() {
        val pts = mapQuadToCanvas(fullFrame, null, 1080.0, 2000.0, fill = false)
        assertThat(pts[0]).isEqualTo(Point(0, 0))
        assertThat(pts[2]).isEqualTo(Point(1080, 2000))
    }
}
