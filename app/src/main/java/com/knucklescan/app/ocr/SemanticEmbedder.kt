package com.knucklescan.app.ocr

import android.content.Context
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.text.textembedder.TextEmbedder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * On-device sentence embeddings (Universal Sentence Encoder via MediaPipe).
 * Used for meaning-based library search; runs fully offline after install.
 */
class SemanticEmbedder(private val context: Context) {
    private val lock = Any()
    private var embedder: TextEmbedder? = null
    private var ready = false

    suspend fun ensureInit(): Boolean = withContext(Dispatchers.IO) {
        synchronized(lock) {
            if (ready) return@withContext true
            try {
                val model = copyModel()
                val options = TextEmbedder.TextEmbedderOptions.builder()
                    .setBaseOptions(BaseOptions.builder().setModelAssetPath(model.absolutePath).build())
                    .build()
                embedder = TextEmbedder.createFromOptions(context, options)
                ready = true
                true
            } catch (_: Exception) {
                false
            }
        }
    }

    /** Embeds truncated text into a unit-length vector, or null when unavailable. */
    suspend fun embed(text: String): FloatArray? = withContext(Dispatchers.Default) {
        val current = synchronized(lock) { embedder }
            ?: if (!ensureInit()) return@withContext null else synchronized(lock) { embedder }
            ?: return@withContext null
        try {
            val result = current.embed(text.take(MAX_CHARS))
            val vector = result.embeddingResult().embeddings().firstOrNull()?.floatEmbedding()
                ?: return@withContext null
            vector.also { normalize(it) }
        } catch (_: Exception) {
            null
        }
    }

    private fun copyModel(): File {
        val out = File(context.filesDir, "use.tflite")
        if (!out.exists()) {
            context.assets.open("use.tflite").use { input ->
                out.outputStream().use { output -> input.copyTo(output) }
            }
        }
        return out
    }

    fun release() {
        synchronized(lock) {
            try {
                embedder?.close()
            } catch (_: Exception) {
            }
            embedder = null
            ready = false
        }
    }

    companion object {
        private const val MAX_CHARS = 2000

        /** Cosine similarity of two unit vectors. */
        fun cosine(a: FloatArray, b: FloatArray): Float {
            var dot = 0f
            val n = minOf(a.size, b.size)
            for (i in 0 until n) dot += a[i] * b[i]
            return dot
        }

        private fun normalize(v: FloatArray) {
            var sum = 0f
            for (x in v) sum += x * x
            val norm = kotlin.math.sqrt(sum)
            if (norm > 0f) for (i in v.indices) v[i] = v[i] / norm
        }
    }
}
