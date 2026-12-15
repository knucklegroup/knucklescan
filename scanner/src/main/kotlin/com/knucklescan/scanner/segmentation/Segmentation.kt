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
package com.knucklescan.scanner.segmentation

import com.knucklescan.scanner.ImageSize
import com.knucklescan.scanner.Mask
import org.opencv.core.CvType
import org.opencv.core.Mat
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Probability threshold applied when a [Segmentation] is used as a binary [Mask].
 * Mirrors FairScan's `ImageSegmentationService.Segmentation.toMat`.
 */
const val PROBMAP_THRESHOLD = 0.5f

/** Model input normalization used by the FairScan segmentation model: `(x - 127.5) / 127.5`. */
const val SEGMENTATION_NORMALIZE_MEAN = 127.5f
const val SEGMENTATION_NORMALIZE_STD = 127.5f

/** Name of the model file expected in the app module (downloaded at build time). */
const val SEGMENTATION_MODEL_FILE = "fairscan-segmentation-model.tflite"

/** Clamps raw model outputs to the valid probability range. */
fun clampProbmap(raw: FloatArray): FloatArray {
    for (i in raw.indices) raw[i] = raw[i].coerceIn(0f, 1f)
    return raw
}

/**
 * Reads a row-major `width * height` float probmap out of a model output buffer.
 * Mirrors FairScan's `outputToArray`: rewinds, copies, and clamps to 0..1.
 */
fun probmapFromFloatBuffer(outputBuffer: ByteBuffer, width: Int, height: Int): FloatArray {
    outputBuffer.rewind()
    val maskFloats = FloatArray(width * height)
    outputBuffer.asFloatBuffer()[maskFloats]
    return clampProbmap(maskFloats)
}

/** Allocates a native-ordered direct buffer for a `width * height` float probmap. */
fun allocateProbmapBuffer(width: Int, height: Int): ByteBuffer =
    ByteBuffer.allocateDirect(4 * width * height).order(ByteOrder.nativeOrder())

/**
 * Document probability map produced by the segmentation model.
 *
 * Platform-agnostic port of FairScan's `ImageSegmentationService.Segmentation`:
 * the Android `Bitmap` helpers are replaced with plain byte arrays so this class
 * works on JVM and Android alike. It implements [Mask], so it feeds directly
 * into [com.knucklescan.scanner.detectDocumentQuad].
 */
class Segmentation(
    private val probmap: FloatArray,
    override val width: Int,
    override val height: Int,
) : Mask {
    init {
        require(probmap.size == width * height) {
            "Probmap has ${probmap.size} values for a $width x $height mask"
        }
    }

    fun get(x: Int, y: Int): Float = probmap[y * width + x]

    /** Grayscale preview bytes (0..255), row-major. */
    fun toGrayscaleBytes(): ByteArray {
        val out = ByteArray(probmap.size)
        for (i in probmap.indices) {
            out[i] = (probmap[i].coerceIn(0f, 1f) * 255f).toInt().toByte()
        }
        return out
    }

    override fun toMat(): Mat {
        val mask = Mat(height, width, CvType.CV_8UC1)
        val data = ByteArray(width * height)
        for (i in probmap.indices) {
            data[i] = if (probmap[i] >= PROBMAP_THRESHOLD) 255.toByte() else 0.toByte()
        }
        mask.put(0, 0, data)
        return mask
    }

    fun maskSize() = ImageSize(width, height)
}

data class SegmentationResult(
    val segmentation: Segmentation,
    val inferenceTimeMs: Long,
)

/**
 * Runs document segmentation on an RGB frame.
 *
 * The Android implementation (LiteRT, in `:app`) resizes the frame to the model
 * input with bilinear filtering, normalizes with [SEGMENTATION_NORMALIZE_MEAN] /
 * [SEGMENTATION_NORMALIZE_STD], runs inference, and wraps the output with
 * [probmapFromFloatBuffer]. This interface keeps the JVM pipeline testable
 * without a model file.
 */
fun interface Segmenter {
    fun segmentRgb(rgb: ByteArray, width: Int, height: Int): Segmentation
}

/** Deterministic [Segmenter] for tests and previews: uniform probability everywhere. */
class ConstantSegmenter(
    private val probability: Float,
    private val width: Int,
    private val height: Int,
) : Segmenter {
    override fun segmentRgb(rgb: ByteArray, width: Int, height: Int): Segmentation {
        require(rgb.size == width * height * 3) { "Expected RGB24 input" }
        return Segmentation(FloatArray(this.width * this.height) { probability }, this.width, this.height)
    }
}
