package com.knucklescan.app.export

import com.knucklescan.scanner.ImageRect
import com.knucklescan.scanner.OcrTextBox
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CompressTest {
    @Test
    fun `formatBytes uses KB under a megabyte`() {
        assertEquals("850 KB", formatBytes(850 * 1024))
    }

    @Test
    fun `formatBytes uses MB with one decimal`() {
        assertEquals("2.4 MB", formatBytes((2.44 * 1024 * 1024).toLong()))
    }

    @Test
    fun `parseTargetBytes reads megabytes`() {
        assertEquals(5L * 1024 * 1024, parseTargetBytes("5", true))
    }

    @Test
    fun `parseTargetBytes reads kilobytes`() {
        assertEquals(500L * 1024, parseTargetBytes("500", false))
    }

    @Test
    fun `parseTargetBytes rejects blank and garbage`() {
        assertNull(parseTargetBytes("", true))
        assertNull(parseTargetBytes("abc", false))
        assertNull(parseTargetBytes("-3", true))
    }

    @Test
    fun `scaleBoxes halves coordinates`() {
        val boxes = listOf(OcrTextBox("hi", ImageRect(10, 20, 110, 60), 40, 60))
        val scaled = scaleBoxes(boxes, 0.5f)
        assertEquals(ImageRect(5, 10, 55, 30), scaled[0].box)
        assertEquals(20, scaled[0].lineHeight)
        assertEquals(30, scaled[0].lineBottom)
    }

    @Test
    fun `scaleBoxes keeps boxes at unity`() {
        val boxes = listOf(OcrTextBox("hi", ImageRect(10, 20, 110, 60), 40, 60))
        assertEquals(boxes, scaleBoxes(boxes, 1f))
    }
}
