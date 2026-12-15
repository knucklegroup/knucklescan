package com.knucklescan.app.data.remote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class S3SignerTest {
    @Test
    fun `canonical request matches the AWS version-4 example`() {
        val canonical = S3Signer.canonicalRequest(
            method = "GET",
            path = "/",
            query = "Param1=value1",
            host = "example.amazonaws.com",
            amzDate = "20150830T123600Z",
            payloadHash = "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855",
        )
        assertEquals(
            "GET\n/\nParam1=value1\nhost:example.amazonaws.com\nx-amz-date:20150830T123600Z\n\n" +
                "host;x-amz-date\ne3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855",
            canonical,
        )
    }

    @Test
    fun `signing is deterministic and payload sensitive`() {
        val a = S3Signer.signPut(
            endpoint = "https://s3.example.com",
            bucket = "docs",
            key = "a.pdf",
            accessKey = "AKID",
            secretKey = "secret",
            payload = byteArrayOf(1, 2, 3),
            contentType = "application/pdf",
        )
        val b = S3Signer.signPut(
            endpoint = "https://s3.example.com",
            bucket = "docs",
            key = "a.pdf",
            accessKey = "AKID",
            secretKey = "secret",
            payload = byteArrayOf(1, 2, 3),
            contentType = "application/pdf",
        )
        val c = S3Signer.signPut(
            endpoint = "https://s3.example.com",
            bucket = "docs",
            key = "a.pdf",
            accessKey = "AKID",
            secretKey = "secret",
            payload = byteArrayOf(1, 2, 4),
            contentType = "application/pdf",
        )
        assertEquals(a.authorization, b.authorization)
        assertNotEquals(a.authorization, c.authorization)
        assertEquals("https://s3.example.com/docs/a.pdf", a.url)
    }
}
