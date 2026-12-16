package com.knucklescan.app.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.io.File

/**
 * Persists the in-progress batch so scanned pages survive process death.
 * Page and source image bytes already live in [PageStore]; only the index
 * of metadata records is stored here. Entries whose files are gone are
 * dropped on load.
 */
class BatchStore(pages: PageStore) {
    private val json = Json { ignoreUnknownKeys = true }
    private val file = File(pages.pagesDir.parentFile, "batch.json")
    private val store = pages

    suspend fun load(): List<PageMeta> = withContext(Dispatchers.IO) {
        try {
            if (!file.exists()) return@withContext emptyList()
            val all: List<PageMeta> =
                json.decodeFromString(ListSerializer(PageMeta.serializer()), file.readText())
            all.filter { meta ->
                File(store.pagesDir, meta.fileName).exists() &&
                    File(store.sourcesDir, meta.sourceName).exists()
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    suspend fun save(metas: List<PageMeta>) = withContext(Dispatchers.IO) {
        try {
            // Atomic publish: a kill mid-write leaves the previous index
            // intact instead of a truncated file that loads as empty.
            val tmp = File(file.parentFile, "batch.json.tmp")
            tmp.writeText(json.encodeToString(ListSerializer(PageMeta.serializer()), metas))
            if (!tmp.renameTo(file)) {
                file.delete()
                tmp.renameTo(file)
            }
        } catch (_: Exception) {
        }
    }
}
