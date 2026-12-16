package com.knucklescan.scanner

import org.opencv.core.Core
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.Rect
import org.opencv.core.Scalar
import org.opencv.imgproc.Imgproc
import kotlin.math.roundToInt

/**
 * Capture presets. Each type keeps the same detect-and-extract pipeline but
 * changes what happens after it: the default enhancement, an optional fixed
 * frame, and whiteboard color recovery.
 */
enum class DocType {
    DOCUMENT,
    WHITEBOARD,
    BOOK,
    ID_CARD,
    BUSINESS_CARD,
}

/** Enhancement a freshly switched type starts from; null keeps the current mode. */
fun DocType.defaultColorMode(): ColorMode? = when (this) {
    DocType.DOCUMENT -> null
    DocType.WHITEBOARD -> ColorMode.COLOR
    DocType.BOOK -> ColorMode.GRAYSCALE
    DocType.ID_CARD -> ColorMode.COLOR
    DocType.BUSINESS_CARD -> ColorMode.COLOR
}

/**
 * Fixed frame the extracted page is center-cropped to; null means the
 * detected quad stands as-is. ID-1 cards (ISO CR80) and business cards have
 * standard ratios worth enforcing.
 */
fun DocType.targetAspect(): Float? = when (this) {
    DocType.ID_CARD -> 85.6f / 53.98f
    DocType.BUSINESS_CARD -> 3.5f / 2f
    else -> null
}

fun DocType.label(): String = when (this) {
    DocType.DOCUMENT -> "Document"
    DocType.WHITEBOARD -> "Whiteboard"
    DocType.BOOK -> "Book"
    DocType.ID_CARD -> "ID Card"
    DocType.BUSINESS_CARD -> "Biz Card"
}

/**
 * Center-crops to [aspect] (width over height), keeping the largest fitting
 * rectangle. Returns a clone; the input is untouched.
 */
fun cropToAspect(src: Mat, aspect: Float): Mat {
    val current = src.cols().toFloat() / src.rows()
    val w: Int
    val h: Int
    if (current > aspect) {
        h = src.rows()
        w = (h * aspect).roundToInt().coerceAtLeast(1)
    } else {
        w = src.cols()
        h = (w / aspect).roundToInt().coerceAtLeast(1)
    }
    val x = (src.cols() - w) / 2
    val y = (src.rows() - h) / 2
    return Mat(src, Rect(x, y, w, h)).clone()
}

/**
 * Marker colors survive white balance but come out washed; scaling the HSV
 * saturation channel puts the ink back without touching the board itself.
 */
fun boostWhiteboardSaturation(bgr: Mat, factor: Double = 1.3): Mat {
    if (bgr.channels() < 3) return bgr.clone()
    val hsv = Mat()
    Imgproc.cvtColor(bgr, hsv, Imgproc.COLOR_BGR2HSV)
    val channels = ArrayList<Mat>(3)
    Core.split(hsv, channels)
    hsv.release()
    val s = Mat()
    channels[1].convertTo(s, CvType.CV_32F)
    Core.multiply(s, Scalar(factor), s)
    Core.min(s, Scalar(255.0), s)
    s.convertTo(channels[1], CvType.CV_8U)
    s.release()
    Core.merge(channels, hsv)
    releaseAll(channels)
    val out = Mat()
    Imgproc.cvtColor(hsv, out, Imgproc.COLOR_HSV2BGR)
    hsv.release()
    return out
}
