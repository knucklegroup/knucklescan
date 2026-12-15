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
