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

    /** Lists names directly inside [path], or null when the request fails. */
    fun list(baseUrl: String, path: String, user: String, password: String): List<String>? {
        val url = baseUrl.trimEnd('/') + "/" + path.trimStart('/')
        val connection = URL(url).openConnection() as HttpURLConnection
        return try {
            connection.requestMethod = "PROPFIND"
            connection.doOutput = true
            connection.setRequestProperty("Authorization", authHeader(user, password))
            connection.setRequestProperty("Depth", "1")
            connection.setRequestProperty("Content-Type", "application/xml")
            val body = ("<?xml version=\"1.0\"?>" +
                "<d:propfind xmlns:d=\"DAV:\"><d:prop><d:resourcetype/></d:prop></d:propfind>")
                .toByteArray(Charsets.UTF_8)
            connection.outputStream.use { it.write(body) }
            if (connection.responseCode !in 200..299) return null
            val xml = connection.inputStream.use { it.readBytes().toString(Charsets.UTF_8) }
            val prefix = try {
                URL(url).path.trimEnd('/')
            } catch (_: Exception) {
                ""
            }
            "(?i)<(?:\\w+:)?href>(.*?)</(?:\\w+:)?href>".toRegex().findAll(xml)
                .map { it.groupValues[1] }
                .map { href ->
                    val rawPath = try {
                        URL(href).path
                    } catch (_: Exception) {
                        href
                    }
                    java.net.URLDecoder.decode(rawPath, "UTF-8").trimEnd('/')
                }
                .filter { it.isNotEmpty() && it != prefix }
                .map { full ->
                    if (prefix.isNotEmpty() && full.startsWith("$prefix/")) {
                        full.removePrefix("$prefix/")
                    } else {
                        full.substringAfterLast('/')
                    }
                }
                .filter { it.isNotEmpty() }
                .distinct()
                .toList()
        } catch (_: Exception) {
            null
        } finally {
            connection.disconnect()
        }
    }
}
