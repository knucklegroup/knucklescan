package com.knucklescan.app.scan

import android.content.Context
import android.graphics.Bitmap
import com.knucklescan.app.data.PageMeta
import com.knucklescan.app.data.PageStore
import com.knucklescan.app.data.SettingsStore
import com.knucklescan.app.data.denormalized
import com.knucklescan.app.data.normalized
import com.knucklescan.scanner.ColorMode
import com.knucklescan.scanner.ImageSize
import com.knucklescan.scanner.Mode
import com.knucklescan.scanner.Quad
import com.knucklescan.scanner.autoColorMode
import com.knucklescan.scanner.decodeJpegOrPng
import com.knucklescan.scanner.detectDocumentQuad
import com.knucklescan.scanner.encodeJpeg
import com.knucklescan.scanner.encodePng
import com.knucklescan.scanner.extractDocument
import com.knucklescan.scanner.resizeForMaxPixels
import com.knucklescan.scanner.rotate
import com.knucklescan.scanner.scaledTo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.opencv.android.Utils
import org.opencv.core.Mat
import org.opencv.imgproc.Imgproc

/**
 * Capture pipeline: segment, detect, extract, enhance, persist.
 * Replaces the earlier throwaway bitmap helper with a file-backed flow.
 */
class ScanFlow(
    context: Context,
    private val segmenter: SegmentationService,
    private val pages: PageStore,
    private val settings: SettingsStore,
) {
    private val app = context.applicationContext

    /** Full processing for one shutter press. Returns persisted metadata. */
    suspend fun processCapture(source: Bitmap, prefer: ColorMode?, id: Long): PageMeta =
        withContext(Dispatchers.Default) {
            val rgba = Mat()
            Utils.bitmapToMat(source, rgba)
            val bgr = Mat()
            Imgproc.cvtColor(rgba, bgr, Imgproc.COLOR_RGBA2BGR)
            rgba.release()
            try {
                val segmentation = segmenter.runSegmentation(source)?.segmentation
                val quadPx = segmentation?.let { seg ->
                    // detectDocumentQuad returns mask-space corners: scale to source pixels.
                    detectDocumentQuad(seg, ImageSize(source.width, source.height), Mode.CAPTURE)
                        ?.scaledTo(
                            seg.width.toDouble(), seg.height.toDouble(),
                            source.width.toDouble(), source.height.toDouble(),
                        )
                }
                android.util.Log.i("ScanFlow", "quad=$quadPx source=${source.width}x${source.height}")
                val auto = if (quadPx != null && segmentation != null) {
                    autoColorMode(bgr, segmentation, quadPx)
                } else {
                    ColorMode.COLOR
                }
                val color = prefer ?: auto
                val page = if (quadPx != null) {
                    extractDocument(bgr, quadPx, 0, color, auto, maxPixels(color), null)
                } else {
                    rotate(resizeForMaxPixels(bgr, maxPixels(color).toDouble()), 0)
                }
                val encoded = try {
                    if (color == ColorMode.BLACK_AND_WHITE) encodePng(page) else encodeJpeg(page, settings.jpegQuality)
                } finally {
                    page.release()
                }
                val sourceJpeg = encodeJpeg(bgr, 90)
                val colorName = color.name
                val autoName = auto.name
                val normalized = quadPx
                    ?.scaledTo(source.width.toDouble(), source.height.toDouble(), 1.0, 1.0)
                    ?.normalized()
                withContext(Dispatchers.IO) {
                    val isPng = color == ColorMode.BLACK_AND_WHITE
                    val fileName = pages.savePage(id, encoded, isPng)
                    val sourceName = pages.saveSource(id, sourceJpeg)
                    PageMeta(id, fileName, sourceName, colorName, autoName, 0, normalized, isPng)
                }
            } catch (e: Exception) {
                android.util.Log.e("ScanFlow", "processCapture failed", e)
                throw e
            } finally {
                bgr.release()
            }
        }

    /** Re-extracts a page after the user adjusts the quad. */
    suspend fun reprocess(meta: PageMeta, quad: Quad): PageMeta =
        withContext(Dispatchers.Default) {
            val bytes = withContext(Dispatchers.IO) { pages.loadSourceBytes(meta.sourceName) }
            val src = decodeJpegOrPng(bytes)
            try {
                val quadPx = quad.denormalized(src.width(), src.height())
                val color = ColorMode.valueOf(meta.colorMode)
                val auto = ColorMode.valueOf(meta.autoMode)
                val page = extractDocument(src, quadPx, meta.rotation, color, auto, maxPixels(color), null)
                val encoded = try {
                    if (color == ColorMode.BLACK_AND_WHITE) encodePng(page) else encodeJpeg(page, settings.jpegQuality)
                } finally {
                    page.release()
                }
                withContext(Dispatchers.IO) { pages.overwritePage(meta.fileName, encoded) }
                meta.copy(quad = quad.normalized())
            } finally {
                src.release()
            }
        }

    private fun maxPixels(color: ColorMode): Long = when (color) {
        ColorMode.BLACK_AND_WHITE -> 8_000_000L
        else -> 3_000_000L
    }
}
