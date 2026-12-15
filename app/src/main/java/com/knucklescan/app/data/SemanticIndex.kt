package com.knucklescan.app.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.io.File

/** One document's meaning vector for semantic search. */
@Serializable
data class DocVector(val docId: Long, val vector: List<Float>)

/** Persists per-document embeddings and ranks them by cosine similarity. */
class SemanticIndex(context: Context) {
    private val json = Json { ignoreUnknownKeys = true }
    private val file = File(context.filesDir, "semantic.json").apply {
        if (!exists()) writeText("[]")
    }

    @Synchronized
    fun put(docId: Long, vector: FloatArray) {
        val entries = load().filterNot { it.docId == docId } +
            DocVector(docId, vector.toList())
        save(entries)
    }

    @Synchronized
    fun remove(docId: Long) {
        save(load().filterNot { it.docId == docId })
    }

    @Synchronized
    fun prune(knownIds: Set<Long>) {
        save(load().filter { it.docId in knownIds })
    }

    /** Top matches above [minScore], best first. Pure math, main-safe. */
    fun rank(query: FloatArray, minScore: Float = 0.25f, limit: Int = 5): List<Pair<Long, Float>> =
        load().map { entry ->
            entry.docId to cosine(query, entry.vector)
        }.filter { it.second >= minScore }
            .sortedByDescending { it.second }
            .take(limit)

    private fun cosine(query: FloatArray, stored: List<Float>): Float {
        var dot = 0f
        val n = minOf(query.size, stored.size)
        for (i in 0 until n) dot += query[i] * stored[i]
        return dot
    }

    private fun load(): List<DocVector> = try {
        json.decodeFromString(ListSerializer(DocVector.serializer()), file.readText())
    } catch (_: Exception) {
        emptyList()
    }

    private fun save(entries: List<DocVector>) {
        try {
            file.writeText(json.encodeToString(ListSerializer(DocVector.serializer()), entries))
        } catch (_: Exception) {
        }
    }
}
