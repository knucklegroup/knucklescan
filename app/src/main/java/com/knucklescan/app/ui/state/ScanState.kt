package com.knucklescan.app.ui.state

import com.knucklescan.app.data.PageMeta
import com.knucklescan.app.data.toQuad
import com.knucklescan.scanner.ColorMode
import com.knucklescan.scanner.DocType
import com.knucklescan.scanner.label

// Pure-Kotlin UI state. Batch entries are the persisted PageMeta records,
// so the UI, storage, and export all share one model.

data class BatchState(
    val pages: List<PageMeta> = emptyList(),
    val selectedId: Long? = null,
) {
    val selected: PageMeta? get() = pages.firstOrNull { it.id == selectedId }
    val count: Int get() = pages.size
}

fun BatchState.add(page: PageMeta): BatchState =
    copy(pages = pages + page, selectedId = page.id)

fun BatchState.remove(id: Long): BatchState {
    val remaining = pages.filterNot { it.id == id }
    val selected = if (selectedId == id) remaining.lastOrNull()?.id else selectedId
    return copy(pages = remaining, selectedId = selected)
}

fun BatchState.update(id: Long, transform: (PageMeta) -> PageMeta): BatchState =
    copy(pages = pages.map { if (it.id == id) transform(it) else it })

/** Replaces one page with its two sliced halves, keeping batch order. */
fun BatchState.slice(id: Long, first: PageMeta, second: PageMeta): BatchState {
    val index = pages.indexOfFirst { it.id == id }
    if (index < 0) return this
    val reordered = pages.toMutableList()
    reordered[index] = first
    reordered.add(index + 1, second)
    return copy(pages = reordered, selectedId = first.id)
}

/** Moves a page earlier/later in the batch; edges stay put. */
fun BatchState.move(id: Long, delta: Int): BatchState {
    val from = pages.indexOfFirst { it.id == id }
    if (from < 0) return this
    val to = (from + delta).coerceIn(0, pages.size - 1)
    if (to == from) return this
    val reordered = pages.toMutableList()
    reordered.add(to, reordered.removeAt(from))
    return copy(pages = reordered)
}

fun BatchState.clear(): BatchState = copy(pages = emptyList(), selectedId = null)

fun PageMeta.colorMode(): ColorMode = try {
    ColorMode.valueOf(colorMode)
} catch (_: IllegalArgumentException) {
    ColorMode.COLOR
}

/** Short human description for list rows, e.g. "Color · cropped". */
fun PageMeta.describe(): String {
    val detected = if (toQuad() != null) "cropped" else "full frame"
    val type = try {
        DocType.valueOf(docType).label()
    } catch (_: IllegalArgumentException) {
        null
    }?.takeUnless { it == DocType.DOCUMENT.label() }?.let { " · $it" }.orEmpty()
    return when (colorMode()) {
        ColorMode.COLOR -> "Color"
        ColorMode.GRAYSCALE -> "Gray"
        ColorMode.BLACK_AND_WHITE -> "B&W"
        ColorMode.ORIGINAL -> "Original"
        ColorMode.WHITEBOARD -> "Board"
        ColorMode.LIGHT_TEXT -> "Light text"
    } + " · $detected$type"
}

enum class DocFilter { ALL, FAVORITES, PDF, IMAGES }

/** Which fields the library search box looks through. */
enum class SearchScope { ALL, NAME, TAGS, TEXT }

/** Preset windows for the library date filter; CUSTOM carries an explicit range. */
enum class DatePreset { ANY, TODAY, LAST_7_DAYS, LAST_30_DAYS, LAST_3_MONTHS, CUSTOM }

/** Remote backup state: badge text and cloud tint. */
enum class SyncStatus { SYNCED, NOT_CONNECTED, UNSYNCED }

enum class ExportFormat { PDF, JPEG }

data class ExportOptions(
    val format: ExportFormat = ExportFormat.PDF,
    val fileName: String = "scan",
    /** Adds the OCR text layer (Phase 1: basic on-device OCR). */
    val ocrEnabled: Boolean = true,
    /** Always 100: lossless JPEG and full-resolution PDF pages. */
    val quality: Int = 100,
    /** Blank means no password; otherwise the PDF asks for it on open. */
    val password: String = "",
    /** Shrink output to fit under this many bytes; null keeps full quality. */
    val targetBytes: Long? = null,
)
