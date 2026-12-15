package com.knucklescan.desktop

import com.knucklescan.scanner.intel.DocType
import com.knucklescan.scanner.intel.ReceiptInfo
import com.knucklescan.scanner.intel.WordChange
import com.knucklescan.scanner.intel.classifyDocument
import com.knucklescan.scanner.intel.diffWords
import com.knucklescan.scanner.intel.parseReceipt
import com.knucklescan.scanner.intel.summarize
import org.apache.pdfbox.Loader
import org.apache.pdfbox.multipdf.PDFMergerUtility
import org.apache.pdfbox.multipdf.Splitter
import org.apache.pdfbox.pdmodel.PDDocument
import org.apache.pdfbox.text.PDFTextStripper
import java.io.File

/** One PDF on disk with its extracted text. */
data class DesktopDoc(val file: File, val text: String)

/** Reads a PDF's embedded text (searchable PDFs, or any text PDF). */
fun readText(file: File): String {
    Loader.loadPDF(file).use { doc ->
        return PDFTextStripper().getText(doc).trim()
    }
}

/** Lists PDFs in a directory with extracted text. */
fun indexDir(dir: File): List<DesktopDoc> =
    dir.listFiles { f -> f.isFile && f.name.endsWith(".pdf", ignoreCase = true) }
        ?.sortedBy { it.name }
        ?.map { DesktopDoc(it, readText(it)) }
        ?: emptyList()

/** Keyword search over extracted text, case-insensitive. */
fun search(docs: List<DesktopDoc>, query: String): List<DesktopDoc> =
    docs.filter { it.text.contains(query, ignoreCase = true) }

/** Classifies a PDF from its text and first-page aspect ratio. */
fun classify(file: File): Pair<DocType, ReceiptInfo> {
    val text = readText(file)
    val aspect = Loader.loadPDF(file).use { doc ->
        val box = doc.pages[0].mediaBox
        box.width / box.height
    }
    return classifyDocument(text, aspect) to parseReceipt(text)
}

/** Extractive summary of a PDF's text. */
fun summarizeDoc(file: File, maxSentences: Int = 5): List<String> =
    summarize(readText(file), maxSentences)

/** Word diff of two PDFs' text. */
fun diffDocs(a: File, b: File): List<WordChange> =
    diffWords(readText(a), readText(b))

/** Merges PDFs in order into [out]. */
fun mergePdfs(inputs: List<File>, out: File) {
    require(inputs.size >= 2) { "Need at least two PDFs" }
    val merger = PDFMergerUtility()
    inputs.forEach { merger.addSource(it) }
    merger.destinationFileName = out.absolutePath
    merger.mergeDocuments { org.apache.pdfbox.io.RandomAccessStreamCacheImpl() }
}

/** Extracts 1-based [ranges] ("1-3,5") into new PDFs prefixed with [outPrefix]. */
fun splitPdf(file: File, ranges: String, outPrefix: String): List<File> {
    val all = Loader.loadPDF(file)
    return all.use { doc ->
        val picked = parseRanges(ranges, doc.numberOfPages)
            ?: throw IllegalArgumentException("Bad ranges (1-${doc.numberOfPages}): $ranges")
        picked.mapIndexed { i, group ->
            val part = PDDocument()
            for (page in group) part.importPage(doc.pages[page])
            val out = File("$outPrefix-${i + 1}.pdf")
            part.save(out)
            part.close()
            out
        }
    }
}

/** Parses "1-3,5" into groups of zero-based page indices. */
fun parseRanges(spec: String, pageCount: Int): List<List<Int>>? {
    val groups = mutableListOf<List<Int>>()
    val parts = spec.split(",", ";").map { it.trim() }.filter { it.isNotEmpty() }
    if (parts.isEmpty() || pageCount <= 0) return null
    for (part in parts) {
        if ("-" in part) {
            val bounds = part.split("-").map { it.trim() }
            if (bounds.size != 2) return null
            val first = bounds[0].toIntOrNull() ?: return null
            val last = bounds[1].toIntOrNull() ?: return null
            if (first < 1 || last > pageCount || last < first) return null
            groups.add((first..last).map { it - 1 })
        } else {
            val p = part.toIntOrNull() ?: return null
            if (p < 1 || p > pageCount) return null
            groups.add(listOf(p - 1))
        }
    }
    return groups.ifEmpty { null }
}

/** Splits every N pages; used by the splitter path in tests. */
fun splitEvery(file: File, every: Int, outPrefix: String): List<File> {
    require(every >= 1) { "Split size must be positive" }
    return Loader.loadPDF(file).use { doc ->
        Splitter().apply { setSplitAtPage(every) }.split(doc).mapIndexed { i, part ->
            val out = File("$outPrefix-${i + 1}.pdf")
            part.save(out)
            part.close()
            out
        }
    }
}
