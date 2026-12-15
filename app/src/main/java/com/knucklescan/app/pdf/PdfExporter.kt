package com.knucklescan.app.pdf

import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.pdf.PdfDocument
import com.knucklescan.scanner.OcrTextBox
import java.io.ByteArrayOutputStream

/** One rendered page plus its OCR boxes in bitmap pixels. */
data class PdfPage(val bitmap: Bitmap, val boxes: List<OcrTextBox> = emptyList())

/**
 * Searchable PDF export with android.graphics.pdf.PdfDocument.
 * Each page is 595pt wide (A4 width); the bitmap fills the page and the OCR
 * words are drawn invisibly-small-but-selectable at their measured boxes.
 */
object PdfExporter {
    private const val PAGE_WIDTH_PT = 595

    fun export(pages: List<PdfPage>, drawText: Boolean): ByteArray {
        require(pages.isNotEmpty()) { "No pages to export" }
        val document = PdfDocument()
        try {
            pages.forEachIndexed { index, page ->
                val scale = PAGE_WIDTH_PT.toFloat() / page.bitmap.width
                val heightPt = (page.bitmap.height * scale).toInt().coerceAtLeast(1)
                val info = PdfDocument.PageInfo.Builder(PAGE_WIDTH_PT, heightPt, index + 1).create()
                val pdfPage = document.startPage(info)
                try {
                    val canvas = pdfPage.canvas
                    // Draw the full-resolution bitmap into the page rect. The
                    // viewer scales it to fit, so no pixels are thrown away.
                    canvas.drawBitmap(
                        page.bitmap,
                        null,
                        RectF(0f, 0f, PAGE_WIDTH_PT.toFloat(), heightPt.toFloat()),
                        null,
                    )
                    if (drawText) {
                        val paint = Paint().apply { setARGB(255, 0, 0, 0) }
                        page.boxes.forEach { box ->
                            val textSize = (box.box.height * scale * 0.85f).coerceAtLeast(6f)
                            paint.textSize = textSize
                            canvas.drawText(
                                box.text,
                                box.box.left * scale,
                                box.box.bottom * scale - 1f,
                                paint,
                            )
                        }
                    }
                } finally {
                    document.finishPage(pdfPage)
                }
            }
            val out = ByteArrayOutputStream()
            document.writeTo(out)
            return out.toByteArray()
        } finally {
            document.close()
        }
    }
}
