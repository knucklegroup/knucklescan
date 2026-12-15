package com.knucklescan.app.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Optional OCR languages, downloaded on demand into internal storage.
 * Only English ships in the APK; the rest fetch from upstream tessdata
 * when the user asks. Nothing is ever uploaded.
 */
class OcrLanguageStore(context: Context) {
    private val app = context.applicationContext
    val tessDir = File(app.filesDir, "tessdata").apply { mkdirs() }

    fun downloaded(lang: String): Boolean {
        if (lang == "eng") return true
        return File(tessDir, "$lang.traineddata").exists()
    }

    /** Downloads one language file; false when the network or write fails. */
    suspend fun download(lang: String): Boolean = withContext(Dispatchers.IO) {
        if (lang == "eng" || SUPPORTED.none { (code, _) -> code == lang }) {
            return@withContext lang == "eng"
        }
        try {
            val target = File(tessDir, "$lang.traineddata")
            if (target.exists()) return@withContext true
            val tmp = File(tessDir, "$lang.traineddata.part")
            java.net.URL(url(lang)).openStream().use { input ->
                tmp.outputStream().use { output -> input.copyTo(output) }
            }
            tmp.renameTo(target)
        } catch (_: Exception) {
            false
        }
    }

    companion object {
        /** Code to display name. English always ships with the app. */
        val SUPPORTED = listOf(
            "eng" to "English",
            "deu" to "German",
            "fra" to "French",
            "spa" to "Spanish",
            "hin" to "Hindi",
        )

        fun url(lang: String): String =
            "https://raw.githubusercontent.com/tesseract-ocr/tessdata_fast/main/$lang.traineddata"
    }
}
