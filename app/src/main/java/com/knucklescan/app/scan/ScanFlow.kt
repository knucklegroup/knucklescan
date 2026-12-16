package com.knucklescan.app.scan

import android.content.Context
import android.graphics.Bitmap
import com.knucklescan.app.data.PageMeta
import com.knucklescan.app.data.PageStore
import com.knucklescan.app.data.SettingsStore
import com.knucklescan.app.data.denormalized
import com.knucklescan.app.data.normalized
import com.knucklescan.scanner.ColorMode
import com.knucklescan.scanner.DocType
import com.knucklescan.scanner.ImageSize
import com.knucklescan.scanner.Mode
import com.knucklescan.scanner.boostWhiteboardSaturation
import com.knucklescan.scanner.cropToAspect
import com.knucklescan.scanner.splitSpread
import com.knucklescan.scanner.targetAspect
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

    /**
     * Full processing for one shutter press. Returns persisted metadata —
     * one entry, or two when a book spread is split down the spine.
     */
    suspend fun processCapture(
        source: Bitmap,
        prefer: ColorMode?,
        id: Long,
        docType: DocType = DocType.DOCUMENT,
        spread: Boolean = false,
    ): List<PageMeta> =
        withContext(Dispatchers.Default) {
            val rgba = Mat()
            Utils.bitmapToMat(source, rgba)
            val bgr = Mat()
            Imgproc.cvtColor(rgba, bgr, Imgproc.COLOR_RGBA2BGR)
            rgba.release()
            try {
                val segmentation = segmenter.runSegmentation(source)?.segmentation
                val rawQuad = segmentation?.let { seg ->
                    // detectDocumentQuad returns mask-space corners: scale to source pixels.
                    detectDocumentQuad(seg, ImageSize(source.width, source.height), Mode.CAPTURE)
                        ?.scaledTo(
                            seg.width.toDouble(), seg.height.toDouble(),
                            source.width.toDouble(), source.height.toDouble(),
                        )
                }
                // Hallucinated slivers are worse than no crop: fall back to full frame.
                val quadPx = rawQuad?.takeIf {
                    quadAreaPx(it) >= MIN_QUAD_AREA_RATIO * source.width * source.height
                }
                if (rawQuad != null && quadPx == null) {
                    android.util.Log.i("ScanFlow", "quad rejected as too small: $rawQuad")
                }
                android.util.Log.i("ScanFlow", "quad=$quadPx source=${source.width}x${source.height}")
                val auto = if (quadPx != null && segmentation != null) {
                    autoColorMode(bgr, segmentation, quadPx)
                } else {
                    ColorMode.COLOR
                }
                val color = prefer ?: auto
                val extracted = if (quadPx != null) {
                    extractDocument(bgr, quadPx, 0, color, auto, maxPixels(color), null)
                } else {
                    rotate(resizeForMaxPixels(bgr, maxPixels(color).toDouble()), 0)
                }
                val enhanced = applyDocType(extracted, docType)
                // A spread becomes two halves; each half keeps the whole-spread
                // quad so deskew, filter, rotate, and adjust re-extract the
                // same perspective-corrected spread before re-splitting.
                val halves = if (spread) {
                    val (left, right) = splitSpread(enhanced)
                    enhanced.release()
                    val spreadNorm = quadPx
                        ?.scaledTo(source.width.toDouble(), source.height.toDouble(), 1.0, 1.0)
                        ?.normalized()
                    listOf(Triple(left, spreadNorm, 0), Triple(right, spreadNorm, 1))
                } else {
                    listOf(Triple(
                        enhanced,
                        quadPx
                            ?.scaledTo(source.width.toDouble(), source.height.toDouble(), 1.0, 1.0)
                            ?.normalized(),
                        null,
                    ))
                }
                val colorName = color.name
                val autoName = auto.name
                val isPng = color == ColorMode.BLACK_AND_WHITE
                withContext(Dispatchers.IO) {
                    halves.mapIndexed { index, (mat, normalized, half) ->
                        val encoded = try {
                            if (isPng) encodePng(mat) else encodeJpeg(mat, 100)
                        } finally {
                            mat.release()
                        }
                        val fileName = pages.savePage(id + index, encoded, isPng)
                        val sourceJpeg = encodeJpeg(bgr, 90)
                        val sourceName = pages.saveSource(id + index, sourceJpeg)
                        PageMeta(
                            id + index, fileName, sourceName, colorName, autoName, 0,
                            normalized, isPng, docType = docType.name, spreadHalf = half,
                        )
                    }
                }
            } catch (e: Exception) {
                android.util.Log.e("ScanFlow", "processCapture failed", e)
                throw e
            } finally {
                bgr.release()
            }
        }

    /**
     * Re-extracts a page: new quad after a crop adjust, new mode after a
     * filter change, or new rotation after a rotate. The file extension
     * follows the mode, so color/B&W switches never leave stale bytes.
     */
    suspend fun reprocess(meta: PageMeta, quad: Quad): PageMeta =
        withContext(Dispatchers.Default) {
            val bytes = withContext(Dispatchers.IO) { pages.loadSourceBytes(meta.sourceName) }
            val src = decodeJpegOrPng(bytes)
            try {
                val quadPx = quad.denormalized(src.width(), src.height())
                val color = ColorMode.valueOf(meta.colorMode)
                val auto = ColorMode.valueOf(meta.autoMode)
                val extracted = extractDocument(
                    src, quadPx, meta.rotation, color, auto, maxPixels(color), null,
                    applyDeskew = meta.deskew,
                )
                val page = applyDocType(extracted, docTypeOf(meta))
                // Spread halves re-split from the re-extracted whole so a
                // deskew, filter, or rotate toggle never restores full frame.
                val half = meta.spreadHalf
                val final = if (half == 0 || half == 1) {
                    val (left, right) = splitSpread(page)
                    page.release()
                    if (half == 0) {
                        right.release()
                        left
                    } else {
                        left.release()
                        right
                    }
                } else {
                    page
                }
                val encoded = try {
                    if (color == ColorMode.BLACK_AND_WHITE) encodePng(final) else encodeJpeg(final, 100)
                } finally {
                    final.release()
                }
                val isPng = color == ColorMode.BLACK_AND_WHITE
                val fileName = "page-${meta.id}." + if (isPng) "png" else "jpg"
                withContext(Dispatchers.IO) {
                    if (fileName != meta.fileName) {
                        pages.savePageBytes(fileName, encoded)
                        pages.deleteFile(meta.fileName)
                    } else {
                        pages.overwritePage(meta.fileName, encoded)
                    }
                }
                meta.copy(fileName = fileName, png = isPng, quad = quad.normalized())
            } finally {
                src.release()
            }
        }

    /**
     * Per-type finish after extraction: marker recovery for whiteboards and
     * the fixed card frame for ID and business cards. Each step replaces the
     * mat it consumes, so callers release only the result.
     */
    private fun applyDocType(extracted: Mat, docType: DocType): Mat {
        var page = extracted
        if (docType == DocType.WHITEBOARD && page.channels() >= 3) {
            val boosted = boostWhiteboardSaturation(page)
            page.release()
            page = boosted
        }
        docType.targetAspect()?.let { aspect ->
            val cropped = cropToAspect(page, aspect)
            page.release()
            page = cropped
        }
        return page
    }

    private fun docTypeOf(meta: PageMeta): DocType = try {
        DocType.valueOf(meta.docType)
    } catch (_: IllegalArgumentException) {
        DocType.DOCUMENT
    }

    private fun maxPixels(color: ColorMode): Long = when (color) {
        ColorMode.BLACK_AND_WHITE -> 8_000_000L
        else -> 3_000_000L
    }

    companion object {
        /** Quads below this frame share are treated as hallucinations. */
        private const val MIN_QUAD_AREA_RATIO = 0.05

        /** Shoelace polygon area of the quad in pixel space. */
        private fun quadAreaPx(quad: Quad): Double {
            val c = listOf(quad.topLeft, quad.topRight, quad.bottomRight, quad.bottomLeft)
            var sum = 0.0
            for (i in c.indices) {
                val p = c[i]
                val q = c[(i + 1) % c.size]
                sum += p.x * q.y - q.x * p.y
            }
            return kotlin.math.abs(sum) / 2.0
        }
    }
}
