package com.knucklescan.app.camera

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageFormat
import android.graphics.Matrix
import android.graphics.Rect
import android.graphics.YuvImage
import androidx.camera.core.ImageProxy
import java.io.ByteArrayOutputStream

/** Converts an analysis (YUV_420_888) or still-capture (JPEG) frame to an upright bitmap. */
fun ImageProxy.toRgbBitmap(): Bitmap {
    val raw = when (format) {
        ImageFormat.YUV_420_888 -> {
            val nv21 = yuv420ToNv21(this)
            val out = ByteArrayOutputStream()
            YuvImage(nv21, ImageFormat.NV21, width, height, null)
                .compressToJpeg(Rect(0, 0, width, height), 95, out)
            BitmapFactory.decodeByteArray(out.toByteArray(), 0, out.size())
                ?: throw IllegalStateException("YUV decode failed")
        }
        ImageFormat.JPEG -> {
            val buffer = planes[0].buffer
            val bytes = ByteArray(buffer.remaining())
            buffer.get(bytes)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                ?: throw IllegalStateException("JPEG decode failed")
        }
        else -> throw IllegalStateException("Unexpected format $format")
    }
    val rotation = imageInfo.rotationDegrees
    if (rotation == 0) return raw
    val matrix = Matrix().apply { postRotate(rotation.toFloat()) }
    val upright = Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, matrix, true)
    raw.recycle()
    return upright
}

private fun yuv420ToNv21(image: ImageProxy): ByteArray {
    val width = image.width
    val height = image.height
    val ySize = width * height
    val uvSize = width * height / 4
    val nv21 = ByteArray(ySize + uvSize * 2)
    val yBuffer = image.planes[0].buffer
    val uBuffer = image.planes[1].buffer
    val vBuffer = image.planes[2].buffer
    val yRowStride = image.planes[0].rowStride
    val uvRowStride = image.planes[1].rowStride
    val uvPixelStride = image.planes[1].pixelStride

    var pos = 0
    if (yRowStride == width) {
        yBuffer.get(nv21, 0, ySize)
        pos = ySize
    } else {
        val row = ByteArray(width)
        val tmp = ByteArray(yRowStride)
        for (r in 0 until height) {
            yBuffer.get(tmp)
            tmp.copyInto(row, 0, 0, width)
            row.copyInto(nv21, pos)
            pos += width
        }
    }
    // Interleave V then U.
    var uvPos = pos
    for (r in 0 until height / 2) {
        for (c in 0 until width / 2) {
            val vuIndex = r * uvRowStride + c * uvPixelStride
            nv21[uvPos++] = vBuffer.get(vuIndex)
            nv21[uvPos++] = uBuffer.get(vuIndex)
        }
    }
    return nv21
}
