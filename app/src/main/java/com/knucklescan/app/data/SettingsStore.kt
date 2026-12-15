package com.knucklescan.app.data

import android.content.Context
import androidx.core.content.edit
import com.knucklescan.scanner.ColorMode

/** Minimal settings in SharedPreferences: default enhancement, OCR, quality. */
class SettingsStore(context: Context) {
    private val prefs = context.getSharedPreferences("knucklescan", Context.MODE_PRIVATE)

    var defaultColorMode: ColorMode
        get() = try {
            ColorMode.valueOf(prefs.getString(KEY_MODE, ColorMode.COLOR.name) ?: ColorMode.COLOR.name)
        } catch (_: IllegalArgumentException) {
            ColorMode.COLOR
        }
        set(value) = prefs.edit { putString(KEY_MODE, value.name) }

    var ocrEnabled: Boolean
        get() = prefs.getBoolean(KEY_OCR, true)
        set(value) = prefs.edit { putBoolean(KEY_OCR, value) }

    var jpegQuality: Int
        get() = prefs.getInt(KEY_QUALITY, 85).coerceIn(50, 100)
        set(value) = prefs.edit { putInt(KEY_QUALITY, value.coerceIn(50, 100)) }

    /** Library grid view instead of list rows. */
    var libraryGrid: Boolean
        get() = prefs.getBoolean(KEY_GRID, false)
        set(value) = prefs.edit { putBoolean(KEY_GRID, value) }

    /** OCR language codes; English is always present. */
    var ocrLangs: Set<String>
        get() = prefs.getStringSet(KEY_LANGS, setOf("eng"))
            ?.filter { it in OcrLanguageStore.SUPPORTED.map { (code, _) -> code } }
            ?.toSet().orEmpty().ifEmpty { setOf("eng") }
        set(value) {
            val clean = value.filter {
                it in OcrLanguageStore.SUPPORTED.map { (code, _) -> code }
            }.toSet().ifEmpty { setOf("eng") }
            prefs.edit { putStringSet(KEY_LANGS, clean) }
        }

    companion object {
        private const val KEY_MODE = "default_color_mode"
        private const val KEY_OCR = "ocr_enabled"
        private const val KEY_QUALITY = "jpeg_quality"
        private const val KEY_LANGS = "ocr_langs"
        private const val KEY_GRID = "library_grid"
    }
}
