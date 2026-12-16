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
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/** JPEG quality tier for PDF page width: Best keeps detail, Smaller saves space. */
fun pdfMaxWidth(quality: Int): Int = when {
    quality >= 100 -> Int.MAX_VALUE
    quality >= 90 -> 2400
    quality >= 80 -> 1600
    else -> 1100
}

/** Narrower page-width tiers tried in order when shrinking to a target size. */
private val SHRINK_WIDTHS = listOf(2400, 1600, 1100, 800)

/** JPEG qualities tried in order when shrinking to a target size. */
private val SHRINK_QUALITIES = listOf(90, 80, 70, 60, 50)

/** Scales OCR boxes with their bitmap so the text layer stays aligned. Pure for tests. */
fun scaleBoxes(boxes: List<com.knucklescan.scanner.OcrTextBox>, factor: Float): List<com.knucklescan.scanner.OcrTextBox> {
    if (factor >= 1f) return boxes
    return boxes.map { box ->
        box.copy(
            box = com.knucklescan.scanner.ImageRect(
                (box.box.left * factor).roundToInt(),
                (box.box.top * factor).roundToInt(),
                (box.box.right * factor).roundToInt(),
                (box.box.bottom * factor).roundToInt(),
            ),
            lineHeight = (box.lineHeight * factor).roundToInt(),
            lineBottom = (box.lineBottom * factor).roundToInt(),
        )
    }
}

/** Human size, e.g. 850 KB or 2.4 MB. Pure for tests. */
fun formatBytes(bytes: Long): String {
    val kb = bytes.toDouble() / 1024.0
    if (kb < 1024.0) return "${kb.roundToInt()} KB"
    val mb = kb / 1024.0
    val rounded = (mb * 10).roundToInt() / 10.0
    return "$rounded MB"
}

/** Parses a size field plus unit into bytes; blank or invalid means no cap. Pure for tests. */
fun parseTargetBytes(text: String, mega: Boolean): Long? {
    val value = text.trim().toDoubleOrNull() ?: return null
    if (value <= 0.0 || value > 100_000) return null
    val bytes = if (mega) value * 1024 * 1024 else value * 1024
    return bytes.roundToLong().coerceAtLeast(50_000L)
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

    /**
     * Note set when a target size could not be reached (the smallest build
     * is still saved); read it after [export] to tell the user. Exports run
     * one at a time from the UI, so a single slot is enough.
     */
    var lastTargetNote: String? = null
        private set

    suspend fun export(metas: List<PageMeta>, options: ExportOptions): List<DocMeta> {
        require(metas.isNotEmpty()) { "No pages to export" }
        lastTargetNote = null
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
                        val body = shrinkJpeg(bytes, options)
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
        var current = pages
        try {
            var raw = PdfExporter.export(current, options.ocrEnabled)
            val target = options.targetBytes
            var reached = target == null || raw.size <= target
            // Narrower rebuilds until the target fits; OCR boxes scale
            // geometrically, so text stays aligned without re-recognition.
            if (!reached && target != null) {
                val startW = current.maxOf { it.bitmap.width }
                for (w in SHRINK_WIDTHS.filter { it < startW }) {
                    val next = current.map { page -> downscalePage(page, w) }
                    current.forEachIndexed { i, page ->
                        if (next[i] !== page) page.bitmap.recycle()
                    }
                    current = next
                    raw = PdfExporter.export(current, options.ocrEnabled)
                    if (raw.size <= target) {
                        reached = true
                        break
                    }
                }
            }
            if (!reached && target != null) {
                lastTargetNote =
                    "Saved at ${formatBytes(raw.size.toLong())} — ${formatBytes(target)} unreachable"
            }
            val text = if (options.ocrEnabled) {
                current.flatMap { it.boxes }.joinToString(" ") { it.text }
            } else {
                ""
            }
            val aspect = current[0].bitmap.width.toFloat() / current[0].bitmap.height.toFloat()
            val named = options.copy(fileName = fileName.ifBlank { options.fileName })
            val pdf = PdfLock.encrypt(raw, named.password)
            val entry = withContext(Dispatchers.IO) {
                library.add(
                    safeName(named.fileName), "pdf", "application/pdf",
                    pdf, current.size, text,
                )
            }
            if (text.isNotBlank()) {
                embedder.embed(text)?.let { semanticIndex.put(entry.id, it) }
            }
            val exported = listOf(entry)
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
        } finally {
            // Winner bitmaps first; sources aliasing them are skipped, and a
            // second recycle() on an already-recycled bitmap is a no-op.
            current.forEach { it.bitmap.recycle() }
            sources.forEach { s -> if (current.none { it.bitmap === s }) s.recycle() }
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

    /**
     * Builds PDF bytes without touching the library: the print path.
     * Skips OCR (no text layer needed on paper) and consumes the bitmaps.
     */
    suspend fun buildPdfBytes(sources: List<Bitmap>, options: ExportOptions): ByteArray =
        withContext(Dispatchers.Default) {
            require(sources.isNotEmpty()) { "No pages to print" }
            val maxWidth = pdfMaxWidth(options.quality)
            val pages = sources.map { source ->
                val bitmap = downscaleToWidth(source, maxWidth)
                if (bitmap !== source) source.recycle()
                PdfPage(bitmap, emptyList())
            }
            try {
                PdfExporter.export(pages, false)
            } finally {
                pages.forEach { it.bitmap.recycle() }
                sources.forEach { s -> if (pages.none { it.bitmap === s }) s.recycle() }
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

    /** Narrows one PDF page for the shrink loop, scaling its OCR boxes along. */
    private fun downscalePage(page: PdfPage, maxWidth: Int): PdfPage {
        if (page.bitmap.width <= maxWidth) return page
        val factor = maxWidth.toFloat() / page.bitmap.width
        val bitmap = Bitmap.createScaledBitmap(
            page.bitmap,
            maxWidth,
            (page.bitmap.height * factor).toInt().coerceAtLeast(1),
            true,
        )
        return PdfPage(bitmap, scaleBoxes(page.boxes, factor))
    }

    /** Rebuilds one JPEG under the target: lower qualities, then narrower widths. */
    private fun shrinkJpeg(bytes: ByteArray, options: ExportOptions): ByteArray {
        val target = options.targetBytes ?: return reencodeJpeg(bytes, options.quality)
        var body = reencodeJpeg(bytes, options.quality)
        if (body.size <= target) return body
        for (quality in SHRINK_QUALITIES.filter { it < options.quality }) {
            body = reencodeJpeg(bytes, quality)
            if (body.size <= target) return body
        }
        for (width in SHRINK_WIDTHS) {
            for (quality in listOf(70, 55)) {
                body = encodeJpegAtWidth(bytes, width, quality) ?: continue
                if (body.size <= target) return body
            }
        }
        lastTargetNote =
            "Saved at ${formatBytes(body.size.toLong())} — ${formatBytes(target)} unreachable"
        return body
    }

    /** Decodes JPEG bytes, caps the width, and compresses at the quality. */
    private fun encodeJpegAtWidth(bytes: ByteArray, maxWidth: Int, quality: Int): ByteArray? {
        val source = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return null
        try {
            val bitmap = downscaleToWidth(source, maxWidth)
            try {
                val out = ByteArrayOutputStream()
                return if (bitmap.compress(Bitmap.CompressFormat.JPEG, quality, out)) {
                    out.toByteArray()
                } else {
                    null
                }
            } finally {
                if (bitmap !== source) bitmap.recycle()
            }
        } finally {
            source.recycle()
        }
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
