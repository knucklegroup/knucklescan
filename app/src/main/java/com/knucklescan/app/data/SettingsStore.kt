package com.knucklescan.app.data

import android.content.Context
import androidx.core.content.edit
import com.knucklescan.scanner.ColorMode
import com.knucklescan.scanner.DocType
import com.knucklescan.scanner.intel.DEFAULT_NAME_TEMPLATE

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

    /** Capture preset remembered between launches. */
    var defaultDocType: DocType
        get() = try {
            DocType.valueOf(prefs.getString(KEY_DOCTYPE, DocType.DOCUMENT.name) ?: DocType.DOCUMENT.name)
        } catch (_: IllegalArgumentException) {
            DocType.DOCUMENT
        }
        set(value) = prefs.edit { putString(KEY_DOCTYPE, value.name) }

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

    /** Scan name template; blank resets to the default on read. */
    var nameTemplate: String
        get() = prefs.getString(KEY_TEMPLATE, DEFAULT_NAME_TEMPLATE)
            .orEmpty().ifBlank { DEFAULT_NAME_TEMPLATE }
        set(value) = prefs.edit {
            putString(KEY_TEMPLATE, value.take(120).ifBlank { DEFAULT_NAME_TEMPLATE })
        }

    companion object {
        private const val KEY_MODE = "default_color_mode"
        private const val KEY_OCR = "ocr_enabled"
        private const val KEY_DOCTYPE = "default_doc_type"

        private const val KEY_LANGS = "ocr_langs"
        private const val KEY_GRID = "library_grid"
        private const val KEY_TEMPLATE = "name_template"
    }
}
