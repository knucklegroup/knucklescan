package com.knucklescan.app.ui.state

import com.knucklescan.app.data.PageMeta
import org.junit.Assert.assertEquals
import org.junit.Test

class BatchMoveTest {
    private fun page(id: Long) = PageMeta(
        id = id,
        fileName = "p$id.jpg",
        sourceName = "s$id.jpg",
        colorMode = "COLOR",
        autoMode = "COLOR",
    )

    private val batch = BatchState(pages = listOf(page(1), page(2), page(3)))

    @Test
    fun `move earlier swaps with predecessor`() {
        assertEquals(listOf(2L, 1L, 3L), batch.move(2, -1).pages.map { it.id })
    }

    @Test
    fun `move later swaps with successor`() {
        assertEquals(listOf(1L, 3L, 2L), batch.move(2, 1).pages.map { it.id })
    }

    @Test
    fun `move clamps at edges`() {
        assertEquals(listOf(1L, 2L, 3L), batch.move(1, -1).pages.map { it.id })
        assertEquals(listOf(1L, 2L, 3L), batch.move(3, 1).pages.map { it.id })
    }

    @Test
    fun `move unknown id keeps batch`() {
        assertEquals(batch, batch.move(9, 1))
    }
}
