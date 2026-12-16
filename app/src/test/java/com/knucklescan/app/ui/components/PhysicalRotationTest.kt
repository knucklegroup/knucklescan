package com.knucklescan.app.ui.components

import org.assertj.core.api.Assertions.assertThat
import org.junit.Test

class PhysicalRotationTest {

    @Test
    fun `upright band maps to zero`() {
        assertThat(rotationForSensorAngle(0)).isEqualTo(0f)
        assertThat(rotationForSensorAngle(44)).isEqualTo(0f)
        assertThat(rotationForSensorAngle(315)).isEqualTo(0f)
    }

    @Test
    fun `side bands map to negated buckets`() {
        assertThat(rotationForSensorAngle(45)).isEqualTo(270f)
        assertThat(rotationForSensorAngle(134)).isEqualTo(270f)
        assertThat(rotationForSensorAngle(225)).isEqualTo(90f)
        assertThat(rotationForSensorAngle(314)).isEqualTo(90f)
    }

    @Test
    fun `upside down band maps to one-eighty`() {
        assertThat(rotationForSensorAngle(135)).isEqualTo(180f)
        assertThat(rotationForSensorAngle(224)).isEqualTo(180f)
    }

    @Test
    fun `unknown sensor reading holds the previous bucket`() {
        assertThat(rotationForSensorAngle(-1, 90f)).isEqualTo(90f)
    }
}
