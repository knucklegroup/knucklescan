package com.knucklescan.app.data.remote

import java.net.HttpURLConnection
import java.net.URL
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi

/** Minimal WebDAV client (PUT/DELETE with basic auth): Nextcloud, ownCloud, … */
@OptIn(ExperimentalEncodingApi::class)
object WebDav {
    private fun authHeader(user: String, password: String): String {
        val raw = "$user:$password".toByteArray(Charsets.UTF_8)
        return "Basic " + Base64.encode(raw)
    }

    fun put(baseUrl: String, path: String, user: String, password: String, payload: ByteArray, contentType: String): Int {
        val url = baseUrl.trimEnd('/') + "/" + path.trimStart('/')
        val connection = URL(url).openConnection() as HttpURLConnection
        return try {
            connection.requestMethod = "PUT"
            connection.doOutput = true
            connection.setRequestProperty("Authorization", authHeader(user, password))
            connection.setRequestProperty("Content-Type", contentType)
            connection.outputStream.use { it.write(payload) }
            connection.responseCode
        } finally {
            connection.disconnect()
        }
    }

    fun delete(baseUrl: String, path: String, user: String, password: String): Int {
        val url = baseUrl.trimEnd('/') + "/" + path.trimStart('/')
        val connection = URL(url).openConnection() as HttpURLConnection
        return try {
            connection.requestMethod = "DELETE"
            connection.setRequestProperty("Authorization", authHeader(user, password))
            connection.responseCode
        } finally {
            connection.disconnect()
        }
    }
}
