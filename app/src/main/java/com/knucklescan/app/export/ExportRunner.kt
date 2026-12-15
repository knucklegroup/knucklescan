package com.knucklescan.app.export

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.ByteArrayOutputStream
import com.knucklescan.app.data.DocMeta
import com.knucklescan.app.data.LibraryStore
import com.knucklescan.app.data.PageMeta
import com.knucklescan.app.data.PageStore
import com.knucklescan.app.ocr.TessOcr
import com.knucklescan.app.pdf.PdfExporter
import com.knucklescan.app.pdf.PdfLock
import com.knucklescan.app.pdf.PdfPage
import com.knucklescan.scanner.intel.autoTag
import com.knucklescan.scanner.intel.classifyDocument
import com.knucklescan.app.ui.state.ExportFormat
import com.knucklescan.app.ui.state.ExportOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** JPEG quality tier for PDF page width: Best keeps detail, Smaller saves space. */
fun pdfMaxWidth(quality: Int): Int = when {
    quality >= 100 -> Int.MAX_VALUE
    quality >= 90 -> 2400
    quality >= 80 -> 1600
    else -> 1100
}

/** Turns a batch of pages into library documents (PDF or JPEG files). */
class ExportRunner(
    context: Context,
    private val pages: PageStore,
    private val library: LibraryStore,
    private val ocr: TessOcr,
    private val embedder: com.knucklescan.app.ocr.SemanticEmbedder,
    private val semanticIndex: com.knucklescan.app.data.SemanticIndex,
) {
    private val app = context.applicationContext

    suspend fun export(metas: List<PageMeta>, options: ExportOptions): List<DocMeta> {
        require(metas.isNotEmpty()) { "No pages to export" }
        return withContext(Dispatchers.Default) {
            if (options.format == ExportFormat.PDF) {
                val bitmaps = metas.map { meta ->
                    val bytes = withContext(Dispatchers.IO) { pages.loadPageBytes(meta.fileName) }
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                        ?: throw IllegalStateException("Decode failed for ${meta.fileName}")
                }
                exportRendered(bitmaps, options.fileName, options)
            } else {
                metas.mapIndexed { index, meta ->
                    val bytes = withContext(Dispatchers.IO) { pages.loadPageBytes(meta.fileName) }
                    if (meta.png) {
                        withContext(Dispatchers.IO) {
                            library.add("${safeName(options.fileName)}-${index + 1}", "png", "image/png", bytes, 1)
                        }
                    } else {
                        val body = reencodeJpeg(bytes, options.quality)
                        val text = if (options.ocrEnabled) {
                            val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                            if (bitmap == null) {
                                ""
                            } else {
                                try {
                                    ocr.recognize(bitmap).joinToString(" ") { it.text }
                                } finally {
                                    bitmap.recycle()
                                }
                            }
                        } else {
                            ""
                        }
                        val entry = withContext(Dispatchers.IO) {
                            library.add("${safeName(options.fileName)}-${index + 1}", "jpg", "image/jpeg", body, 1, text)
                        }
                        if (text.isNotBlank()) {
                            embedder.embed(text)?.let { semanticIndex.put(entry.id, it) }
                        }
                        entry
                    }
                }
            }
        }
    }

    /**
     * Downscales, OCRs, and assembles rendered bitmaps (batch pages or
     * merge/split output) into one searchable PDF. Consumes the bitmaps.
     */
    suspend fun exportRendered(
        sources: List<Bitmap>,
        fileName: String,
        options: ExportOptions,
    ): List<DocMeta> = withContext(Dispatchers.Default) {
        require(sources.isNotEmpty()) { "No pages to export" }
        val maxWidth = pdfMaxWidth(options.quality)
        val pages = sources.map { source ->
            val bitmap = downscaleToWidth(source, maxWidth)
            if (bitmap !== source) source.recycle()
            val boxes = if (options.ocrEnabled) ocr.recognize(bitmap) else emptyList()
            PdfPage(bitmap, boxes)
        }
        val text = if (options.ocrEnabled) {
            pages.flatMap { it.boxes }.joinToString(" ") { it.text }
        } else {
            ""
        }
        val aspect = pages[0].bitmap.width.toFloat() / pages[0].bitmap.height.toFloat()
        val exported = exportPdfPages(pages, options, fileName)
        if (text.isNotBlank()) {
            classifyDocument(text, aspect).autoTag()?.let { tag ->
                withContext(Dispatchers.IO) {
                    exported.forEach { library.addTags(it.id, listOf(tag)) }
                }
                exported.map { it.copy(tags = it.tags + tag) }
            } ?: exported
        } else {
            exported
        }
    }

    /**
     * Assembles already-rendered bitmaps (batch pages, merge/split output)
     * into one searchable PDF. Recycles the bitmaps. Runs on Default.
     */
    suspend fun exportPdfPages(
        pages: List<PdfPage>,
        options: ExportOptions,
        fileName: String,
    ): List<DocMeta> = withContext(Dispatchers.Default) {
        require(pages.isNotEmpty()) { "No pages to export" }
        val named = options.copy(fileName = fileName.ifBlank { options.fileName })
        try {
            val raw = PdfExporter.export(pages, named.ocrEnabled)
            val pdf = PdfLock.encrypt(raw, named.password)
            val text = pages.flatMap { it.boxes }.joinToString(" ") { it.text }
            val entry = withContext(Dispatchers.IO) {
                library.add(safeName(named.fileName), "pdf", "application/pdf", pdf, pages.size, text)
            }
            if (text.isNotBlank()) {
                embedder.embed(text)?.let { semanticIndex.put(entry.id, it) }
            }
            listOf(entry)
        } finally {
            pages.forEach { it.bitmap.recycle() }
        }
    }

    /** Shrinks a page bitmap to the quality tier width, or returns it as-is. */
    private fun downscaleToWidth(source: Bitmap, maxWidth: Int): Bitmap {
        if (source.width <= maxWidth) return source
        val scale = maxWidth.toFloat() / source.width
        return Bitmap.createScaledBitmap(
            source,
            maxWidth,
            (source.height * scale).toInt().coerceAtLeast(1),
            true,
        )
    }

    /** Re-encodes stored JPEG bytes at the chosen quality. Falls back to input. */
    private fun reencodeJpeg(bytes: ByteArray, quality: Int): ByteArray {
        // Lossless tier: keep the stored scan bytes untouched, no second encode.
        if (quality >= 100) return bytes
        return try {
            val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return bytes
            val out = ByteArrayOutputStream()
            try {
                val ok = bitmap.compress(Bitmap.CompressFormat.JPEG, quality.coerceIn(50, 100), out)
                if (!ok) bytes else out.toByteArray()
            } finally {
                bitmap.recycle()
            }
        } catch (_: Exception) {
            bytes
        }
    }

    private fun safeName(raw: String): String {
        val clean = raw.trim().replace(Regex("[^A-Za-z0-9-_]+"), "_").trim('_')
        return clean.ifEmpty { "scan" }.take(80)
    }
}
