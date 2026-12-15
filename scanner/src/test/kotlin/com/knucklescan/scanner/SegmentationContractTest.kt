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

import com.knucklescan.scanner.segmentation.ConstantSegmenter
import com.knucklescan.scanner.segmentation.PROBMAP_THRESHOLD
import com.knucklescan.scanner.segmentation.Segmentation
import com.knucklescan.scanner.segmentation.allocateProbmapBuffer
import com.knucklescan.scanner.segmentation.clampProbmap
import com.knucklescan.scanner.segmentation.probmapFromFloatBuffer
import org.assertj.core.api.Assertions.assertThat
import org.junit.Test
import org.opencv.core.CvType

class SegmentationContractTest {

    init {
        nu.pattern.OpenCV.loadLocally()
    }

    @Test
    fun `raw model outputs are clamped to valid probabilities`() {
        assertThat(clampProbmap(floatArrayOf(-0.5f, 0.25f, 1.5f)))
            .containsExactly(0f, 0.25f, 1f)
    }

    @Test
    fun `probmap is read row-major from the output buffer`() {
        val buffer = allocateProbmapBuffer(2, 1)
        buffer.asFloatBuffer().put(floatArrayOf(-1f, 2f))
        assertThat(probmapFromFloatBuffer(buffer, 2, 1)).containsExactly(0f, 1f)
    }

    @Test
    fun `binary mask thresholds at one half`() {
        val segmentation = Segmentation(floatArrayOf(0.49f, PROBMAP_THRESHOLD, 0.9f, 0.1f), 2, 2)
        val mat = segmentation.toMat()
        try {
            assertThat(mat.type()).isEqualTo(CvType.CV_8UC1)
            assertThat(mat.get(0, 0)[0]).isEqualTo(0.0)
            assertThat(mat.get(0, 1)[0]).isEqualTo(255.0)
            assertThat(mat.get(1, 0)[0]).isEqualTo(255.0)
            assertThat(mat.get(1, 1)[0]).isEqualTo(0.0)
        } finally {
            mat.release()
        }
    }

    @Test
    fun `grayscale preview spans the full byte range`() {
        val segmentation = Segmentation(floatArrayOf(0f, 0.5f, 1f, 0.25f), 2, 2)
        val bytes = segmentation.toGrayscaleBytes()
        assertThat(bytes.map { it.toInt() and 0xFF }).containsExactly(0, 127, 255, 63)
    }

    @Test
    fun `inset document mask detects a quad near the inset rect`() {
        val width = 48
        val height = 36
        val left = 8.0
        val top = 6.0
        val right = 40.0
        val bottom = 30.0
        val probmap = FloatArray(width * height) { i ->
            val x = (i % width).toDouble()
            val y = (i / width).toDouble()
            if (x in left..right && y in top..bottom) 1f else 0f
        }
        val segmentation = Segmentation(probmap, width, height)

        val quad = detectDocumentQuad(segmentation, ImageSize(width, height), Mode.IMPORT)
        assertThat(quad).isNotNull()
        quad!!
        assertThat(quad.isConvex()).isTrue()
        val expected = listOf(
            com.knucklescan.scanner.Point(left, top),
            com.knucklescan.scanner.Point(right, top),
            com.knucklescan.scanner.Point(right, bottom),
            com.knucklescan.scanner.Point(left, bottom),
        )
        val actual = listOf(quad.topLeft, quad.topRight, quad.bottomRight, quad.bottomLeft)
        val tolerance = 3.0
        assertThat(actual.size).isEqualTo(expected.size)
        expected.forEach { want ->
            assertThat(actual.minOf { got -> kotlin.math.hypot(got.x - want.x, got.y - want.y) })
                .isLessThan(tolerance)
        }
    }

    @Test
    fun `empty mask detects no document`() {
        val segmenter = ConstantSegmenter(probability = 0f, width = 48, height = 36)
        val rgb = ByteArray(96 * 72 * 3) { 0x7F }
        val segmentation = segmenter.segmentRgb(rgb, 96, 72)

        assertThat(detectDocumentQuad(segmentation, ImageSize(96, 72), Mode.IMPORT)).isNull()
    }
}
