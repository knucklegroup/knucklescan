package com.knucklescan.scanner

import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.within
import org.junit.Test
import org.opencv.core.Core
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.Rect
import org.opencv.core.Scalar
import org.opencv.imgproc.Imgproc

class DocumentTypesTest {

    init {
        nu.pattern.OpenCV.loadLocally()
    }

    private fun solidBgr(w: Int, h: Int, b: Double, g: Double, r: Double): Mat =
        Mat(h, w, CvType.CV_8UC3, Scalar(b, g, r))

    @Test
    fun `wide page crops to tall card aspect`() {
        val src = solidBgr(800, 600, 200.0, 200.0, 200.0)
        val idRatio = 85.6f / 53.98f
        val cropped = cropToAspect(src, idRatio)
        assertThat(cropped.cols().toFloat() / cropped.rows()).isCloseTo(idRatio, within(0.01f))
        // Target is wider than the page: full width kept, height trimmed.
        assertThat(cropped.cols()).isEqualTo(800)
        assertThat(cropped.rows()).isEqualTo(504)
        src.release()
        cropped.release()
    }

    @Test
    fun `tall page crops to wide card aspect`() {
        val src = solidBgr(600, 800, 200.0, 200.0, 200.0)
        val bizRatio = 3.5f / 2f
        val cropped = cropToAspect(src, bizRatio)
        assertThat(cropped.cols().toFloat() / cropped.rows()).isCloseTo(bizRatio, within(0.01f))
        assertThat(cropped.cols()).isEqualTo(600)
        src.release()
        cropped.release()
    }

    @Test
    fun `matching aspect returns same size`() {
        val src = solidBgr(350, 200, 200.0, 200.0, 200.0)
        val cropped = cropToAspect(src, 3.5f / 2f)
        assertThat(cropped.cols()).isEqualTo(350)
        assertThat(cropped.rows()).isEqualTo(200)
        src.release()
        cropped.release()
    }

    @Test
    fun `card types carry their standard ratios`() {
        assertThat(DocType.ID_CARD.targetAspect()).isCloseTo(85.6f / 53.98f, within(1e-4f))
        assertThat(DocType.BUSINESS_CARD.targetAspect()).isCloseTo(1.75f, within(1e-4f))
        assertThat(DocType.DOCUMENT.targetAspect()).isNull()
        assertThat(DocType.WHITEBOARD.targetAspect()).isNull()
        assertThat(DocType.BOOK.targetAspect()).isNull()
    }

    @Test
    fun `whiteboard boost raises marker saturation`() {
        // Washed red marker on white: low saturation before, higher after.
        val src = solidBgr(40, 40, 220.0, 200.0, 230.0)
        val before = meanSaturation(src)
        val boosted = boostWhiteboardSaturation(src)
        assertThat(meanSaturation(boosted)).isGreaterThan(before)
        assertThat(boosted.cols()).isEqualTo(40)
        assertThat(boosted.rows()).isEqualTo(40)
        src.release()
        boosted.release()
    }

    @Test
    fun `spread splits at the dark spine`() {
        val spread = solidBgr(600, 800, 220.0, 220.0, 220.0)
        // Off-center binder shadow.
        Imgproc.rectangle(spread, Rect(314, 0, 12, 800), Scalar(60.0, 60.0, 60.0), -1)
        val (left, right) = splitSpread(spread)
        assertThat(left.cols() + right.cols()).isEqualTo(600)
        assertThat(left.cols()).isCloseTo(320, within(12))
        left.release()
        right.release()
        spread.release()
    }

    @Test
    fun `flat spread without a spine splits dead center`() {
        val spread = solidBgr(600, 800, 220.0, 220.0, 220.0)
        val (left, right) = splitSpread(spread)
        assertThat(left.cols()).isEqualTo(300)
        assertThat(right.cols()).isEqualTo(300)
        left.release()
        right.release()
        spread.release()
    }

    private fun meanSaturation(bgr: Mat): Double {
        val hsv = Mat()
        Imgproc.cvtColor(bgr, hsv, Imgproc.COLOR_BGR2HSV)
        val channels = ArrayList<Mat>(3)
        Core.split(hsv, channels)
        hsv.release()
        val mean = Core.mean(channels[1]).`val`[0]
        channels.forEach { it.release() }
        return mean
    }
}
