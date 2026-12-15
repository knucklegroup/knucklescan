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
package com.knucklescan.app.scan

import android.content.Context
import android.graphics.Bitmap
import android.os.SystemClock
import android.util.Log
import com.knucklescan.scanner.segmentation.SEGMENTATION_MODEL_FILE
import com.knucklescan.scanner.segmentation.SEGMENTATION_NORMALIZE_MEAN
import com.knucklescan.scanner.segmentation.SEGMENTATION_NORMALIZE_STD
import com.knucklescan.scanner.segmentation.Segmentation
import com.knucklescan.scanner.segmentation.SegmentationResult
import com.knucklescan.scanner.segmentation.clampProbmap
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.tensorflow.lite.DataType
import org.tensorflow.lite.Interpreter
import org.tensorflow.lite.support.common.FileUtil
import org.tensorflow.lite.support.common.ops.NormalizeOp
import org.tensorflow.lite.support.image.ImageProcessor
import org.tensorflow.lite.support.image.TensorImage
import org.tensorflow.lite.support.image.ops.ResizeOp
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * On-device document segmentation with the FairScan segmentation model.
 *
 * Flow (unchanged from FairScan's `ImageSegmentationService`): load
 * [SEGMENTATION_MODEL_FILE] with LiteRT, bilinear-resize each frame to the
 * model input, normalize with ([SEGMENTATION_NORMALIZE_MEAN],
 * [SEGMENTATION_NORMALIZE_STD]), run inference, clamp outputs to 0..1, and
 * wrap them in a [Segmentation] that feeds `detectDocumentQuad`.
 */
class SegmentationService(private val context: Context) {

    companion object {
        private const val TAG = "Segmentation"
    }

    private var interpreter: Interpreter? = null
    private val inferenceLock = Mutex()

    fun initialize() {
        interpreter = try {
            val model = FileUtil.loadMappedFile(context, SEGMENTATION_MODEL_FILE)
            val created = Interpreter(model, Interpreter.Options().apply { numThreads = 2 })
            Log.i(TAG, "Loaded segmentation model input=${created.getInputTensor(0).shape().toList()} output=${created.getOutputTensor(0).shape().toList()}")
            created
        } catch (e: Error) {
            Log.e(TAG, "Failed to load segmentation model", e)
            throw IllegalStateException("Failed to load segmentation model", e)
        }
    }

    suspend fun runSegmentation(bitmap: Bitmap): SegmentationResult? {
        val current = interpreter ?: return null
        return inferenceLock.withLock {
            val startTime = SystemClock.uptimeMillis()
            val (_, h, w, _) = current.getOutputTensor(0).shape()
            val imageProcessor = ImageProcessor.Builder()
                .add(ResizeOp(h, w, ResizeOp.ResizeMethod.BILINEAR))
                .add(NormalizeOp(SEGMENTATION_NORMALIZE_MEAN, SEGMENTATION_NORMALIZE_STD))
                .build()
            val tensorImage = TensorImage(DataType.FLOAT32)
            tensorImage.load(bitmap)
            val processed = imageProcessor.process(tensorImage)
            val outputBuffer = ByteBuffer.allocateDirect(4 * h * w).order(ByteOrder.nativeOrder())
            current.run(processed.tensorBuffer.buffer, outputBuffer)
            outputBuffer.rewind()
            val probmap = FloatArray(w * h)
            outputBuffer.asFloatBuffer()[probmap]
            SegmentationResult(
                Segmentation(clampProbmap(probmap), w, h),
                SystemClock.uptimeMillis() - startTime,
            )
        }
    }
}
