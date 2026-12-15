package com.knucklescan.app.ocr

import android.content.Context
import android.graphics.Bitmap
import com.googlecode.tesseract.android.TessBaseAPI
import com.knucklescan.scanner.ImageRect
import com.knucklescan.scanner.OcrTextBox
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Basic on-device OCR with Tesseract (fully offline).
 * `eng.traineddata` ships in assets and is copied to internal storage on
 * first use. Any failure yields an empty box list so export still works.
 */
class TessOcr(private val context: Context) {
    private val lock = Any()
    private var api: TessBaseAPI? = null
    private var readyLangs: List<String>? = null

    /**
     * Copies the bundled English data and initializes for [langs], e.g.
     * ["eng", "hin"]. Extra languages must already be downloaded into
     * filesDir/tessdata. Re-initializes when the set changes.
     */
    suspend fun ensureInit(langs: List<String> = listOf("eng")): Boolean =
        withContext(Dispatchers.IO) {
            val wanted = (langs.ifEmpty { listOf("eng") } + "eng").distinct().sorted()
            synchronized(lock) {
                if (readyLangs == wanted) return@withContext true
                try {
                    val tessDir = File(context.filesDir, "tessdata").apply { mkdirs() }
                    val trained = File(tessDir, "eng.traineddata")
                    if (!trained.exists()) {
                        context.assets.open("tessdata/eng.traineddata").use { input ->
                            trained.outputStream().use { output -> input.copyTo(output) }
                        }
                    }
                    for (lang in wanted) {
                        if (!File(tessDir, "$lang.traineddata").exists()) {
                            return@withContext false
                        }
                    }
                    val fresh = TessBaseAPI()
                    if (!fresh.init(context.filesDir.absolutePath, wanted.joinToString("+"))) {
                        fresh.recycle()
                        return@withContext false
                    }
                    try {
                        api?.recycle()
                    } catch (_: Exception) {
                    }
                    api = fresh
                    readyLangs = wanted
                    true
                } catch (_: Exception) {
                    false
                }
            }
        }

    /**
     * Recognizes words on a downscaled copy, then maps boxes back to the
     * source bitmap's pixels. Words below confidence are dropped so the
     * PDF text layer holds no garbage.
     */
    suspend fun recognize(source: Bitmap): List<OcrTextBox> = withContext(Dispatchers.Default) {
        val current = synchronized(lock) { api } ?: return@withContext emptyList()
        try {
            val scaled = downscale(source, MAX_DIM)
            // Uniform downscale, so one factor maps every coordinate back.
            val factor = source.width.toFloat() / scaled.width.toFloat()
            val boxes = synchronized(lock) {
                current.setImage(scaled)
                try {
                    readWords(current)
                } finally {
                    current.clear()
                }
            }
            if (scaled !== source) scaled.recycle()
            boxes.map { it.upscaled(factor) }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun readWords(api: TessBaseAPI): List<OcrTextBox> {
        val level = TessBaseAPI.PageIteratorLevel.RIL_WORD
        val iterator = api.resultIterator
        val out = mutableListOf<OcrTextBox>()
        try {
            iterator.begin()
            do {
                val text = iterator.getUTF8Text(level)?.trim().orEmpty()
                if (text.isEmpty()) continue
                if (iterator.confidence(level) < MIN_CONFIDENCE) continue
                val box = iterator.getBoundingRect(level) ?: continue
                out.add(
                    OcrTextBox(
                        text = text,
                        box = ImageRect(box.left, box.top, box.right, box.bottom),
                        lineHeight = box.height(),
                        lineBottom = box.bottom,
                    ),
                )
            } while (iterator.next(level))
        } finally {
            iterator.delete()
        }
        return out
    }

    companion object {
        private const val MAX_DIM = 2000
        private const val MIN_CONFIDENCE = 30

        /** Maps a box measured on the downscaled copy back to source pixels. */
        fun OcrTextBox.upscaled(factor: Float): OcrTextBox {
            fun Int.scaled(): Int = (this * factor).toInt()
            return copy(
                box = ImageRect(box.left.scaled(), box.top.scaled(), box.right.scaled(), box.bottom.scaled()),
                lineHeight = lineHeight.scaled(),
                lineBottom = lineBottom.scaled(),
            )
        }

        private fun downscale(source: Bitmap, maxDim: Int): Bitmap {
            val longest = maxOf(source.width, source.height)
            if (longest <= maxDim) return source
            val scale = maxDim.toFloat() / longest
            return Bitmap.createScaledBitmap(
                source,
                (source.width * scale).toInt(),
                (source.height * scale).toInt(),
                true,
            )
        }
    }

    fun release() {
        synchronized(lock) {
            try {
                api?.recycle()
            } catch (_: Exception) {
            }
            api = null
            readyLangs = null
        }
    }
}
