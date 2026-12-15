package com.knucklescan.app.pdf

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri

/** Renders existing PDFs back to bitmaps so merge/split stay fully on-device. */
object PdfTools {
    /** Opens the PDF at [uri]; null when it cannot be read. */
    fun openPageCount(context: Context, uri: Uri): Int? {
        return try {
            context.contentResolver.openFileDescriptor(uri, "r")?.use { fd ->
                PdfRenderer(fd).use { renderer -> renderer.pageCount }
            }
        } catch (_: Exception) {
            null
        }
    }

    /** Renders every page capped at [maxWidth], white-backed for clean OCR. */
    fun renderAll(context: Context, uri: Uri, maxWidth: Int = 1600): List<Bitmap> {
        val out = mutableListOf<Bitmap>()
        try {
            context.contentResolver.openFileDescriptor(uri, "r")?.use { fd ->
                PdfRenderer(fd).use { renderer ->
                    for (i in 0 until renderer.pageCount) {
                        renderer.openPage(i).use { page ->
                            val scale = maxWidth.toFloat() / page.width
                            val w = maxWidth
                            val h = (page.height * scale).toInt().coerceAtLeast(1)
                            val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                            bitmap.eraseColor(Color.WHITE)
                            page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            out.add(bitmap)
                        }
                    }
                }
            }
        } catch (_: Exception) {
            out.forEach { it.recycle() }
            return emptyList()
        }
        return out
    }
}

/**
 * Parses "1-3,5" style page ranges (1-based) into zero-based indices.
 * Returns null when the spec is empty, malformed, or out of range.
 */
fun parsePageRanges(spec: String, pageCount: Int): List<Int>? {
    if (pageCount <= 0) return null
    val picked = linkedSetOf<Int>()
    val parts = spec.split(",", ";").map { it.trim() }.filter { it.isNotEmpty() }
    if (parts.isEmpty()) return null
    for (part in parts) {
        if ("-" in part) {
            val bounds = part.split("-").map { it.trim() }
            if (bounds.size != 2) return null
            val first = bounds[0].toIntOrNull() ?: return null
            val last = bounds[1].toIntOrNull() ?: return null
            if (first < 1 || last > pageCount || last < first) return null
            for (p in first..last) picked.add(p - 1)
        } else {
            val p = part.toIntOrNull() ?: return null
            if (p < 1 || p > pageCount) return null
            picked.add(p - 1)
        }
    }
    return picked.toList().ifEmpty { null }
}
