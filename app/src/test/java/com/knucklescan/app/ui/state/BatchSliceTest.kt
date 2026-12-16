package com.knucklescan.app.ui.state

import com.knucklescan.app.data.PageMeta
import org.junit.Assert.assertEquals
import org.junit.Test

class BatchSliceTest {
    private fun page(id: Long) = PageMeta(
        id = id,
        fileName = "p$id.jpg",
        sourceName = "s$id.jpg",
        colorMode = "COLOR",
        autoMode = "COLOR",
    )

    private val batch = BatchState(pages = listOf(page(1), page(2), page(3)))

    @Test
    fun `slice replaces the page with both halves in order`() {
        val sliced = batch.slice(2, page(20), page(21))
        assertEquals(listOf(1L, 20L, 21L, 3L), sliced.pages.map { it.id })
    }

    @Test
    fun `slice selects the first half`() {
        assertEquals(20L, batch.slice(2, page(20), page(21)).selectedId)
    }

    @Test
    fun `slice unknown id keeps batch`() {
        assertEquals(batch, batch.slice(9, page(20), page(21)))
    }
}
