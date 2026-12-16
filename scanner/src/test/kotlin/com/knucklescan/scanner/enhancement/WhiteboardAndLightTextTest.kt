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
package com.knucklescan.scanner.enhancement

import com.knucklescan.scanner.enhanceLightTextImage
import com.knucklescan.scanner.enhanceWhiteboardImage
import com.knucklescan.scanner.releaseAll
import org.assertj.core.api.Assertions.assertThat
import org.junit.Test
import org.opencv.core.Core
import org.opencv.core.Mat
import org.opencv.core.Rect
import org.opencv.core.Scalar
import org.opencv.imgproc.Imgproc

class WhiteboardAndLightTextTest {

    init {
        nu.pattern.OpenCV.loadLocally()
    }

    @Test
    fun `whiteboard bleaches the background and pops marker ink`() {
        // Warm dim board with a blue marker swatch and a dark ink bar.
        // Illuminant factors multiply the 225 paper level.
        val marker = Rect(500, 700, 200, 120)
        val input = SyntheticPage()
            .illuminant(0.84, 0.89, 0.95)
            .lightFalloff(0.25)
            .rect(marker, Scalar(200.0, 80.0, 30.0))
            .rect(Rect(500, 900, 200, 60), 40)
            .build()
        val corner = Rect(20, 20, 60, 60)
        val out = enhanceWhiteboardImage(input)
        try {
            assertThat(out.channels()).isEqualTo(3)
            // Board corner lands near white despite the warm dim illuminant.
            val bg = Core.mean(out.submat(Rect(20, 20, 60, 60))).`val`
            assertThat((bg[0] + bg[1] + bg[2]) / 3.0).isGreaterThan(235.0)
            // Marker ink gains saturation while the dark bar stays dark.
            assertThat(meanSaturation(out, marker))
                .isGreaterThan(meanSaturation(input, marker) + 10.0)
            val bar = Core.mean(out.submat(Rect(520, 910, 160, 40))).`val`
            assertThat((bar[0] + bar[1] + bar[2]) / 3.0).isLessThan(120.0)
        } finally {
            releaseAll(input, out)
        }
    }

    @Test
    fun `light text lifts faint print without blowing out the page`() {
        // Pencil-gray text on paper: barely 35 levels apart.
        val text = Rect(400, 700, 400, 100)
        val input = SyntheticPage()
            .rect(text, 190)
            .build()
        val out = enhanceLightTextImage(input)
        try {
            assertThat(out.channels()).isEqualTo(3)
            val bgIn = grayMean(input, Rect(60, 60, 80, 80))
            val txIn = grayMean(input, text.inset(20))
            val bgOut = grayMean(out, Rect(60, 60, 80, 80))
            val txOut = grayMean(out, text.inset(20))
            // Contrast grows and the background stays paper-white.
            assertThat(bgOut - txOut).isGreaterThan((bgIn - txIn) * 1.5)
            assertThat(bgOut).isGreaterThan(235.0)
        } finally {
            releaseAll(input, out)
        }
    }

    private fun grayMean(bgr: Mat, area: Rect): Double {
        val gray = Mat()
        Imgproc.cvtColor(bgr.submat(area), gray, Imgproc.COLOR_BGR2GRAY)
        val mean = Core.mean(gray).`val`[0]
        gray.release()
        return mean
    }

    private fun meanSaturation(bgr: Mat, area: Rect): Double {
        val hsv = Mat()
        Imgproc.cvtColor(bgr.submat(area), hsv, Imgproc.COLOR_BGR2HSV)
        val channels = ArrayList<Mat>(2)
        Core.split(hsv, channels)
        val mean = Core.mean(channels[1]).`val`[0]
        hsv.release()
        channels.forEach { it.release() }
        return mean
    }
}
