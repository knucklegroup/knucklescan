package com.knucklescan.app.export

import org.junit.Assert.assertEquals
import org.junit.Test

class ExportQualityTest {
    @Test
    fun `best tier keeps full width`() {
        assertEquals(2400, pdfMaxWidth(95))
    }

    @Test
    fun `lossless tier disables downscaling`() {
        assertEquals(Int.MAX_VALUE, pdfMaxWidth(100))
    }

    @Test
    fun `balanced tier halves width`() {
        assertEquals(1600, pdfMaxWidth(85))
        assertEquals(1600, pdfMaxWidth(80))
    }

    @Test
    fun `smaller tier shrinks aggressively`() {
        assertEquals(1100, pdfMaxWidth(70))
        assertEquals(1100, pdfMaxWidth(50))
    }
}
