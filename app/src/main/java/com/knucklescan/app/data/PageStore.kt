package com.knucklescan.app.data

import android.content.Context
import java.io.File

/** Processed pages and their capture sources, under internal storage. */
class PageStore(context: Context) {
    val pagesDir = File(context.filesDir, "pages").apply { mkdirs() }
    val sourcesDir = File(context.filesDir, "sources").apply { mkdirs() }

    fun savePage(id: Long, bytes: ByteArray, png: Boolean): String {
        val name = "page-$id." + if (png) "png" else "jpg"
        savePageBytes(name, bytes)
        return name
    }

    fun savePageBytes(fileName: String, bytes: ByteArray) {
        File(pagesDir, fileName).writeBytes(bytes)
    }

    fun deleteFile(fileName: String) {
        File(pagesDir, fileName).delete()
    }

    fun saveSource(id: Long, jpeg: ByteArray): String {
        val name = "source-$id.jpg"
        File(sourcesDir, name).writeBytes(jpeg)
        return name
    }

    fun loadPageBytes(fileName: String): ByteArray = File(pagesDir, fileName).readBytes()

    fun loadSourceBytes(fileName: String): ByteArray = File(sourcesDir, fileName).readBytes()

    fun overwritePage(fileName: String, jpeg: ByteArray) {
        File(pagesDir, fileName).writeBytes(jpeg)
    }

    fun delete(meta: PageMeta) {
        File(pagesDir, meta.fileName).delete()
        File(sourcesDir, meta.sourceName).delete()
    }

    /** Deletes page/source files no batch entry references anymore. */
    fun prune(keepPages: Set<String>, keepSources: Set<String>) {
        pagesDir.listFiles()?.forEach { if (it.name !in keepPages) it.delete() }
        sourcesDir.listFiles()?.forEach { if (it.name !in keepSources) it.delete() }
    }
}
