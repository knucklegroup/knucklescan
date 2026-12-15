package com.knucklescan.scanner

import kotlin.math.PI
import kotlin.math.abs
import org.opencv.core.Core
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.Point
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc

/**
 * Text-line deskew after the sbrunner/deskew approach (MIT): Canny edges,
 * a standard Hough transform, fold line-normal angles into a +/-45 degree
 * window, and let the most frequent angle win. Fully on-device.
 *
 * Conservative by design: weak or contradictory evidence returns null and
 * the page is left untouched, so text-free photos never get misrotated.
 */
object SkewCorrection {
    private const val NUM_PEAKS = 20
    private const val DETECT_MAX_DIM = 1000.0
    private const val MIN_STRAIGHT_DEG = 0.3

    /**
     * Estimates the rotation (counter-clockwise degrees, matching
     * Imgproc.getRotationMatrix2D) that would level the page's text lines,
     * or null when no dominant text direction is found.
     *
     * @param minAngleDeg only angles at or above this win; null disables.
     * @param maxAngleDeg only angles at or below this win; null disables.
     */
    fun determineSkew(page: Mat, minAngleDeg: Double? = null, maxAngleDeg: Double? = null): Double? {
        if (page.empty()) return null
        val gray = toGrayU8(page) ?: return null
        try {
            val scale = DETECT_MAX_DIM / maxOf(gray.cols(), gray.rows()).toDouble()
            val small = Mat()
            val blurred = Mat()
            try {
                if (scale < 1.0) {
                    Imgproc.resize(gray, small, Size(), scale, scale, Imgproc.INTER_AREA)
                } else {
                    gray.copyTo(small)
                }
                // Detection-only contrast normalization: color enhancement keeps a
                // soft tonal range whose gentle gradients fall below fixed
                // Canny thresholds, while grey/B&W pages arrive pre-flattened.
                // Equalizing here leaves the corrected full-res page untouched.
                val equalized = Mat()
                Imgproc.equalizeHist(small, equalized)
                Imgproc.GaussianBlur(equalized, blurred, Size(0.0, 0.0), 3.0)
                equalized.release()
                val edges = Mat()
                try {
                    Imgproc.Canny(blurred, edges, 50.0, 150.0)
                    val lines = Mat()
                    try {
                        val threshold = maxOf(40, (small.cols() * 0.12).toInt())
                        Imgproc.HoughLines(edges, lines, 1.0, PI / 180.0, threshold)
                        if (lines.rows() < 6) return null
                        val votes = HashMap<Double, Int>()
                        val order = ArrayList<Double>()
                        val count = minOf(NUM_PEAKS, lines.rows())
                        for (i in 0 until count) {
                            val theta = lines.get(i, 0)[1]
                            val folded = Math.toDegrees(foldPiHalf(theta))
                            if (minAngleDeg != null && folded < minAngleDeg) continue
                            if (maxAngleDeg != null && folded > maxAngleDeg) continue
                            if (!votes.containsKey(folded)) order.add(folded)
                            votes[folded] = (votes[folded] ?: 0) + 1
                        }
                        if (votes.isEmpty()) return null
                        var best = order.first()
                        for (candidate in order) {
                            if ((votes[candidate] ?: 0) > (votes[best] ?: 0)) best = candidate
                        }
                        if ((votes[best] ?: 0) < 4) return null
                        return best
                    } finally {
                        lines.release()
                    }
                } finally {
                    edges.release()
                }
            } finally {
                small.release()
                blurred.release()
            }
        } finally {
            gray.release()
        }
    }

    /**
     * Returns a new Mat with the page rotated level. Returns an untouched
     * copy when no confident skew is found, the skew is negligible, or it
     * exceeds [maxAngleDeg] (large tilts are the user's explicit rotations
     * or full-page orientation, never auto-deskew's job).
     */
    fun correctSkew(page: Mat, maxAngleDeg: Double = 10.0): Mat {
        val out = Mat()
        val angle = try {
            determineSkew(page, -maxAngleDeg, maxAngleDeg)
        } catch (_: Exception) {
            null
        }
        if (angle == null || abs(angle) < MIN_STRAIGHT_DEG) {
            page.copyTo(out)
            return out
        }
        val center = Point(page.cols() / 2.0, page.rows() / 2.0)
        val rot = Imgproc.getRotationMatrix2D(center, angle, 1.0)
        try {
            Imgproc.warpAffine(
                page,
                out,
                rot,
                Size(page.cols().toDouble(), page.rows().toDouble()),
                Imgproc.INTER_LINEAR,
                Core.BORDER_REPLICATE,
            )
        } finally {
            rot.release()
        }
        return out
    }

    /** Folds a Hough normal angle (radians, 0..pi) into [-pi/4, pi/4). */
    internal fun foldPiHalf(theta: Double): Double {
        val half = PI / 2.0
        val quarter = PI / 4.0
        return (((theta + quarter) % half) + half) % half - quarter
    }

    private fun toGrayU8(page: Mat): Mat? {
        val gray = Mat()
        if (page.channels() == 4) {
            Imgproc.cvtColor(page, gray, Imgproc.COLOR_BGRA2GRAY)
        } else if (page.channels() > 1) {
            Imgproc.cvtColor(page, gray, Imgproc.COLOR_BGR2GRAY)
        } else {
            page.copyTo(gray)
        }
        if (gray.depth() == CvType.CV_8U) return gray
        val u8 = Mat()
        Core.normalize(gray, u8, 0.0, 255.0, Core.NORM_MINMAX, CvType.CV_8U)
        gray.release()
        if (u8.empty()) {
            u8.release()
            return null
        }
        return u8
    }
}
