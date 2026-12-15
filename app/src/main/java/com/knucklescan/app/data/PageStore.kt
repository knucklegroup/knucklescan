package com.knucklescan.app.data

import android.content.Context
import java.io.File

/** Processed pages and their capture sources, under internal storage. */
class PageStore(context: Context) {
    private val pagesDir = File(context.filesDir, "pages").apply { mkdirs() }
    private val sourcesDir = File(context.filesDir, "sources").apply { mkdirs() }

    fun savePage(id: Long, bytes: ByteArray, png: Boolean): String {
        val name = "page-$id." + if (png) "png" else "jpg"
        File(pagesDir, name).writeBytes(bytes)
        return name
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
}
