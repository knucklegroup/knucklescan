package com.knucklescan.app.data.remote

import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/** Minimal AWS Signature V4 signer for S3-compatible PUT/DELETE. Pure JVM. */
object S3Signer {
    data class Signed(val url: String, val authorization: String, val amzDate: String, val payloadHash: String)

    fun signPut(
        endpoint: String,
        bucket: String,
        key: String,
        accessKey: String,
        secretKey: String,
        payload: ByteArray,
        contentType: String,
        region: String = "us-east-1",
        now: Date = Date(),
    ): Signed = sign("PUT", endpoint, bucket, key, accessKey, secretKey, payload, contentType, region, now)

    fun signDelete(
        endpoint: String,
        bucket: String,
        key: String,
        accessKey: String,
        secretKey: String,
        region: String = "us-east-1",
        now: Date = Date(),
    ): Signed = sign("DELETE", endpoint, bucket, key, accessKey, secretKey, ByteArray(0), "", region, now)

    fun signList(
        endpoint: String,
        bucket: String,
        accessKey: String,
        secretKey: String,
        region: String = "us-east-1",
        now: Date = Date(),
        maxKeys: Int = 100,
    ): Signed = sign(
        "GET", endpoint, bucket, "", accessKey, secretKey, ByteArray(0), "",
        region, now, query = "list-type=2&max-keys=$maxKeys",
    )

    private fun sign(
        method: String,
        endpoint: String,
        bucket: String,
        key: String,
        accessKey: String,
        secretKey: String,
        payload: ByteArray,
        contentType: String,
        region: String,
        now: Date,
        query: String = "",
    ): Signed {
        val base = endpoint.trimEnd('/')
        val encodedKey = key.split("/").joinToString("/") { it.urlEncode() }
        val url = "$base/$bucket/$encodedKey" + if (query.isEmpty()) "" else "?$query"
        val payloadHash = sha256Hex(payload)
        val amzDate = amzFormat(now)
        val dateStamp = amzDate.substring(0, 8)
        val host = URL(url).host
        val headers = "host:$host\nx-amz-content-sha256:$payloadHash\nx-amz-date:$amzDate\n"
        val signedHeaders = "host;x-amz-content-sha256;x-amz-date"
        val path = "/$bucket/$encodedKey"
        val canonical = listOf(method, path, query, headers, signedHeaders, payloadHash).joinToString("\n")
        val scope = "$dateStamp/$region/s3/aws4_request"
        val toSign = listOf("AWS4-HMAC-SHA256", amzDate, scope, sha256Hex(canonical.toByteArray())).joinToString("\n")
        var signingKey = hmac(("AWS4$secretKey").toByteArray(), dateStamp)
        for (part in listOf(region, "s3", "aws4_request")) signingKey = hmac(signingKey, part)
        val signature = hmacHex(signingKey, toSign)
        val auth = "AWS4-HMAC-SHA256 Credential=$accessKey/$scope, SignedHeaders=$signedHeaders, Signature=$signature"
        return Signed(url, auth, amzDate, payloadHash)
    }

    /** Builds the exact canonical request string; tested against the AWS example. */
    fun canonicalRequest(method: String, path: String, query: String, host: String, amzDate: String, payloadHash: String): String {
        val headers = "host:$host\nx-amz-date:$amzDate\n"
        return listOf(method, path, query, headers, "host;x-amz-date", payloadHash).joinToString("\n")
    }

    private fun String.urlEncode(): String =
        java.net.URLEncoder.encode(this, "UTF-8").replace("+", "%20").replace("%7E", "~")

    private fun amzFormat(date: Date): String {
        val f = SimpleDateFormat("yyyyMMdd'T'HHmmss'Z'", Locale.US)
        f.timeZone = TimeZone.getTimeZone("UTC")
        return f.format(date)
    }

    private fun sha256Hex(bytes: ByteArray): String {
        val digest = java.security.MessageDigest.getInstance("SHA-256")
        return digest.digest(bytes).joinToString("") { "%02x".format(it) }
    }

    private fun hmac(key: ByteArray, data: String): ByteArray {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(key, "HmacSHA256"))
        return mac.doFinal(data.toByteArray(Charsets.UTF_8))
    }

    private fun hmacHex(key: ByteArray, data: String): String =
        hmac(key, data).joinToString("") { "%02x".format(it) }
}

/** Puts bytes to any S3-compatible endpoint (AWS, MinIO, garage, …). */
fun s3Put(signed: S3Signer.Signed, payload: ByteArray, contentType: String): Int {
    val connection = URL(signed.url).openConnection() as HttpURLConnection
    return try {
        connection.requestMethod = "PUT"
        connection.doOutput = true
        connection.setRequestProperty("Authorization", signed.authorization)
        connection.setRequestProperty("x-amz-date", signed.amzDate)
        connection.setRequestProperty("x-amz-content-sha256", signed.payloadHash)
        connection.setRequestProperty("Content-Type", contentType)
        connection.outputStream.use { it.write(payload) }
        connection.responseCode
    } finally {
        connection.disconnect()
    }
}

/** Lists up to maxKeys object keys, or null when the request fails. */
fun s3List(signed: S3Signer.Signed): List<String>? {
    val connection = URL(signed.url).openConnection() as HttpURLConnection
    return try {
        connection.requestMethod = "GET"
        connection.setRequestProperty("Authorization", signed.authorization)
        connection.setRequestProperty("x-amz-date", signed.amzDate)
        connection.setRequestProperty("x-amz-content-sha256", signed.payloadHash)
        if (connection.responseCode !in 200..299) return null
        val body = connection.inputStream.use { it.readBytes().toString(Charsets.UTF_8) }
        "<Key>(.*?)</Key>".toRegex().findAll(body)
            .map { it.groupValues[1].xmlUnescape() }
            .filter { it.isNotEmpty() }
            .toList()
    } catch (_: Exception) {
        null
    } finally {
        connection.disconnect()
    }
}

private fun String.xmlUnescape(): String = replace("&amp;", "&")
    .replace("&lt;", "<")
    .replace("&gt;", ">")
    .replace("&quot;", "\"")
    .replace("&apos;", "'")

/** Deletes a key; used to clean up connection-test probes. */
fun s3Delete(signed: S3Signer.Signed): Int {
    val connection = URL(signed.url).openConnection() as HttpURLConnection
    return try {
        connection.requestMethod = "DELETE"
        connection.setRequestProperty("Authorization", signed.authorization)
        connection.setRequestProperty("x-amz-date", signed.amzDate)
        connection.setRequestProperty("x-amz-content-sha256", signed.payloadHash)
        connection.responseCode
    } finally {
        connection.disconnect()
    }
}
