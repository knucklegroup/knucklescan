package com.knucklescan.app.data

import org.junit.Assert.assertEquals
import org.junit.Test

class RemoteStoreTest {
    @Test
    fun `bare host gains https scheme`() {
        assertEquals("https://s3.example.com", RemoteStore.normalizeEndpoint("s3.example.com"))
    }

    @Test
    fun `full url is kept as is`() {
        assertEquals(
            "https://s3.example.com",
            RemoteStore.normalizeEndpoint("  https://s3.example.com  "),
        )
    }

    @Test
    fun `multi-line paste keeps the first line`() {
        assertEquals(
            "https://s3.eu-central-003.backblazeb2.com",
            RemoteStore.normalizeEndpoint(
                "https://s3.eu-central-003.backblazeb2.com\n" +
                    "s3.eu-central-003.backblazeb2.com \n" +
                    "s3.eu-central-003.backblazeb2.com h\n" +
                    "s3.eu-central-003.backblazeb2.com",
            ),
        )
    }

    @Test
    fun `blank stays blank`() {
        assertEquals("", RemoteStore.normalizeEndpoint("   "))
    }
}
