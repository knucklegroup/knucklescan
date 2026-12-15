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

import kotlin.math.abs
import org.assertj.core.api.Assertions.assertThat
import org.junit.Test
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.Point
import org.opencv.core.Scalar
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc

class SkewCorrectionTest {

    init { nu.pattern.OpenCV.loadLocally() }

    @Test
    fun `fold maps horizontal normals to zero`() {
        assertThat(SkewCorrection.foldPiHalf(Math.PI / 2.0)).isCloseTo(0.0, within(1e-9))
        assertThat(SkewCorrection.foldPiHalf(0.0)).isCloseTo(0.0, within(1e-9))
        assertThat(SkewCorrection.foldPiHalf(Math.PI / 4.0)).isCloseTo(-Math.PI / 4.0, within(1e-9))
    }

    @Test
    fun `six degree tilt is detected with the correction sign`() {
        val page = textLines(900, 1300)
        val tilted = rotate(page, 6.0)
        try {
            val angle = SkewCorrection.determineSkew(tilted)
            assertThat(angle).isNotNull()
            assertThat(angle!!).isCloseTo(-6.0, within(1.0))
        } finally {
            releaseAll(page, tilted)
        }
    }

    @Test
    fun `correction levels the page back to zero residual`() {
        val page = textLines(900, 1300)
        val tilted = rotate(page, 6.0)
        try {
            val fixed = SkewCorrection.correctSkew(tilted)
            try {
                assertThat(fixed.cols()).isEqualTo(tilted.cols())
                assertThat(fixed.rows()).isEqualTo(tilted.rows())
                val residual = SkewCorrection.determineSkew(fixed)
                assertThat(residual == null || abs(residual) < 0.75).isTrue()
            } finally {
                fixed.release()
            }
        } finally {
            releaseAll(page, tilted)
        }
    }

    @Test
    fun `straight page is returned untouched`() {
        val page = textLines(900, 1300)
        try {
            val fixed = SkewCorrection.correctSkew(page)
            try {
                val diff = Mat()
                try {
                    Core_absdiff(page, fixed, diff)
                    assertThat(Core_countNonZero(diff)).isEqualTo(0)
                } finally {
                    diff.release()
                }
            } finally {
                fixed.release()
            }
        } finally {
            page.release()
        }
    }

    @Test
    fun `blank page yields no angle`() {
        val blank = Mat(1300, 900, CvType.CV_8UC1, Scalar(255.0))
        try {
            assertThat(SkewCorrection.determineSkew(blank)).isNull()
            val fixed = SkewCorrection.correctSkew(blank)
            try {
                assertThat(fixed.cols()).isEqualTo(900)
            } finally {
                fixed.release()
            }
        } finally {
            blank.release()
        }
    }

    @Test
    fun `large tilt beyond the cap is left alone`() {
        val page = textLines(900, 1300)
        val tilted = rotate(page, 30.0)
        try {
            val fixed = SkewCorrection.correctSkew(tilted, maxAngleDeg = 10.0)
            try {
                val diff = Mat()
                try {
                    Core_absdiff(tilted, fixed, diff)
                    assertThat(Core_countNonZero(diff)).isEqualTo(0)
                } finally {
                    diff.release()
                }
            } finally {
                fixed.release()
            }
        } finally {
            releaseAll(page, tilted)
        }
    }

    @Test
    fun `low contrast color-style page still deskews`() {
        // Soft gray bars on white stand in for color-mode pages, whose gentle
        // shading gives much weaker edges than grey/B&W enhancement.
        val page = softTextLines(900, 1300)
        val tilted = rotate(page, 6.0)
        try {
            val detected = SkewCorrection.determineSkew(tilted)
            assertThat(detected).isNotNull()
            assertThat(detected!!).isCloseTo(-6.0, within(1.5))
            val fixed = SkewCorrection.correctSkew(tilted)
            try {
                val residual = SkewCorrection.determineSkew(fixed)
                assertThat(residual).isNotNull()
                assertThat(abs(residual!!)).isLessThan(0.75)
            } finally {
                fixed.release()
            }
        } finally {
            releaseAll(page, tilted)
        }
    }

    @Test
    fun `four channel input does not silently skip`() {
        val gray = textLines(900, 1300)
        try {
            val rgba = Mat()
            try {
                Imgproc.cvtColor(gray, rgba, Imgproc.COLOR_GRAY2BGRA)
                val tilted = rotate(rgba, 6.0)
                try {
                    val angle = SkewCorrection.determineSkew(tilted)
                    assertThat(angle).isNotNull()
                    assertThat(angle!!).isCloseTo(-6.0, within(1.0))
                } finally {
                    tilted.release()
                }
            } finally {
                rgba.release()
            }
        } finally {
            gray.release()
        }
    }

    /** White page with ragged horizontal bars standing in for text lines. */
    private fun textLines(width: Int, height: Int): Mat {
        val page = Mat(height, width, CvType.CV_8UC1, Scalar(255.0))
        var y = 60.0
        var row = 0
        while (y < height - 60) {
            val right = width - 60.0 - (row % 5) * 37.0
            Imgproc.rectangle(
                page,
                Point(60.0, y),
                Point(right, y + 10.0),
                Scalar(0.0),
                Imgproc.FILLED,
            )
            y += 46.0
            row++
        }
        return page
    }

    /** Low-contrast bars: soft gray ink on a gently shaded page. */
    private fun softTextLines(width: Int, height: Int): Mat {
        val page = Mat(height, width, CvType.CV_8UC1, Scalar(235.0))
        var y = 60.0
        var row = 0
        while (y < height - 60) {
            val right = width - 60.0 - (row % 5) * 37.0
            Imgproc.rectangle(
                page,
                Point(60.0, y),
                Point(right, y + 10.0),
                Scalar(150.0),
                Imgproc.FILLED,
            )
            y += 46.0
            row++
        }
        // Camera softness spreads edges and drops peak gradients, which is
        // what defeats fixed Canny thresholds on real color pages.
        Imgproc.GaussianBlur(page, page, Size(0.0, 0.0), 2.0)
        return page
    }

    private fun rotate(page: Mat, degreesCCW: Double): Mat {
        val out = Mat()
        val center = Point(page.cols() / 2.0, page.rows() / 2.0)
        val rot = Imgproc.getRotationMatrix2D(center, degreesCCW, 1.0)
        try {
            Imgproc.warpAffine(
                page,
                out,
                rot,
                Size(page.cols().toDouble(), page.rows().toDouble()),
                Imgproc.INTER_LINEAR,
                org.opencv.core.Core.BORDER_CONSTANT,
                Scalar(255.0),
            )
        } finally {
            rot.release()
        }
        return out
    }

    private fun within(delta: Double) = org.assertj.core.data.Offset.offset(delta)

    private fun Core_absdiff(a: Mat, b: Mat, dst: Mat) {
        org.opencv.core.Core.absdiff(a, b, dst)
    }

    private fun Core_countNonZero(m: Mat): Int = org.opencv.core.Core.countNonZero(m)
}
