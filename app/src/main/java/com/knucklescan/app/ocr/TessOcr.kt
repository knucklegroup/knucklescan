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
    private var ready = false

    /** Copies tessdata and initializes. Safe to call repeatedly; returns readiness. */
    suspend fun ensureInit(): Boolean = withContext(Dispatchers.IO) {
        synchronized(lock) {
            if (ready) return@withContext true
            try {
                val tessDir = File(context.filesDir, "tessdata").apply { mkdirs() }
                val trained = File(tessDir, "eng.traineddata")
                if (!trained.exists()) {
                    context.assets.open("tessdata/eng.traineddata").use { input ->
                        trained.outputStream().use { output -> input.copyTo(output) }
                    }
                }
                val fresh = TessBaseAPI()
                if (!fresh.init(context.filesDir.absolutePath, "eng")) {
                    fresh.recycle()
                    return@withContext false
                }
                api = fresh
                ready = true
                true
            } catch (_: Exception) {
                false
            }
        }
    }

    /** Recognizes words on a downscaled copy; boxes are in that bitmap's pixels. */
    suspend fun recognize(source: Bitmap): List<OcrTextBox> = withContext(Dispatchers.Default) {
        val current = synchronized(lock) { if (!ready) null else api } ?: return@withContext emptyList()
        try {
            val scaled = downscale(source, MAX_DIM)
            val boxes = synchronized(lock) {
                current.setImage(scaled)
                try {
                    readWords(current)
                } finally {
                    current.clear()
                }
            }
            if (scaled !== source) scaled.recycle()
            boxes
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

    fun release() {
        synchronized(lock) {
            try {
                api?.recycle()
            } catch (_: Exception) {
            }
            api = null
            ready = false
        }
    }

    companion object {
        private const val MAX_DIM = 2000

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
}
