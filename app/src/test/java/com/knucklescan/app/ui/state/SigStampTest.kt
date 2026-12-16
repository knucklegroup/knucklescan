package com.knucklescan.app.ui.state

import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.data.Offset.offset
import org.junit.Test

class SigStampTest {

    @Test
    fun `default stamp sits bottom-right with margin`() {
        // 1200x1600 page: 400px wide, 50px margin.
        val r = sigRectPx(1200f, 1600f, defaultSigStamp(1200f, 1600f))
        assertThat(r[0].toDouble()).isCloseTo(750.0, offset(0.01))
        assertThat(r[1].toDouble()).isCloseTo(1416.67, offset(0.01))
        assertThat(r[2].toDouble()).isCloseTo(1150.0, offset(0.01))
        assertThat(r[3].toDouble()).isCloseTo(1550.0, offset(0.01))
    }

    @Test
    fun `custom stamp centers where dragged`() {
        val r = sigRectPx(1200f, 1600f, SigStamp(0.5f, 0.5f, 0.3f))
        assertThat(r[0].toDouble()).isCloseTo(420.0, offset(0.01))
        assertThat(r[2].toDouble()).isCloseTo(780.0, offset(0.01))
        val cy = (r[1] + r[3]) / 2f
        assertThat(cy.toDouble()).isCloseTo(800.0, offset(0.01))
        // 3:1 card: 360 wide means 120 tall.
        assertThat((r[3] - r[1]).toDouble()).isCloseTo(120.0, offset(0.01))
    }

    @Test
    fun `drag past the edge clamps inside`() {
        val r = sigRectPx(1200f, 1600f, SigStamp(0.99f, 0.01f, 1f / 3f))
        assertThat(r[2]).isLessThanOrEqualTo(1200f)
        assertThat(r[0]).isGreaterThanOrEqualTo(0f)
        assertThat(r[1]).isGreaterThanOrEqualTo(0f)
        assertThat(r[3]).isLessThanOrEqualTo(1600f)
    }
}
