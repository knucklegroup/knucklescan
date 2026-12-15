package com.knucklescan.app.ocr

import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.TranslatorOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resumeWithException

/**
 * On-device document translation via ML Kit. The translation model for the
 * chosen pair downloads once, on demand; everything after that is offline.
 */
class TranslationService {
    /** Model downloads need a network; the text itself never leaves the device. */
    suspend fun translate(text: String, source: String, target: String): String =
        withContext(Dispatchers.IO) {
            require(text.isNotBlank()) { "No text to translate" }
            require(source != target) { "Source and target are the same" }
            val options = TranslatorOptions.Builder()
                .setSourceLanguage(source)
                .setTargetLanguage(target)
                .build()
            val translator = Translation.getClient(options)
            try {
                awaitTask(translator.downloadModelIfNeeded())
                chunks(text, MAX_CHUNK).map { awaitTask(translator.translate(it)) }
                    .joinToString(" ")
            } finally {
                try {
                    translator.close()
                } catch (_: Exception) {
                }
            }
        }

    private fun chunks(text: String, max: Int): List<String> {
        if (text.length <= max) return listOf(text)
        val out = mutableListOf<String>()
        var start = 0
        while (start < text.length) {
            var end = minOf(start + max, text.length)
            if (end < text.length) {
                val space = text.lastIndexOf(' ', end)
                if (space > start) end = space
            }
            out.add(text.substring(start, end))
            start = end + 1
        }
        return out.filter { it.isNotBlank() }.ifEmpty { listOf(text.take(max)) }
    }

    private suspend fun <T> awaitTask(task: com.google.android.gms.tasks.Task<T>): T =
        suspendCancellableCoroutine { cont ->
            task.addOnSuccessListener { cont.resume(it, null) }
            task.addOnFailureListener { cont.resumeWithException(it) }
        }

    companion object {
        private const val MAX_CHUNK = 1200

        /** ML Kit language tag to display name. */
        val LANGUAGES = listOf(
            TranslateLanguage.ENGLISH to "English",
            TranslateLanguage.HINDI to "Hindi",
            TranslateLanguage.GERMAN to "German",
            TranslateLanguage.FRENCH to "French",
            TranslateLanguage.SPANISH to "Spanish",
        )
    }
}
