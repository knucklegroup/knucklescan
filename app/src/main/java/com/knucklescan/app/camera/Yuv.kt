package com.knucklescan.app.camera

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageFormat
import android.graphics.Matrix
import android.graphics.Rect
import android.graphics.YuvImage
import androidx.camera.core.ImageProxy
import java.io.ByteArrayOutputStream

/**
 * Converts an analysis (YUV_420_888) or still-capture (JPEG) frame to an
 * upright bitmap. JPEG buffers carry their own EXIF orientation, which is
 * authoritative for those bytes; YUV frames use the frame rotation.
 */
fun ImageProxy.toRgbBitmap(): Bitmap {
    val infoRotation = imageInfo.rotationDegrees
    val raw: Bitmap
    var appliedRotation = 0
    when (format) {
        ImageFormat.YUV_420_888 -> {
            val nv21 = yuv420ToNv21(this)
            val out = ByteArrayOutputStream()
            YuvImage(nv21, ImageFormat.NV21, width, height, null)
                .compressToJpeg(Rect(0, 0, width, height), 95, out)
            raw = BitmapFactory.decodeByteArray(out.toByteArray(), 0, out.size())
                ?: throw IllegalStateException("YUV decode failed")
            appliedRotation = infoRotation
        }
        ImageFormat.JPEG -> {
            val buffer = planes[0].buffer
            val bytes = ByteArray(buffer.remaining())
            buffer.get(bytes)
            raw = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                ?: throw IllegalStateException("JPEG decode failed")
            appliedRotation = exifRotationDegrees(bytes)
            android.util.Log.i(
                "CameraFrames",
                "jpeg buffer=${width}x${height} infoRotation=$infoRotation exifRotation=$appliedRotation",
            )
        }
        else -> throw IllegalStateException("Unexpected format $format")
    }
    if (appliedRotation == 0) return raw
    val matrix = Matrix().apply { postRotate(appliedRotation.toFloat()) }
    val upright = Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, matrix, true)
    raw.recycle()
    return upright
}

private fun exifRotationDegrees(jpeg: ByteArray): Int {
    return try {
        val exif = androidx.exifinterface.media.ExifInterface(java.io.ByteArrayInputStream(jpeg))
        when (exif.getAttributeInt(
            androidx.exifinterface.media.ExifInterface.TAG_ORIENTATION,
            androidx.exifinterface.media.ExifInterface.ORIENTATION_NORMAL,
        )) {
            androidx.exifinterface.media.ExifInterface.ORIENTATION_ROTATE_90 -> 90
            androidx.exifinterface.media.ExifInterface.ORIENTATION_ROTATE_180 -> 180
            androidx.exifinterface.media.ExifInterface.ORIENTATION_ROTATE_270 -> 270
            else -> 0
        }
    } catch (_: Exception) {
        0
    }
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
