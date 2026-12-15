package com.knucklescan.app.pdf

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PdfToolsTest {
    @Test
    fun `single pages and ranges parse in order`() {
        assertEquals(listOf(0, 1, 2, 4), parsePageRanges("1-3,5", 6))
    }

    @Test
    fun `duplicates collapse, order kept`() {
        assertEquals(listOf(1, 0), parsePageRanges("2,1,2", 3))
    }

    @Test
    fun `out of range is rejected`() {
        assertNull(parsePageRanges("1-9", 6))
        assertNull(parsePageRanges("0", 6))
        assertNull(parsePageRanges("3-2", 6))
    }

    @Test
    fun `garbage is rejected`() {
        assertNull(parsePageRanges("", 6))
        assertNull(parsePageRanges("a-b", 6))
        assertNull(parsePageRanges("1,", 0))
    }
}
