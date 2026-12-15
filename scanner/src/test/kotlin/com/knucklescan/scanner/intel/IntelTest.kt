package com.knucklescan.scanner.intel

import org.assertj.core.api.Assertions.assertThat
import org.junit.Test

class IntelTest {
    @Test
    fun `receipt total vendor and date extracted`() {
        val text = "ACME STORE\n123 Main St\nMilk 2.50\nBread 1.25\nTOTAL: $3.75\n01/12/2026 Thank you"
        val info = parseReceipt(text)
        assertThat(info.total).isEqualTo("3.75")
        assertThat(info.date).isEqualTo("01/12/2026")
        assertThat(info.vendor).isEqualTo("ACME STORE")
        assertThat(isReceiptLike(text)).isTrue()
    }

    @Test
    fun `plain page is not receipt like`() {
        assertThat(isReceiptLike("Meeting notes for Tuesday standup")).isFalse()
    }

    @Test
    fun `smart name uses first strong line`() {
        assertThat(suggestName("ACME STORE\nTotal 3.75", "20261215")).isEqualTo("ACME-STORE-20261215")
        assertThat(suggestName("12 34", "20261215")).isEqualTo("scan-20261215")
    }

    @Test
    fun `classifier tells receipts invoices ids and photos apart`() {
        assertThat(classifyDocument("ACME STORE TOTAL $3.75 01/12/2026", 0.7f)).isEqualTo(DocType.RECEIPT)
        assertThat(classifyDocument("INVOICE #42 Bill to ACME Corp Net 30 days", 0.7f)).isEqualTo(DocType.INVOICE)
        assertThat(classifyDocument("John Doe DL 1234567 123 Main Street Springfield IL 62701 DOB 01-02-1990", 1.586f)).isEqualTo(DocType.ID_CARD)
        assertThat(classifyDocument("", 1.3f)).isEqualTo(DocType.PHOTO)
        assertThat(classifyDocument("Dear hiring team Sincerely Jane", 0.7f)).isEqualTo(DocType.LETTER)
        assertThat(DocType.RECEIPT.autoTag()).isEqualTo("receipt")
        assertThat(DocType.PHOTO.autoTag()).isNull()
    }

    @Test
    fun `summary keeps top sentences in order`() {
        val text = "The quarterly revenue report shows strong growth in all regions. " +
            "Revenue grew forty percent year over year. " +
            "The office plants need watering every Tuesday morning. " +
            "Revenue growth was led by the enterprise segment this quarter. " +
            "The team celebrated the revenue milestone with cake on Friday. " +
            "Parking validation is available at the front desk daily."
        val summary = summarize(text, 2)
        assertThat(summary).hasSize(2)
        assertThat(summary[0]).contains("forty percent")
        assertThat(summary[1]).contains("enterprise segment")
    }

    @Test
    fun `word diff flags changes`() {
        val changes = diffWords("pay three dollars", "pay five dollars now")
        assertThat(changes).containsExactly(
            WordChange.Same("pay"),
            WordChange.Removed("three"),
            WordChange.Added("five"),
            WordChange.Same("dollars"),
            WordChange.Added("now"),
        )
    }
}
