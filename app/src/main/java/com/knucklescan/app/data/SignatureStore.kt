package com.knucklescan.app.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.File

/** The captured signature stamp, kept as a PNG in internal storage. */
class SignatureStore(context: Context) {
    private val file = File(context.filesDir, "signature.png")

    fun exists(): Boolean = file.exists()

    fun load(): Bitmap? = try {
        if (!file.exists()) null
        else BitmapFactory.decodeFile(file.absolutePath)
    } catch (_: Exception) {
        null
    }

    fun save(bitmap: Bitmap) {
        try {
            file.outputStream().use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
        } catch (_: Exception) {
        }
    }

    fun clear() {
        try {
            file.delete()
        } catch (_: Exception) {
        }
    }
}
