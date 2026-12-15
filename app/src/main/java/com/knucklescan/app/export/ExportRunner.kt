package com.knucklescan.app.export

import android.content.Context
import android.graphics.BitmapFactory
import com.knucklescan.app.data.DocMeta
import com.knucklescan.app.data.LibraryStore
import com.knucklescan.app.data.PageMeta
import com.knucklescan.app.data.PageStore
import com.knucklescan.app.ocr.TessOcr
import com.knucklescan.app.pdf.PdfExporter
import com.knucklescan.app.pdf.PdfPage
import com.knucklescan.app.ui.state.ExportFormat
import com.knucklescan.app.ui.state.ExportOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Turns a batch of pages into library documents (PDF or JPEG files). */
class ExportRunner(
    context: Context,
    private val pages: PageStore,
    private val library: LibraryStore,
    private val ocr: TessOcr,
) {
    private val app = context.applicationContext

    suspend fun export(metas: List<PageMeta>, options: ExportOptions): List<DocMeta> {
        require(metas.isNotEmpty()) { "No pages to export" }
        return withContext(Dispatchers.Default) {
            if (options.format == ExportFormat.PDF) {
                val pdfPages = metas.map { meta ->
                    val bytes = withContext(Dispatchers.IO) { pages.loadPageBytes(meta.fileName) }
                    val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                        ?: throw IllegalStateException("Decode failed for ${meta.fileName}")
                    val boxes = if (options.ocrEnabled) ocr.recognize(bitmap) else emptyList()
                    PdfPage(bitmap, boxes)
                }
                try {
                    val pdf = PdfExporter.export(pdfPages, options.ocrEnabled)
                    val entry = withContext(Dispatchers.IO) {
                        library.add(safeName(options.fileName), "pdf", "application/pdf", pdf, metas.size)
                    }
                    listOf(entry)
                } finally {
                    pdfPages.forEach { it.bitmap.recycle() }
                }
            } else {
                metas.mapIndexed { index, meta ->
                    val bytes = withContext(Dispatchers.IO) { pages.loadPageBytes(meta.fileName) }
                    val ext = if (meta.png) "png" else "jpg"
                    val mime = if (meta.png) "image/png" else "image/jpeg"
                    withContext(Dispatchers.IO) {
                        library.add("${safeName(options.fileName)}-${index + 1}", ext, mime, bytes, 1)
                    }
                }
            }
        }
    }

    private fun safeName(raw: String): String {
        val clean = raw.trim().replace(Regex("[^A-Za-z0-9-_]+"), "_").trim('_')
        return clean.ifEmpty { "scan" }.take(80)
    }
}
