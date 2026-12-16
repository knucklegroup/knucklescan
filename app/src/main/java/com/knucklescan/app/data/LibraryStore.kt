package com.knucklescan.app.data

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.io.File

/**
 * Exported documents live in Download/knucklescan via MediaStore, so they are
 * visible in the Files app. The index in internal storage tracks them.
 */
class LibraryStore(private val context: Context) {
    private val json = Json { ignoreUnknownKeys = true }
    private val indexFile = File(context.filesDir, "library.json").apply {
        if (!exists()) writeText("[]")
    }
    private val foldersFile = File(context.filesDir, "folders.json").apply {
        if (!exists()) writeText("[]")
    }

    @Synchronized
    fun list(): List<DocMeta> = try {
        json.decodeFromString(ListSerializer(DocMeta.serializer()), indexFile.readText())
    } catch (_: Exception) {
        emptyList()
    }

    @Synchronized
    fun listFolders(): List<FolderMeta> = try {
        json.decodeFromString(ListSerializer(FolderMeta.serializer()), foldersFile.readText())
    } catch (_: Exception) {
        emptyList()
    }

    @Synchronized
    private fun saveFolders(folders: List<FolderMeta>) {
        foldersFile.writeText(json.encodeToString(ListSerializer(FolderMeta.serializer()), folders))
    }

    fun addFolder(name: String): FolderMeta {
        val clean = name.trim().take(60).ifEmpty { "Untitled" }
        val entry = FolderMeta(System.currentTimeMillis(), clean, System.currentTimeMillis())
        saveFolders(listFolders() + entry)
        return entry
    }

    fun deleteFolder(id: Long) {
        saveFolders(listFolders().filterNot { it.id == id })
        val docs = list().map { if (it.folderId == id) it.copy(folderId = null) else it }
        save(docs)
    }

    fun moveDoc(id: Long, folderId: Long?) {
        save(list().map { if (it.id == id) it.copy(folderId = folderId) else it })
    }

    fun toggleFavorite(id: Long) {
        save(list().map { if (it.id == id) it.copy(favorite = !it.favorite) else it })
    }

    fun setTags(id: Long, tags: List<String>) {
        val clean = tags.map { it.trim().take(30) }.filter { it.isNotEmpty() }.distinct().take(20)
        save(list().map { if (it.id == id) it.copy(tags = clean) else it })
    }

    fun addTags(id: Long, tags: List<String>) {
        val current = list().firstOrNull { it.id == id } ?: return
        setTags(id, current.tags + tags)
    }

    @Synchronized
    private fun save(docs: List<DocMeta>) {
        indexFile.writeText(json.encodeToString(ListSerializer(DocMeta.serializer()), docs))
    }

    /** Writes bytes to Downloads and records the document. Returns the new entry. */
    fun add(
        name: String,
        extension: String,
        mime: String,
        bytes: ByteArray,
        pageCount: Int,
        ocrText: String = "",
    ): DocMeta {
        val fileName = "$name.$extension"
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, fileName)
            put(MediaStore.Downloads.MIME_TYPE, mime)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/knucklescan")
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
        }
        val resolver = context.contentResolver
        val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        } else {
            MediaStore.Files.getContentUri("external")
        }
        val uri: Uri = resolver.insert(collection, values)
            ?: throw IllegalStateException("MediaStore insert failed")
        try {
            resolver.openOutputStream(uri)?.use { it.write(bytes) }
                ?: throw IllegalStateException("MediaStore write failed")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                values.clear()
                values.put(MediaStore.Downloads.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
            }
        } catch (e: Exception) {
            resolver.delete(uri, null, null)
            throw e
        }
        val docs = list().toMutableList()
        val entry = DocMeta(
            id = System.currentTimeMillis(),
            name = fileName,
            uri = uri.toString(),
            pageCount = pageCount,
            updatedMs = System.currentTimeMillis(),
            ocrText = ocrText.take(100_000),
        )
        docs.add(0, entry)
        save(docs)
        return entry
    }

    fun remove(id: Long) {
        val docs = list().toMutableList()
        val entry = docs.firstOrNull { it.id == id } ?: return
        try {
            context.contentResolver.delete(Uri.parse(entry.uri), null, null)
        } catch (_: Exception) {
        }
        docs.removeAll { it.id == id }
        save(docs)
    }

    /** Renames the stored file and its index entry. Returns false when invalid. */
    fun rename(id: Long, baseName: String): Boolean {
        val docs = list().toMutableList()
        val index = docs.indexOfFirst { it.id == id }
        if (index < 0) return false
        val entry = docs[index]
        val clean = baseName.trim().replace(Regex("[^A-Za-z0-9-_]+"), "_").trim('_')
            .ifEmpty { return false }.take(80)
        val extension = entry.name.substringAfterLast('.', "")
        val displayName = if (extension.isNotEmpty()) "$clean.$extension" else clean
        if (displayName == entry.name) return true
        try {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, displayName)
            }
            if (context.contentResolver.update(Uri.parse(entry.uri), values, null, null) <= 0) {
                return false
            }
        } catch (_: Exception) {
            return false
        }
        docs[index] = entry.copy(name = displayName, updatedMs = System.currentTimeMillis())
        save(docs)
        return true
    }
}
