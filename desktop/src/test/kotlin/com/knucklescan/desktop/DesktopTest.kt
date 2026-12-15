package com.knucklescan.desktop

import org.apache.pdfbox.pdmodel.PDDocument
import org.apache.pdfbox.pdmodel.PDPage
import org.apache.pdfbox.pdmodel.PDPageContentStream
import org.apache.pdfbox.pdmodel.font.PDType1Font
import org.apache.pdfbox.pdmodel.font.Standard14Fonts
import org.assertj.core.api.Assertions.assertThat
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class DesktopTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private fun makePdf(name: String, vararg pages: String): java.io.File {
        val file = tmp.newFile(name)
        PDDocument().use { doc ->
            for (text in pages) {
                val page = PDPage()
                doc.addPage(page)
                PDPageContentStream(doc, page).use { content ->
                    content.beginText()
                    content.setFont(PDType1Font(Standard14Fonts.FontName.HELVETICA), 12f)
                    content.newLineAtOffset(50f, 700f)
                    content.showText(text)
                    content.endText()
                }
            }
            doc.save(file)
        }
        return file
    }

    @Test
    fun `search finds words in pdf text`() {
        val a = makePdf("a.pdf", "ACME STORE TOTAL 3.75")
        makePdf("b.pdf", "Meeting notes Tuesday")
        val hits = search(indexDir(tmp.root), "total")
        assertThat(hits.map { it.file.name }).containsExactly("a.pdf")
        assertThat(a).exists()
    }

    @Test
    fun `classify spots a receipt`() {
        val receipt = makePdf("r.pdf", "ACME STORE TOTAL 3.75 01/12/2026")
        val (type, info) = classify(receipt)
        assertThat(type).isEqualTo(com.knucklescan.scanner.intel.DocType.RECEIPT)
        assertThat(info.total).isEqualTo("3.75")
    }

    @Test
    fun `merge then split round-trips pages`() {
        val a = makePdf("a.pdf", "page one text here", "page two text here")
        val b = makePdf("b.pdf", "page three text here")
        val merged = tmp.root.resolve("merged.pdf")
        mergePdfs(listOf(a, b), merged)
        assertThat(readText(merged)).contains("page three text here")
        val parts = splitPdf(merged, "1-2,3", tmp.root.resolve("part").absolutePath)
        assertThat(parts).hasSize(2)
        assertThat(readText(parts[0])).contains("page one text here")
        assertThat(readText(parts[1])).contains("page three text here")
    }

    @Test
    fun `bad ranges are rejected`() {
        val a = makePdf("a.pdf", "only page")
        try {
            splitPdf(a, "2-5", tmp.root.resolve("x").absolutePath)
            throw AssertionError("expected failure")
        } catch (e: IllegalArgumentException) {
            assertThat(e.message).contains("Bad ranges")
        }
    }
}
