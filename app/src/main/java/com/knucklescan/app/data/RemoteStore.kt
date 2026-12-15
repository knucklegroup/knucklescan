package com.knucklescan.app.data

import android.content.Context
import com.knucklescan.app.data.remote.S3Signer
import com.knucklescan.app.data.remote.WebDav
import com.knucklescan.app.data.remote.s3Delete
import com.knucklescan.app.data.remote.s3Put
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import java.io.File

/** Bring-your-own-server backup target. Keys stay in app-private storage. */
@Serializable
data class RemoteConfig(
    val type: String = "webdav", // "webdav" or "s3"
    val endpoint: String = "",
    val bucket: String = "", // S3 bucket, or WebDAV subfolder (may be blank)
    val username: String = "",
    val secret: String = "",
    val region: String = "us-east-1",
    val autoSend: Boolean = false,
)

class RemoteStore(context: Context) {
    private val json = Json { ignoreUnknownKeys = true }
    private val file = File(context.filesDir, "remote.json")

    fun load(): RemoteConfig = try {
        if (!file.exists()) RemoteConfig()
        else json.decodeFromString(RemoteConfig.serializer(), file.readText())
    } catch (_: Exception) {
        RemoteConfig()
    }

    fun save(config: RemoteConfig) {
        try {
            file.writeText(json.encodeToString(RemoteConfig.serializer(), config))
        } catch (_: Exception) {
        }
    }

    fun clear() {
        try {
            file.delete()
        } catch (_: Exception) {
        }
    }

    /** Uploads one document; returns null on success or an error message. */
    suspend fun upload(config: RemoteConfig, name: String, bytes: ByteArray, mime: String): String? =
        withContext(Dispatchers.IO) {
            try {
                if (config.endpoint.isBlank()) return@withContext "No remote configured"
                if (config.type == "s3") {
                    if (config.bucket.isBlank() || config.username.isBlank() || config.secret.isBlank()) {
                        return@withContext "S3 needs a bucket, key, and secret"
                    }
                    val signed = S3Signer.signPut(
                        endpoint = config.endpoint,
                        bucket = config.bucket,
                        key = name,
                        accessKey = config.username,
                        secretKey = config.secret,
                        payload = bytes,
                        contentType = mime,
                        region = config.region.ifBlank { "us-east-1" },
                    )
                    val code = s3Put(signed, bytes, mime)
                    if (code !in 200..299) "S3 refused upload (HTTP $code)" else null
                } else {
                    if (config.username.isBlank() || config.secret.isBlank()) {
                        return@withContext "WebDAV needs a user and password"
                    }
                    val path = (config.bucket.trim('/') + "/" + name).trimStart('/')
                    val code = WebDav.put(config.endpoint, path, config.username, config.secret, bytes, mime)
                    if (code !in 200..299) "WebDAV refused upload (HTTP $code)" else null
                }
            } catch (e: Exception) {
                e.message ?: "Upload failed"
            }
        }

    /** Writes and removes a probe file to prove the credentials work. */
    suspend fun test(config: RemoteConfig): String? = withContext(Dispatchers.IO) {
        val probe = "knucklescan-probe.txt".toByteArray()
        val probeName = "knucklescan-probe-${System.currentTimeMillis()}.txt"
        val failed = upload(config, probeName, probe, "text/plain")
        if (failed != null) return@withContext failed
        try {
            if (config.type == "s3") {
                val signed = S3Signer.signDelete(
                    endpoint = config.endpoint,
                    bucket = config.bucket,
                    key = probeName,
                    accessKey = config.username,
                    secretKey = config.secret,
                    region = config.region.ifBlank { "us-east-1" },
                )
                s3Delete(signed)
            } else {
                val path = (config.bucket.trim('/') + "/" + probeName).trimStart('/')
                WebDav.delete(config.endpoint, path, config.username, config.secret)
            }
        } catch (_: Exception) {
        }
        null
    }
}
