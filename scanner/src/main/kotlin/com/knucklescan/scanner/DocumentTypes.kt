package com.knucklescan.scanner

import org.opencv.core.Core
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.Rect
import org.opencv.core.Scalar
import org.opencv.core.Size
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
/**
 * Splits a two-page spread down the binder. The spine is the darkest
 * vertical band near the middle; when nothing stands out it falls back to
 * the exact center. Returns left and right clones.
 */
fun splitSpread(page: Mat): Pair<Mat, Mat> {
    val spine = findSpineX(page)
    val left = Mat(page, Rect(0, 0, spine, page.rows())).clone()
    val right = Mat(page, Rect(spine, 0, page.cols() - spine, page.rows())).clone()
    return left to right
}

private fun findSpineX(page: Mat): Int {
    val probeWidth = 200
    val scale = probeWidth.toDouble() / page.cols()
    val small = Mat()
    Imgproc.resize(page, small, Size(probeWidth.toDouble(), page.rows() * scale))
    val gray = Mat()
    if (small.channels() > 1) Imgproc.cvtColor(small, gray, Imgproc.COLOR_BGR2GRAY)
    else small.copyTo(gray)
    small.release()
    val blurred = Mat()
    Imgproc.GaussianBlur(gray, blurred, Size(5.0, 25.0), 0.0)
    gray.release()
    val means = DoubleArray(probeWidth) { x ->
        Core.mean(blurred.col(x)).`val`[0]
    }
    blurred.release()
    val median = means.sorted()[means.size / 2]
    val lo = (probeWidth * 0.35).toInt()
    val hi = (probeWidth * 0.65).toInt()
    var best = probeWidth / 2
    var bestMean = Double.MAX_VALUE
    for (x in lo..hi) {
        if (means[x] < bestMean) {
            bestMean = means[x]
            best = x
        }
    }
    // No convincing valley: split dead center instead of a false edge.
    if (bestMean > median * 0.9) return page.cols() / 2
    return ((best + 0.5) / probeWidth * page.cols()).roundToInt()
        .coerceIn(1, page.cols() - 1)
}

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
