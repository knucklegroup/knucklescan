package com.knucklescan.app.ui.navigation

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.ui.draw.rotate
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.knucklescan.app.ui.components.rememberPhysicalRotation
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.knucklescan.app.camera.DocCamera
import com.knucklescan.app.data.BatchStore
import com.knucklescan.app.data.DocMeta
import com.knucklescan.app.data.InkPoint
import com.knucklescan.app.data.InkStroke
import com.knucklescan.app.data.LibraryStore
import com.knucklescan.app.data.OcrLanguageStore
import com.knucklescan.app.data.PageMeta
import com.knucklescan.app.data.PageStore
import com.knucklescan.app.data.Rule
import com.knucklescan.app.data.RulesStore
import com.knucklescan.app.data.SemanticIndex
import com.knucklescan.app.data.SettingsStore
import com.knucklescan.app.ocr.SemanticEmbedder
import com.knucklescan.app.data.SignatureStore
import com.knucklescan.scanner.intel.isReceiptLike
import com.knucklescan.app.data.toQuad
import com.knucklescan.app.export.ExportRunner
import com.knucklescan.app.ocr.TessOcr
import com.knucklescan.app.ocr.TranslationService
import com.knucklescan.app.ui.screens.TranslationScreen
import com.knucklescan.app.scan.ScanFlow
import com.knucklescan.app.scan.QuadStabilizer
import com.knucklescan.app.scan.SegmentationService
import com.knucklescan.app.ui.icons.Folder as FolderIcon
import com.knucklescan.app.ui.icons.Pages as PagesIcon
import com.knucklescan.app.ui.icons.ScanCorners as ScanIcon
import com.knucklescan.app.ui.screens.CropScreen
import com.knucklescan.app.ui.screens.ExportScreen
import com.knucklescan.app.ui.screens.LibraryScreen
import com.knucklescan.app.ui.screens.PagePreviewScreen
import com.knucklescan.app.ui.screens.DiffScreen
import com.knucklescan.app.data.RemoteStore
import com.knucklescan.app.ui.screens.PreviewPage
import com.knucklescan.app.ui.screens.RemoteScreen
import com.knucklescan.app.ui.screens.SliceScreen
import com.knucklescan.app.ui.screens.RulesScreen
import com.knucklescan.scanner.intel.diffWords
import com.knucklescan.scanner.intel.suggestName
import com.knucklescan.scanner.intel.summarize
import com.knucklescan.app.ui.screens.PagesScreen
import com.knucklescan.app.ui.screens.ScannerScreen
import com.knucklescan.app.ui.screens.SettingsScreen
import com.knucklescan.app.pdf.PdfTools
import com.knucklescan.app.pdf.parsePageRanges
import com.knucklescan.app.MainActivity
import com.knucklescan.app.ui.state.SigStamp
import com.knucklescan.app.ui.state.SyncStatus
import com.knucklescan.app.ui.state.BatchState
import com.knucklescan.app.ui.state.defaultSigStamp
import com.knucklescan.app.ui.state.sigRectPx
import com.knucklescan.app.ui.state.ExportFormat
import com.knucklescan.app.ui.state.ExportOptions
import com.knucklescan.app.ui.state.add
import com.knucklescan.app.ui.state.clear
import com.knucklescan.app.ui.state.colorMode
import com.knucklescan.app.ui.state.describe
import com.knucklescan.app.ui.state.move
import com.knucklescan.app.ui.state.remove
import com.knucklescan.app.ui.state.slice
import com.knucklescan.app.ui.state.update
import com.knucklescan.scanner.ColorMode
import com.knucklescan.scanner.DocType
import com.knucklescan.scanner.ImageSize
import com.knucklescan.scanner.defaultColorMode
import com.knucklescan.scanner.Mode
import com.knucklescan.app.ui.screens.highlightWidth
import com.knucklescan.scanner.Point
import com.knucklescan.scanner.Quad
import com.knucklescan.scanner.createQuad
import com.knucklescan.scanner.detectDocumentQuad
import com.knucklescan.scanner.label
import com.knucklescan.scanner.scaledTo
import com.knucklescan.scanner.toDisplayNormalized
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.concurrent.Executors

private fun fullFrameQuad(): Quad = createQuad(
    listOf(Point(0.0, 0.0), Point(1.0, 0.0), Point(1.0, 1.0), Point(0.0, 1.0)),
)

/** Idle time before a status notice clears itself instead of going stale. */
private const val NOTICE_MS = 3000L

/** Continuous detection time before the shutter fires on its own. */
private const val AUTO_CAPTURE_MS = 2500L

// App navigation and capture orchestration: tabs (Scan, Pages, Library),
// full-screen Crop/Export/Settings steps, live segmentation overlay,
// shutter processing, and export-to-library.

private enum class Tab(val label: String, val icon: ImageVector) {
    Scan("Scan", ScanIcon),
    Pages("Pages", PagesIcon),
    Library("Library", FolderIcon),
}

@Composable
fun ScanNav(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val mainExecutor = remember { ContextCompat.getMainExecutor(context) }
    val bgExecutor = remember { Executors.newSingleThreadExecutor() }

    val pageStore = remember { PageStore(context) }
    val langStore = remember { OcrLanguageStore(context) }
    val translator = remember { TranslationService() }
    val remoteStore = remember { RemoteStore(context) }
    var remote by remember { mutableStateOf(remoteStore.load()) }
    var showRemote by remember { mutableStateOf(false) }
    var remoteBusy by remember { mutableStateOf(false) }
    var remoteResult by remember { mutableStateOf<String?>(null) }
    var remoteFiles by remember { mutableStateOf(listOf<String>()) }
    var remoteFilesBusy by remember { mutableStateOf(false) }

    fun refreshRemoteFiles() {
        if (remoteFilesBusy) return
        remoteFilesBusy = true
        scope.launch(Dispatchers.IO) {
            val listed = try {
                remoteStore.listRemote(remote) ?: emptyList()
            } catch (_: Exception) {
                emptyList()
            }
            withContext(Dispatchers.Main) {
                remoteFiles = listed
                remoteFilesBusy = false
            }
        }
    }

    LaunchedEffect(showRemote) {
        if (showRemote && remote.endpoint.isNotBlank()) refreshRemoteFiles()
    }
    val rulesStore = remember { RulesStore(context) }
    val signatureStore = remember { SignatureStore(context) }
    var previewNotice by remember { mutableStateOf<String?>(null) }
    val batchStore = remember { BatchStore(pageStore) }
    val libraryStore = remember { LibraryStore(context) }
    val settingsStore = remember { SettingsStore(context) }
    val segmenter = remember { SegmentationService(context) }
    val tessOcr = remember { TessOcr(context) }
    val flow = remember { ScanFlow(context, segmenter, pageStore, settingsStore) }
    val semanticIndex = remember { SemanticIndex(context) }
    val semanticEmbedder = remember { SemanticEmbedder(context) }
    val exporter = remember { ExportRunner(context, pageStore, libraryStore, tessOcr, semanticEmbedder, semanticIndex) }
    var semanticHits by remember { mutableStateOf(emptyList<DocMeta>()) }
    val camera = remember { DocCamera(context) }
    val liveMutex = remember { Mutex() }
    val stabilizer = remember { QuadStabilizer() }

    var tab by remember { mutableStateOf(Tab.Scan) }
    var batch by remember { mutableStateOf(BatchState()) }
    var mode by remember { mutableStateOf(settingsStore.defaultColorMode) }
    var docType by remember { mutableStateOf(settingsStore.defaultDocType) }
    /** Book mode: capture a two-page spread split down the spine. Session-only. */
    var bookSpread by remember { mutableStateOf(settingsStore.defaultDocType == DocType.BOOK) }
    /** Physical-device rotation; icons counter-rotate, positions stay fixed. */
    val deviceOrientation = rememberPhysicalRotation()
    val contentRotation = deviceOrientation.rotation
    val sidewaysHeld = deviceOrientation.sidewaysHeld
    val upright = kotlin.math.abs(contentRotation) < 1f
    var liveQuad by remember { mutableStateOf<Quad?>(null) }
    var frameAspect by remember { mutableStateOf<Float?>(null) }
    var capturing by remember { mutableStateOf(false) }
    var torchOn by remember { mutableStateOf(false) }
    var guides by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf<String?>(null) }
    var hasPermission by remember { mutableStateOf(false) }
    // Sideways-held phones see the whole frame fitted instead of a
    // center-crop strip, so detection stays mappable inside the lock.
    LaunchedEffect(sidewaysHeld, hasPermission) {
        if (hasPermission) camera.setFill(!sidewaysHeld)
    }
    var croppingId by remember { mutableStateOf<Long?>(null) }
    var cropBitmap by remember { mutableStateOf<android.graphics.Bitmap?>(null) }
    var previewId by remember { mutableStateOf<Long?>(null) }
    var previewRefresh by remember { mutableStateOf(0) }
    var slicingId by remember { mutableStateOf<Long?>(null) }
    var sliceBitmap by remember { mutableStateOf<android.graphics.Bitmap?>(null) }
    var sliceNotice by remember { mutableStateOf<String?>(null) }
    var exporting by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var printing by remember { mutableStateOf(false) }
    var exportError by remember { mutableStateOf<String?>(null) }
    var exportOptions by remember {
        mutableStateOf(
            ExportOptions(
                ocrEnabled = settingsStore.ocrEnabled,
            ),
        )
    }
    var showSettings by remember { mutableStateOf(false) }
    var docs by remember { mutableStateOf(emptyList<DocMeta>()) }
    var folders by remember { mutableStateOf(emptyList<com.knucklescan.app.data.FolderMeta>()) }
    var libraryFolderId by remember { mutableStateOf<Long?>(null) }
    var libraryNotice by remember { mutableStateOf<String?>(null) }
    // Folder open when "+ New Scan" was tapped. Fresh exports file here.
    var pendingFolderId by remember { mutableStateOf<Long?>(null) }
    var rules by remember { mutableStateOf(emptyList<Rule>()) }
    var showRules by remember { mutableStateOf(false) }
    var diffIds by remember { mutableStateOf<Pair<Long, Long>?>(null) }
    var nameSuggestion by remember { mutableStateOf<String?>(null) }
    var translationDoc by remember { mutableStateOf<DocMeta?>(null) }
    var translationSubtitle by remember { mutableStateOf("") }
    var translationText by remember { mutableStateOf<String?>(null) }
    var translationError by remember { mutableStateOf<String?>(null) }
    var translationBusy by remember { mutableStateOf(false) }
    var summaryDoc by remember { mutableStateOf<Pair<String, List<String>>?>(null) }
    var ocrLangs by remember { mutableStateOf(settingsStore.ocrLangs) }
    var nameTemplate by remember { mutableStateOf(settingsStore.nameTemplate) }

    var downloadingLang by remember { mutableStateOf<String?>(null) }
    var langError by remember { mutableStateOf<String?>(null) }
    var libraryQuery by remember { mutableStateOf("") }
    var libraryFilter by remember { mutableStateOf(com.knucklescan.app.ui.state.DocFilter.ALL) }
    var librarySearchScope by remember { mutableStateOf(com.knucklescan.app.ui.state.SearchScope.ALL) }
    var libraryDatePreset by remember { mutableStateOf(com.knucklescan.app.ui.state.DatePreset.ANY) }
    var libraryDateFrom by remember { mutableStateOf<Long?>(null) }
    var libraryDateTo by remember { mutableStateOf<Long?>(null) }
    var libraryGrid by remember { mutableStateOf(settingsStore.libraryGrid) }
    var autoArmed by remember { mutableStateOf(true) }
    var trash by remember { mutableStateOf<DocMeta?>(null) }
    var trashSecs by remember { mutableStateOf(10) }

    var syncDirty by remember { mutableStateOf(false) }

    // Notices expire on their own so the status line never shows a stale
    // save count or an old error. A fresh notice restarts the wait.
    LaunchedEffect(notice) {
        val shown = notice ?: return@LaunchedEffect
        delay(NOTICE_MS)
        if (notice == shown) notice = null
    }
    LaunchedEffect(previewNotice) {
        val shown = previewNotice ?: return@LaunchedEffect
        delay(NOTICE_MS)
        if (previewNotice == shown) previewNotice = null
    }
    LaunchedEffect(sliceNotice) {
        val shown = sliceNotice ?: return@LaunchedEffect
        delay(NOTICE_MS)
        if (sliceNotice == shown) sliceNotice = null
    }

    val syncStatus = when {
        remote.endpoint.isBlank() -> SyncStatus.NOT_CONNECTED
        remoteBusy || syncDirty || remote.lastSyncMs == 0L -> SyncStatus.UNSYNCED
        else -> SyncStatus.SYNCED
    }

    fun refreshLibrary() {
        scope.launch(Dispatchers.IO) {
            val freshDocs = libraryStore.list()
            val freshFolders = libraryStore.listFolders()
            val freshRules = rulesStore.list()
            semanticIndex.prune(freshDocs.map { it.id }.toSet())
            withContext(Dispatchers.Main) {
                docs = freshDocs
                folders = freshFolders
                rules = freshRules
            }
        }
    }

    fun commitTrash(doc: DocMeta) {
        scope.launch(Dispatchers.IO) {
            libraryStore.remove(doc.id)
            semanticIndex.remove(doc.id)
            refreshLibrary()
        }
    }

    // Deleted rows wait 10s for Undo before the file is really removed.
    LaunchedEffect(trash) {
        val pending = trash ?: return@LaunchedEffect
        for (s in 10 downTo 1) {
            trashSecs = s
            delay(1000)
            if (trash?.id != pending.id) return@LaunchedEffect
        }
        withContext(Dispatchers.Main) {
            if (trash?.id == pending.id) trash = null
        }
        commitTrash(pending)
    }

    /** Translates a document's stored OCR text into the target language. */
    fun translateDoc(id: Long, source: String, target: String) {
        val doc = docs.firstOrNull { it.id == id } ?: return
        if (doc.ocrText.isBlank()) return
        val label = { code: String ->
            TranslationService.LANGUAGES.firstOrNull { it.first == code }?.second ?: code
        }
        translationDoc = doc
        translationSubtitle = "${label(source)} → ${label(target)} · model downloads once"
        translationText = null
        translationError = null
        translationBusy = true
        scope.launch {
            try {
                translationText = translator.translate(doc.ocrText, source, target)
            } catch (e: Exception) {
                translationError = "Translate failed: ${e.message}"
            } finally {
                translationBusy = false
            }
        }
    }

    /** Sends one library document to the configured remote, reporting back. */
    fun sendRemote(id: Long) {
        val doc = docs.firstOrNull { it.id == id } ?: return
        if (remoteBusy) return
        remoteBusy = true
        libraryNotice = null
        scope.launch {
            try {
                val bytes = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(Uri.parse(doc.uri))?.use { it.readBytes() }
                } ?: throw IllegalStateException("Cannot read file")
                val mime = if (doc.isPdf) "application/pdf" else "image/jpeg"
                val failed = remoteStore.upload(remote, doc.name, bytes, mime)
                libraryNotice = failed ?: "Sent ${doc.name}"
                remote = remoteStore.load()
                syncDirty = failed != null
                refreshLibrary()
            } catch (e: Exception) {
                libraryNotice = "Send failed: ${e.message}"
            } finally {
                remoteBusy = false
            }
        }
    }

    /** Prints the current batch through the system print dialog, on-device. */
    fun printBatch() {
        if (printing || saving || batch.pages.isEmpty()) return
        printing = true
        exportError = null
        scope.launch {
            try {
                val bitmaps = withContext(Dispatchers.IO) {
                    val decoded = ArrayList<android.graphics.Bitmap>()
                    try {
                        for (meta in batch.pages) {
                            val bytes = pageStore.loadPageBytes(meta.fileName)
                            decoded += android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                                ?: throw IllegalStateException("Decode failed for ${meta.fileName}")
                        }
                        decoded
                    } catch (e: Exception) {
                        decoded.forEach { it.recycle() }
                        throw e
                    }
                }
                val pdf = exporter.buildPdfBytes(bitmaps, exportOptions)
                val name = exportOptions.fileName.ifBlank { "scan" }
                com.knucklescan.app.print.DocPrinter.printPdf(context, name, pdf)
            } catch (e: Exception) {
                exportError = "Print failed: ${e.message}"
            } finally {
                printing = false
            }
        }
    }

    /** Prints one saved library document through the system print dialog. */
    fun printDoc(id: Long) {
        val doc = docs.firstOrNull { it.id == id } ?: return
        if (printing) return
        printing = true
        scope.launch {
            try {
                if (doc.isPdf) {
                    val bytes = withContext(Dispatchers.IO) {
                        context.contentResolver.openInputStream(Uri.parse(doc.uri))?.use { it.readBytes() }
                    } ?: throw IllegalStateException("Cannot read file")
                    com.knucklescan.app.print.DocPrinter.printPdf(context, doc.name, bytes)
                } else {
                    val bitmap = withContext(Dispatchers.IO) {
                        val bytes = context.contentResolver.openInputStream(Uri.parse(doc.uri))?.use { it.readBytes() }
                            ?: throw IllegalStateException("Cannot read file")
                        android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                            ?: throw IllegalStateException("Cannot decode image")
                    }
                    val pdf = exporter.buildPdfBytes(
                        listOf(bitmap),
                        exportOptions.copy(quality = 100),
                    )
                    com.knucklescan.app.print.DocPrinter.printPdf(context, doc.name, pdf)
                }
            } catch (e: Exception) {
                libraryNotice = "Print failed: ${e.message}"
            } finally {
                printing = false
            }
        }
    }

    /** Renders saved PDF pages to bitmaps, capped for phone memory. */
    fun renderPdfForModify(doc: DocMeta): List<android.graphics.Bitmap> {
        val out = ArrayList<android.graphics.Bitmap>()
        val fd = context.contentResolver.openFileDescriptor(Uri.parse(doc.uri), "r")
            ?: throw IllegalStateException("Cannot read file")
        try {
            val renderer = android.graphics.pdf.PdfRenderer(fd)
            try {
                val count = renderer.pageCount.coerceAtMost(50)
                for (i in 0 until count) {
                    val page = renderer.openPage(i)
                    try {
                        val scale =
                            (2000f / maxOf(page.width, page.height)).coerceAtMost(1f)
                        val w = (page.width * scale).toInt().coerceAtLeast(1)
                        val h = (page.height * scale).toInt().coerceAtLeast(1)
                        val bmp = android.graphics.Bitmap.createBitmap(
                            w, h, android.graphics.Bitmap.Config.ARGB_8888,
                        )
                        bmp.eraseColor(0xFFFFFFFF.toInt())
                        page.render(
                            bmp, null, null,
                            android.graphics.pdf.PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY,
                        )
                        out += bmp
                    } finally {
                        page.close()
                    }
                }
            } finally {
                renderer.close()
            }
        } finally {
            fd.close()
        }
        if (out.isEmpty()) throw IllegalStateException("Empty document")
        return out
    }

    /**
     * Reopens a saved library document as editable batch pages: each PDF
     * page (or image) is rasterized and appended to the batch as a
     * full-frame page, so adjust, filter, rotate, and slice all apply.
     */
    fun modifyDoc(id: Long) {
        val doc = docs.firstOrNull { it.id == id } ?: return
        if (capturing) return
        capturing = true
        scope.launch {
            try {
                val bitmaps = withContext(Dispatchers.IO) {
                    if (doc.isPdf) {
                        renderPdfForModify(doc)
                    } else {
                        val bytes = context.contentResolver
                            .openInputStream(Uri.parse(doc.uri))?.use { it.readBytes() }
                            ?: throw IllegalStateException("Cannot read file")
                        listOf(
                            android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                                ?: throw IllegalStateException("Cannot decode image"),
                        )
                    }
                }
                try {
                    val taken = batch.pages.map { it.id }.toSet()
                    var nextId = System.currentTimeMillis()
                    val metas = withContext(Dispatchers.IO) {
                        bitmaps.map { bmp ->
                            while (nextId in taken) nextId++
                            val useId = nextId++
                            val pageBytes = java.io.ByteArrayOutputStream().use { bos ->
                                bmp.compress(android.graphics.Bitmap.CompressFormat.JPEG, 100, bos)
                                bos.toByteArray()
                            }
                            val fileName = pageStore.savePage(useId, pageBytes, false)
                            val sourceBytes = java.io.ByteArrayOutputStream().use { bos ->
                                bmp.compress(android.graphics.Bitmap.CompressFormat.JPEG, 90, bos)
                                bos.toByteArray()
                            }
                            val sourceName = pageStore.saveSource(useId, sourceBytes)
                            PageMeta(
                                useId, fileName, sourceName, "COLOR", "COLOR", 0, null,
                                false, true, docType = DocType.DOCUMENT.name,
                            )
                        }
                    }
                    metas.forEach { batch = batch.add(it) }
                    tab = Tab.Pages
                } finally {
                    bitmaps.forEach { it.recycle() }
                }
            } catch (e: Exception) {
                libraryNotice = "Modify failed: ${e.message}"
            } finally {
                capturing = false
            }
        }
    }

    /** Auto-sends fresh exports when the remote switch is on. */
    suspend fun autoSendRemote(exported: List<DocMeta>) = withContext(Dispatchers.IO) {
        if (!remote.autoSend) return@withContext
        var anySent = false
        var anyFailed = false
        for (doc in exported) {
            try {
                val bytes = context.contentResolver.openInputStream(Uri.parse(doc.uri))?.use { it.readBytes() }
                    ?: continue
                val mime = if (doc.isPdf) "application/pdf" else "image/jpeg"
                val failed = remoteStore.upload(remote, doc.name, bytes, mime)
                if (failed == null) anySent = true else anyFailed = true
                withContext(Dispatchers.Main) {
                    libraryNotice = failed ?: "Sent ${doc.name}"
                }
            } catch (_: Exception) {
                anyFailed = true
            }
        }
        if (anySent || anyFailed) {
            val fresh = remoteStore.load()
            withContext(Dispatchers.Main) {
                remote = fresh
                syncDirty = anyFailed
            }
        }
    }

    /** Enables or downloads an OCR language, then re-initializes Tesseract. */
    fun toggleOcrLang(code: String) {
        if (downloadingLang != null) return
        langError = null
        if (code in ocrLangs) {
            if (ocrLangs.size == 1) return
            ocrLangs = ocrLangs - code
            settingsStore.ocrLangs = ocrLangs
            return
        }
        if (langStore.downloaded(code)) {
            ocrLangs = ocrLangs + code
            settingsStore.ocrLangs = ocrLangs
            return
        }
        downloadingLang = code
        scope.launch {
            try {
                if (langStore.download(code)) {
                    ocrLangs = ocrLangs + code
                    settingsStore.ocrLangs = ocrLangs
                } else {
                    langError = "Download failed — check connection and retry"
                }
            } finally {
                downloadingLang = null
            }
        }
    }

    /** Runs automation rules over freshly exported documents, on-device. */
    suspend fun applyRules(exported: List<DocMeta>) = withContext(Dispatchers.IO) {
        val active = rulesStore.list()
        if (active.isEmpty()) return@withContext
        var changed = false
        for (doc in exported) {
            val haystack = listOf(doc.name, doc.tags.joinToString(" "), doc.ocrText).joinToString(" ")
            for (rule in active) {
                if (rule.receiptsOnly && !isReceiptLike(haystack)) continue
                if (rule.keyword.isNotBlank() && !haystack.contains(rule.keyword, ignoreCase = true)) {
                    continue
                }
                if (rule.autoTag.isNotBlank() && rule.autoTag !in doc.tags) {
                    libraryStore.addTags(doc.id, listOf(rule.autoTag))
                    changed = true
                }
                if (rule.folderId != null && doc.folderId != rule.folderId) {
                    libraryStore.moveDoc(doc.id, rule.folderId)
                    changed = true
                }
            }
        }
        if (changed) refreshLibrary()
    }

    // Set once the stored batch has loaded: the persist effect below must
    // never write the initial empty batch over it (the two effects race on
    // every cold start, which wiped scans on reopen).
    var batchLoaded by remember { mutableStateOf(false) }
    val persistMutex = remember { Mutex() }

    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) {
            try {
                segmenter.initialize()
            } catch (_: Exception) {
            }
        }
        val stored = batchStore.load()
        batch = BatchState(pages = stored)
        withContext(Dispatchers.IO) {
            pageStore.prune(
                stored.map { it.fileName }.toSet(),
                stored.map { it.sourceName }.toSet(),
            )
        }
        batchLoaded = true
    }

    // (Re)initializes OCR whenever the enabled language set changes.
    LaunchedEffect(ocrLangs) {
        withContext(Dispatchers.IO) {
            try {
                tessOcr.ensureInit(ocrLangs.sorted())
            } catch (_: Exception) {
            }
        }
    }

    // Warms up the meaning embedder once; search stays keyword-only until ready.
    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) {
            try {
                semanticEmbedder.ensureInit()
            } catch (_: Exception) {
            }
        }
    }

    // Ranks library documents by meaning for the current query.
    LaunchedEffect(libraryQuery, docs) {
        val q = libraryQuery.trim()
        if (q.length < 3) {
            semanticHits = emptyList()
            return@LaunchedEffect
        }
        semanticHits = withContext(Dispatchers.Default) {
            try {
                val vector = semanticEmbedder.embed(q) ?: return@withContext emptyList()
                semanticIndex.rank(vector)
                    .mapNotNull { (id, _) -> docs.firstOrNull { it.id == id } }
            } catch (_: Exception) {
                emptyList()
            }
        }
    }

    // Persist the batch on every change so pages survive process death.
    // Gated on load (never persist the initial empty batch) and serialized
    // so a cancelled-then-rerun effect cannot land writes out of order.
    LaunchedEffect(batch.pages, batchLoaded) {
        if (!batchLoaded) return@LaunchedEffect
        persistMutex.withLock {
            batchStore.save(batch.pages)
        }
    }

    // Names the export from the template when exporting opens; the OCR
    // suggestion stays available as a one-tap override.
    LaunchedEffect(exporting) {
        if (!exporting) {
            nameSuggestion = null
            return@LaunchedEffect
        }
        val now = java.util.Calendar.getInstance()
        val firstType = batch.pages.firstOrNull()?.let { meta ->
            try {
                com.knucklescan.scanner.DocType.valueOf(meta.docType).label()
            } catch (_: IllegalArgumentException) {
                "Document"
            }
        } ?: "Document"
        exportOptions = exportOptions.copy(
            fileName = com.knucklescan.scanner.intel.renderName(
                settingsStore.nameTemplate,
                firstType,
                now.get(java.util.Calendar.YEAR),
                now.get(java.util.Calendar.MONTH) + 1,
                now.get(java.util.Calendar.DAY_OF_MONTH),
                now.get(java.util.Calendar.HOUR_OF_DAY),
                now.get(java.util.Calendar.MINUTE),
            ),
        )
        nameSuggestion = withContext(Dispatchers.IO) {
            try {
                val first = batch.pages.firstOrNull() ?: return@withContext null
                val bytes = pageStore.loadPageBytes(first.fileName)
                val bitmap = android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                    ?: return@withContext null
                val words = tessOcr.recognize(bitmap)
                bitmap.recycle()
                val stamp = java.text.SimpleDateFormat("yyyyMMdd", java.util.Locale.getDefault())
                    .format(java.util.Date())
                suggestName(words.joinToString(" ") { it.text }, stamp)
                    .takeIf { it != "scan-$stamp" }
            } catch (_: Exception) {
                null
            }
        }
    }

    LaunchedEffect(tab) {
        if (tab == Tab.Library) refreshLibrary()
    }

    // Source camera frame for the crop screen, decoded off the main thread.
    // The stored quad is normalized to this frame, so handles line up.
    LaunchedEffect(croppingId) {
        cropBitmap?.recycle()
        cropBitmap = null
        val meta = batch.pages.firstOrNull { it.id == croppingId }
        if (meta != null) {
            cropBitmap = withContext(Dispatchers.IO) {
                try {
                    val bytes = pageStore.loadSourceBytes(meta.sourceName)
                    android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                } catch (_: Exception) {
                    null
                }
            }
        }
    }

    // Decodes the processed page file for the slice editor, off the main thread.
    LaunchedEffect(slicingId) {
        sliceBitmap?.recycle()
        sliceBitmap = null
        val meta = batch.pages.firstOrNull { it.id == slicingId }
        if (meta != null) {
            sliceBitmap = withContext(Dispatchers.IO) {
                try {
                    val bytes = pageStore.loadPageBytes(meta.fileName)
                    android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                } catch (_: Exception) {
                    null
                }
            }
            if (sliceBitmap == null) sliceNotice = "Slice failed: page missing"
        }
    }

    // Decodes one processed page for the preview pager, off the main thread.
    suspend fun loadPreviewBitmap(meta: com.knucklescan.app.data.PageMeta): android.graphics.Bitmap? =
        withContext(Dispatchers.IO) {
            try {
                val bytes = pageStore.loadPageBytes(meta.fileName)
                android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
            } catch (_: Exception) {
                null
            }
        }

    /** Downsampled page bitmap for the batch grid; full pixels stay on disk. */
    suspend fun loadThumbBitmap(
        meta: com.knucklescan.app.data.PageMeta,
        maxDim: Int = 512,
    ): android.graphics.Bitmap? =
        withContext(Dispatchers.IO) {
            try {
                val bytes = pageStore.loadPageBytes(meta.fileName)
                val bounds = android.graphics.BitmapFactory.Options().apply {
                    inJustDecodeBounds = true
                }
                android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
                var sample = 1
                while ((bounds.outWidth / sample) > maxDim ||
                    (bounds.outHeight / sample) > maxDim
                ) {
                    sample *= 2
                }
                val opts = android.graphics.BitmapFactory.Options().apply {
                    inSampleSize = sample
                }
                android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
            } catch (_: Exception) {
                null
            }
        }

    // Live detection overlay while the Scan tab is visible. The stabilizer
    // only lets a quad through after 3 steady frames, so flicker never draws.
    LaunchedEffect(hasPermission, tab) {
        liveQuad = null
        stabilizer.reset()
        if (!hasPermission || tab != Tab.Scan) return@LaunchedEffect
        camera.analyze(bgExecutor, 800L) { image ->
            val proxyW = image.width
            val proxyH = image.height
            val rotation = image.imageInfo.rotationDegrees
            // Overlay aspect in display orientation; detection below runs in sensor space.
            frameAspect = if (rotation % 180 == 0) {
                proxyW.toFloat() / proxyH.toFloat()
            } else {
                proxyH.toFloat() / proxyW.toFloat()
            }
            scope.launch(Dispatchers.Default) {
                if (!liveMutex.tryLock()) {
                    image.close()
                    return@launch
                }
                try {
                    // CameraX conversion, sensor orientation; the quad is rotated
                    // into display orientation afterwards, mirroring upstream.
                    val bitmap = image.toBitmap()
                    val segmentation = try {
                        segmenter.runSegmentation(bitmap)?.segmentation
                    } catch (_: Exception) {
                        null
                    } finally {
                        bitmap.recycle()
                    }
                    val quad = try {
                        segmentation?.let { seg ->
                            detectDocumentQuad(seg, ImageSize(proxyW, proxyH), Mode.LIVE_ANALYSIS)
                                ?.toDisplayNormalized(seg.width, seg.height, rotation)
                        }
                    } catch (_: Exception) {
                        null
                    }
                    if (quad != null) {
                        android.util.Log.i(
                            "LiveDetect",
                            "raw proxy=${proxyW}x${proxyH} rot=$rotation quad=$quad",
                        )
                    }
                    liveQuad = stabilizer.update(quad)
                } finally {
                    liveMutex.unlock()
                    image.close()
                }
            }
        }
    }

    DisposableEffect(lifecycleOwner) {
        onDispose { camera.clearAnalyzer() }
    }

    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri == null || capturing) return@rememberLauncherForActivityResult
        capturing = true
        notice = null
        scope.launch {
            var bitmap: android.graphics.Bitmap? = null
            try {
                bitmap = withContext(Dispatchers.IO) { decodeImport(context, uri) }
                if (bitmap == null) {
                    notice = "Import failed: unreadable image"
                } else {
                    val metas = flow.processCapture(
                        bitmap, mode, System.currentTimeMillis(), docType, bookSpread,
                    )
                    metas.forEach { batch = batch.add(it) }
                    notice = if (metas.size > 1) {
                        "${metas.size} pages saved — keep scanning"
                    } else {
                        "Page ${batch.count} saved — keep scanning"
                    }
                }
            } catch (e: Exception) {
                notice = "Import failed: ${e.message}"
            } finally {
                bitmap?.recycle()
                capturing = false
            }
        }
    }

    /** Rotates one page 90 degrees clockwise via re-extraction. */
    fun rotatePage(id: Long) {
        val meta = batch.pages.firstOrNull { it.id == id } ?: return
        val quad = meta.toQuad() ?: fullFrameQuad()
        if (capturing) return
        capturing = true
        scope.launch {
            try {
                val updated = flow.reprocess(
                    meta.copy(rotation = (meta.rotation + 90) % 360),
                    quad,
                )
                batch = batch.update(id) { updated }
                previewRefresh++
            } catch (e: Exception) {
                notice = "Rotate failed: ${e.message}"
            } finally {
                capturing = false
            }
        }
    }

    /** Re-extracts one page in the chosen enhancement mode. */
    fun setPageFilter(id: Long, next: ColorMode) {
        val meta = batch.pages.firstOrNull { it.id == id } ?: return
        if (meta.colorMode() == next) return
        val quad = meta.toQuad() ?: fullFrameQuad()
        if (capturing) return
        capturing = true
        scope.launch {
            try {
                val updated = flow.reprocess(meta.copy(colorMode = next.name), quad)
                batch = batch.update(id) { updated }
                previewRefresh++
            } catch (e: Exception) {
                notice = "Filter failed: ${e.message}"
            } finally {
                capturing = false
            }
        }
    }

    /** Toggles automatic text-line deskew for one page and re-extracts it. */
    fun toggleDeskew(id: Long) {
        val meta = batch.pages.firstOrNull { it.id == id } ?: return
        val quad = meta.toQuad() ?: fullFrameQuad()
        if (capturing) return
        capturing = true
        scope.launch {
            try {
                val updated = flow.reprocess(meta.copy(deskew = !meta.deskew), quad)
                batch = batch.update(id) { updated }
                previewRefresh++
            } catch (e: Exception) {
                previewNotice = "Deskew failed: ${e.message}"
            } finally {
                capturing = false
            }
        }
    }

    /**
     * Slices one page into two along a vertical (left/right) or horizontal
     * (top/bottom) cut. The halves are already-processed pixels, so each new
     * page keeps the look with a full-frame quad and a neutral document type
     * instead of stacking another enhancement pass on reprocess.
     */
    fun slicePage(id: Long, vertical: Boolean, ratio: Float) {
        val meta = batch.pages.firstOrNull { it.id == id } ?: return
        if (capturing) return
        capturing = true
        sliceNotice = null
        scope.launch {
            try {
                val bytes = withContext(Dispatchers.IO) { pageStore.loadPageBytes(meta.fileName) }
                val src = android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                    ?: throw IllegalStateException("Page missing")
                try {
                    val cut = ratio.coerceIn(0.15f, 0.85f)
                    val (firstBmp, secondBmp) = if (vertical) {
                        val x = (src.width * cut).toInt().coerceIn(8, src.width - 8)
                        android.graphics.Bitmap.createBitmap(src, 0, 0, x, src.height) to
                            android.graphics.Bitmap.createBitmap(src, x, 0, src.width - x, src.height)
                    } else {
                        val y = (src.height * cut).toInt().coerceIn(8, src.height - 8)
                        android.graphics.Bitmap.createBitmap(src, 0, 0, src.width, y) to
                            android.graphics.Bitmap.createBitmap(src, 0, y, src.width, src.height - y)
                    }
                    try {
                        val taken = batch.pages.map { it.id }.toSet()
                        var firstId = System.currentTimeMillis()
                        while (firstId in taken) firstId++
                        var secondId = firstId + 1
                        while (secondId in taken) secondId++
                        // Pages always stay lossless; sources match capture at 90.
                        suspend fun saveHalf(bmp: android.graphics.Bitmap, newId: Long): PageMeta =
                            withContext(Dispatchers.IO) {
                                val pageBytes = java.io.ByteArrayOutputStream().use { bos ->
                                    if (meta.png) {
                                        bmp.compress(
                                            android.graphics.Bitmap.CompressFormat.PNG,
                                            100,
                                            bos,
                                        )
                                    } else {
                                        bmp.compress(
                                            android.graphics.Bitmap.CompressFormat.JPEG,
                                            100,
                                            bos,
                                        )
                                    }
                                    bos.toByteArray()
                                }
                                val fileName = pageStore.savePage(newId, pageBytes, meta.png)
                                val sourceBytes = java.io.ByteArrayOutputStream().use { bos ->
                                    bmp.compress(
                                        android.graphics.Bitmap.CompressFormat.JPEG,
                                        90,
                                        bos,
                                    )
                                    bos.toByteArray()
                                }
                                val sourceName = pageStore.saveSource(newId, sourceBytes)
                                PageMeta(
                                    newId,
                                    fileName,
                                    sourceName,
                                    meta.colorMode,
                                    meta.autoMode,
                                    0,
                                    null,
                                    meta.png,
                                    meta.deskew,
                                    docType = DocType.DOCUMENT.name,
                                )
                            }
                        val first = saveHalf(firstBmp, firstId)
                        val second = saveHalf(secondBmp, secondId)
                        withContext(Dispatchers.IO) { pageStore.delete(meta) }
                        batch = batch.slice(id, first, second)
                        slicingId = null
                        previewId = first.id
                        previewRefresh++
                    } finally {
                        firstBmp.recycle()
                        secondBmp.recycle()
                    }
                } finally {
                    src.recycle()
                }
            } catch (e: Exception) {
                sliceNotice = "Slice failed: ${e.message}"
            } finally {
                capturing = false
            }
        }
    }

    /** Applies one enhancement to every page in the batch, skipping matches. */
    fun setAllFilters(next: ColorMode) {
        if (capturing || batch.pages.isEmpty()) return
        capturing = true
        scope.launch {
            try {
                for (meta in batch.pages) {
                    if (meta.colorMode() == next) continue
                    val quad = meta.toQuad() ?: fullFrameQuad()
                    val updated = flow.reprocess(meta.copy(colorMode = next.name), quad)
                    batch = batch.update(meta.id) { updated }
                }
                previewRefresh++
            } catch (e: Exception) {
                notice = "Filter failed: ${e.message}"
            } finally {
                capturing = false
            }
        }
    }

    /** Merges every PDF in a folder into one document, in name order. */
    fun mergeFolder(folderId: Long) {
        if (saving) return
        saving = true
        libraryNotice = null
        scope.launch {
            try {
                val pdfs = docs.filter { it.folderId == folderId && it.isPdf }.sortedBy { it.name }
                if (pdfs.size < 2) throw IllegalStateException("Need at least two PDFs in the folder")
                val rendered = withContext(Dispatchers.IO) {
                    pdfs.flatMap { PdfTools.renderAll(context, Uri.parse(it.uri)) }
                }
                if (rendered.isEmpty()) throw IllegalStateException("No pages rendered")
                val name = folders.firstOrNull { it.id == folderId }?.name ?: "merged"
                exporter.exportRendered(rendered, "$name-merged", exportOptions.copy(format = ExportFormat.PDF))
                libraryNotice = "Merged ${pdfs.size} PDFs"
                refreshLibrary()
            } catch (e: Exception) {
                libraryNotice = "Merge failed: ${e.message}"
            } finally {
                saving = false
            }
        }
    }

    /** Extracts 1-based page ranges from a PDF into a new document. */
    fun splitDoc(id: Long, spec: String) {
        if (saving) return
        saving = true
        libraryNotice = null
        scope.launch {
            try {
                val doc = docs.firstOrNull { it.id == id && it.isPdf }
                    ?: throw IllegalStateException("Document not found")
                val total = withContext(Dispatchers.IO) {
                    PdfTools.openPageCount(context, Uri.parse(doc.uri))
                } ?: throw IllegalStateException("Cannot read PDF")
                val wanted = parsePageRanges(spec, total)
                    ?: throw IllegalStateException("Use pages like 1-3,5 (1-$total)")
                val rendered = withContext(Dispatchers.IO) {
                    PdfTools.renderAll(context, Uri.parse(doc.uri))
                }
                val picked = wanted.mapNotNull { rendered.getOrNull(it) }
                rendered.filterNot { it in picked.toSet() }.forEach { it.recycle() }
                if (picked.isEmpty()) throw IllegalStateException("No pages rendered")
                exporter.exportRendered(picked, "${doc.name.substringBeforeLast('.')}-split", exportOptions.copy(format = ExportFormat.PDF))
                libraryNotice = "Split out ${picked.size} pages"
                refreshLibrary()
            } catch (e: Exception) {
                libraryNotice = "Split failed: ${e.message}"
            } finally {
                saving = false
            }
        }
    }

    /** Renders normalized signature strokes onto a transparent 900x300 card. */
    fun renderSignature(strokes: List<List<InkPoint>>): android.graphics.Bitmap {
        val bitmap = android.graphics.Bitmap.createBitmap(900, 300, android.graphics.Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(bitmap)
        val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            style = android.graphics.Paint.Style.STROKE
            strokeJoin = android.graphics.Paint.Join.ROUND
            strokeCap = android.graphics.Paint.Cap.ROUND
            strokeWidth = 9f
            color = android.graphics.Color.BLACK
        }
        for (stroke in strokes) {
            val path = android.graphics.Path()
            path.moveTo(stroke[0].x * 900f, stroke[0].y * 300f)
            stroke.drop(1).forEach { path.lineTo(it.x * 900f, it.y * 300f) }
            canvas.drawPath(path, paint)
        }
        return bitmap
    }

    /** Burns freehand strokes (and an optional fresh signature stamp) into a page. */
    fun saveAnnotations(
        meta: PageMeta,
        strokes: List<InkStroke>,
        sig: List<List<InkPoint>>?,
        stamp: SigStamp?,
    ) {
        if (capturing) return
        capturing = true
        previewNotice = null
        scope.launch(Dispatchers.IO) {
            try {
                val bytes = pageStore.loadPageBytes(meta.fileName)
                val base = android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                    ?: throw IllegalStateException("Decode failed for ${meta.fileName}")
                val out = base.copy(android.graphics.Bitmap.Config.ARGB_8888, true)
                base.recycle()
                val canvas = android.graphics.Canvas(out)
                val penW = (out.width / 300f).coerceAtLeast(3f)
                for (stroke in strokes.filter { it.isValid }) {
                    val paint = android.graphics.Paint(
                        android.graphics.Paint.ANTI_ALIAS_FLAG,
                    ).apply {
                        style = android.graphics.Paint.Style.STROKE
                        strokeJoin = android.graphics.Paint.Join.ROUND
                        strokeCap = android.graphics.Paint.Cap.ROUND
                        strokeWidth = if (stroke.highlight) penW * 7f else penW
                        color = if (stroke.highlight) {
                            android.graphics.Color.argb(
                                110,
                                android.graphics.Color.red(stroke.color),
                                android.graphics.Color.green(stroke.color),
                                android.graphics.Color.blue(stroke.color),
                            )
                        } else {
                            stroke.color
                        }
                    }
                    val path = android.graphics.Path()
                    path.moveTo(stroke.points[0].x, stroke.points[0].y)
                    stroke.points.drop(1).forEach { path.lineTo(it.x, it.y) }
                    canvas.drawPath(path, paint)
                }
                val sigStrokes = sig?.filter { it.size >= 2 }.orEmpty()
                if (sigStrokes.isNotEmpty()) {
                    val sigBitmap = renderSignature(sigStrokes)
                    signatureStore.save(sigBitmap)
                    val placed = stamp ?: defaultSigStamp(out.width.toFloat(), out.height.toFloat())
                    val r = sigRectPx(out.width.toFloat(), out.height.toFloat(), placed)
                    val dst = android.graphics.RectF(r[0], r[1], r[2], r[3])
                    canvas.drawBitmap(sigBitmap, null, dst, null)
                    sigBitmap.recycle()
                }
                val jpeg = java.io.ByteArrayOutputStream().use { bos ->
                    out.compress(android.graphics.Bitmap.CompressFormat.JPEG, 92, bos)
                    bos.toByteArray()
                }
                out.recycle()
                pageStore.overwritePage(meta.fileName, jpeg)
                previewRefresh++
            } catch (e: Exception) {
                previewNotice = "Annotate failed: ${e.message}"
            } finally {
                capturing = false
            }
        }
    }

    /** Spot cleanup: covers brushed marks with the picked color, on-device. */
    fun cleanPage(meta: PageMeta, strokes: List<InkStroke>, alpha: Float) {
        if (capturing || strokes.isEmpty()) return
        capturing = true
        scope.launch(Dispatchers.IO) {
            try {
                val bytes = pageStore.loadPageBytes(meta.fileName)
                val base = android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                    ?: throw IllegalStateException("Page missing")
                val out = base.copy(android.graphics.Bitmap.Config.ARGB_8888, true)
                base.recycle()
                val canvas = android.graphics.Canvas(out)
                val width = highlightWidth(out.width)
                for (stroke in strokes.filter { it.points.isNotEmpty() }) {
                    val paint = android.graphics.Paint(
                        android.graphics.Paint.ANTI_ALIAS_FLAG,
                    ).apply {
                        style = android.graphics.Paint.Style.STROKE
                        strokeJoin = android.graphics.Paint.Join.ROUND
                        strokeCap = android.graphics.Paint.Cap.ROUND
                        strokeWidth = width
                        color = stroke.color
                        this.alpha = (alpha.coerceIn(0f, 1f) * 255f).toInt()
                    }
                    if (stroke.points.size == 1) {
                        val p = stroke.points.first()
                        canvas.drawCircle(p.x, p.y, width / 2f, paint)
                    } else {
                        val path = android.graphics.Path()
                        path.moveTo(stroke.points.first().x, stroke.points.first().y)
                        for (point in stroke.points.drop(1)) {
                            path.lineTo(point.x, point.y)
                        }
                        canvas.drawPath(path, paint)
                    }
                }
                val jpeg = java.io.ByteArrayOutputStream()
                out.compress(android.graphics.Bitmap.CompressFormat.JPEG, 92, jpeg)
                out.recycle()
                pageStore.overwritePage(meta.fileName, jpeg.toByteArray())
                previewRefresh++
            } catch (e: Exception) {
                previewNotice = "Cleanup failed: ${e.message}"
            } finally {
                capturing = false
            }
        }
    }

    fun capture() {
        if (capturing) return
        autoArmed = false
        capturing = true
        notice = null
        camera.takePhoto(
            mainExecutor,
            onPhoto = { bitmap ->
                scope.launch {
                    try {
                        val metas = flow.processCapture(
                            bitmap, mode, System.currentTimeMillis(), docType, bookSpread,
                        )
                        metas.forEach { batch = batch.add(it) }
                        // Keep scanning like a batch scanner: stay on the
                        // viewfinder and let the count badge track progress.
                        notice = "Page ${batch.count} saved"
                    } catch (e: Exception) {
                        notice = "Capture failed: ${e.message}"
                    } finally {
                        bitmap.recycle()
                        capturing = false
                    }
                }
            },
            onError = { e ->
                notice = "Capture failed: ${e.message}"
                capturing = false
            },
        )
    }

    // Auto-shutter: a document held in view for 2.5s captures itself.
    // Any capture disarms until the frame loses the document and finds it
    // again, so one steady hold never bursts into duplicates.
    val quadPresent = liveQuad != null
    LaunchedEffect(quadPresent, tab, croppingId, previewId, exporting, capturing) {
        if (!quadPresent || !autoArmed || tab != Tab.Scan || croppingId != null ||
            previewId != null || exporting || capturing
        ) {
            return@LaunchedEffect
        }
        delay(AUTO_CAPTURE_MS)
        if (autoArmed && liveQuad != null && tab == Tab.Scan && !capturing &&
            croppingId == null && previewId == null && !exporting
        ) {
            autoArmed = false
            capture()
        }
    }
    LaunchedEffect(quadPresent, tab) {
        if (!quadPresent || tab != Tab.Scan) autoArmed = true
    }

    // Volume keys capture only on a bare viewfinder, never over crop,
    // preview, export, or settings.
    val activity = remember(context) { context as? MainActivity }
    LaunchedEffect(tab, croppingId, previewId, exporting) {
        activity?.onVolumeCapture = {
            if (tab == Tab.Scan && croppingId == null && previewId == null && !exporting) {
                capture()
                true
            } else {
                false
            }
        }
    }

    // Full-screen steps own the display: no tab bar over crop, preview,
    // export, or settings.
    val fullscreen = croppingId != null || previewId != null || exporting || showSettings || showRules ||
        diffIds != null || translationDoc != null || showRemote || summaryDoc != null || slicingId != null
    Scaffold(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            if (!fullscreen) {
                NavigationBar(containerColor = MaterialTheme.colorScheme.background) {
                Tab.entries.forEach { entry ->
                    NavigationBarItem(
                        selected = tab == entry && croppingId == null && previewId == null && !exporting && !showSettings,
                        onClick = {
                            tab = entry
                            croppingId = null
                            previewId = null
                            exporting = false
                            showSettings = false
                        },
                        icon = {
                            Box(Modifier.rotate(contentRotation)) {
                                Icon(entry.icon, contentDescription = entry.label)
                            }
                        },
                        label = if (upright) {
                            { Text(entry.label) }
                        } else {
                            null
                        },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = MaterialTheme.colorScheme.onPrimary,
                            selectedTextColor = MaterialTheme.colorScheme.onBackground,
                            indicatorColor = MaterialTheme.colorScheme.primary,
                            unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        ),
                    )
                }
            }
            }
        },
    ) { padding ->
        val screenModifier = Modifier.padding(padding)
        val cropping = batch.pages.firstOrNull { it.id == croppingId }
        val previewing = batch.pages.firstOrNull { it.id == previewId }
        val slicing = batch.pages.firstOrNull { it.id == slicingId }
        when {
            summaryDoc != null -> TranslationScreen(
                title = summaryDoc?.first ?: "Summary",
                subtitle = "Extractive summary · top sentences",
                translated = summaryDoc?.second?.joinToString("\n\n") { "• $it" },
                error = null,
                busy = false,
                onBack = { summaryDoc = null },
                modifier = screenModifier,
            )
            showRemote -> RemoteScreen(
                config = remote,
                busy = remoteBusy,
                result = remoteResult,
                status = syncStatus,
                files = remoteFiles,
                filesBusy = remoteFilesBusy,
                onRefreshFiles = ::refreshRemoteFiles,
                onSave = {
                    remoteStore.save(it)
                    remote = if (it.endpoint == remote.endpoint &&
                        it.bucket == remote.bucket &&
                        it.username == remote.username
                    ) {
                        it.copy(lastSyncMs = remote.lastSyncMs)
                    } else {
                        it
                    }
                    syncDirty = false
                    remoteResult = "Saved"
                    refreshRemoteFiles()
                },
                onTest = {
                    if (remoteBusy) return@RemoteScreen
                    remoteBusy = true
                    remoteResult = null
                    scope.launch {
                        val failed = remoteStore.test(remote)
                        remoteResult = failed ?: "Connection works"
                        remote = remoteStore.load()
                        syncDirty = failed != null
                        remoteBusy = false
                        if (failed == null) refreshRemoteFiles()
                    }
                },
                onBack = { showRemote = false },
                modifier = screenModifier,
            )
            translationDoc != null -> TranslationScreen(
                title = translationDoc?.name ?: "Translation",
                subtitle = translationSubtitle,
                translated = translationText,
                error = translationError,
                busy = translationBusy,
                onBack = {
                    translationDoc = null
                    translationText = null
                    translationError = null
                },
                modifier = screenModifier,
            )
            diffIds != null -> {
                val pair = diffIds
                val a = docs.firstOrNull { it.id == pair?.first }
                val b = docs.firstOrNull { it.id == pair?.second }
                if (a != null && b != null) {
                    val changes = remember(a.id, b.id) { diffWords(a.ocrText, b.ocrText) }
                    DiffScreen(
                        aName = a.name,
                        bName = b.name,
                        changes = changes,
                        onBack = { diffIds = null },
                        modifier = screenModifier,
                    )
                } else {
                    LaunchedEffect(Unit) { diffIds = null }
                }
            }
            showRules -> RulesScreen(
                rules = rules,
                folders = folders,
                onAdd = { name, keyword, autoTag, folderId, receiptsOnly ->
                    scope.launch(Dispatchers.IO) {
                        rulesStore.add(
                            Rule(
                                id = 0,
                                name = name,
                                keyword = keyword,
                                autoTag = autoTag,
                                folderId = folderId,
                                receiptsOnly = receiptsOnly,
                            ),
                        )
                        refreshLibrary()
                    }
                },
                onDelete = { id ->
                    scope.launch(Dispatchers.IO) {
                        rulesStore.remove(id)
                        refreshLibrary()
                    }
                },
                onBack = { showRules = false },
                modifier = screenModifier,
            )
            showSettings -> SettingsScreen(
                defaultMode = mode,
                ocrEnabled = exportOptions.ocrEnabled,
                ocrLangs = ocrLangs,
                downloadingLang = downloadingLang,
                langError = langError,
                nameTemplate = nameTemplate,
                onNameTemplateChange = {
                    nameTemplate = it
                    settingsStore.nameTemplate = it
                },
                onToggleLang = { toggleOcrLang(it) },
                onModeChange = {
                    mode = it
                    settingsStore.defaultColorMode = it
                },
                onOcrChange = {
                    exportOptions = exportOptions.copy(ocrEnabled = it)
                    settingsStore.ocrEnabled = it
                },
                onBack = { showSettings = false },
                modifier = screenModifier,
            )
            exporting -> ExportScreen(
                options = exportOptions,
                pageCount = batch.count,
                saving = saving,
                error = exportError,
                printing = printing,
                suggestion = nameSuggestion,
                onUseSuggestion = {
                    nameSuggestion?.let { exportOptions = exportOptions.copy(fileName = it) }
                },
                onChange = { exportOptions = it },
                onSave = {
                    if (saving) return@ExportScreen
                    saving = true
                    exportError = null
                    scope.launch {
                        try {
                            val exported = exporter.export(batch.pages, exportOptions)
                            applyRules(exported)
                            val targetFolder = pendingFolderId
                            pendingFolderId = null
                            if (targetFolder != null && folders.any { it.id == targetFolder }) {
                                withContext(Dispatchers.IO) {
                                    exported.forEach { libraryStore.moveDoc(it.id, targetFolder) }
                                }
                                libraryNotice =
                                    "Saved to ${folders.first { it.id == targetFolder }.name}"
                            }
                            autoSendRemote(exported)
                            exporter.lastTargetNote?.let { note ->
                                libraryNotice =
                                    if (libraryNotice != null) "$libraryNotice · $note" else note
                            }
                            // The batch stays intact after export: pages are
                            // only removed by explicit delete, slice, or the
                            // Clear action, so scans survive export, close,
                            // and update.
                            exporting = false
                            refreshLibrary()
                            tab = Tab.Library
                        } catch (e: Exception) {
                            exportError = "Export failed: ${e.message}"
                        } finally {
                            saving = false
                        }
                    }
                },
                onPrint = { printBatch() },
                onCancel = { exporting = false },
                modifier = screenModifier,
            )
            cropping != null -> CropScreen(
                image = cropBitmap,
                initial = cropping.toQuad() ?: fullFrameQuad(),
                onApply = { quad, rotationAdd ->
                    val id = cropping.id
                    scope.launch {
                        try {
                            capturing = true
                            // View corners back into source pixels, rotation into the page.
                            var pts = listOf(quad.topLeft, quad.topRight, quad.bottomRight, quad.bottomLeft)
                            repeat((rotationAdd / 90).coerceIn(0, 3)) {
                                pts = pts.map { Point(it.y, 1.0 - it.x) }
                            }
                            val updated = flow.reprocess(
                                cropping.copy(rotation = (cropping.rotation + rotationAdd) % 360),
                                createQuad(pts),
                            )
                            batch = batch.update(id) { updated }
                            croppingId = null
                            previewId = id
                            previewRefresh++
                        } catch (e: Exception) {
                            notice = "Adjust failed: ${e.message}"
                        } finally {
                            capturing = false
                        }
                    }
                },
                onBack = {
                    // Back never deletes: the page stays in the batch.
                    croppingId = null
                },
                onRetake = {
                    val meta = cropping
                    scope.launch(Dispatchers.IO) { pageStore.delete(meta) }
                    batch = batch.remove(meta.id)
                    croppingId = null
                    tab = Tab.Scan
                },
                modifier = screenModifier,
            )
            slicing != null -> SliceScreen(
                bitmap = sliceBitmap,
                busy = capturing,
                notice = sliceNotice,
                onConfirm = { vertical, ratio -> slicePage(slicing.id, vertical, ratio) },
                onBack = { slicingId = null },
                modifier = screenModifier,
            )
            previewing != null -> PagePreviewScreen(
                pages = batch.pages.mapIndexed { i, meta ->
                    PreviewPage(
                        meta = meta,
                        title = "Page ${i + 1} of ${batch.count}",
                        subtitle = meta.describe(),
                        filter = meta.colorMode(),
                    )
                },
                index = batch.pages.indexOf(previewing).coerceAtLeast(0),
                version = previewRefresh,
                busy = capturing,
                notice = previewNotice,
                loadBitmap = ::loadPreviewBitmap,
                onIndexChange = { i ->
                    batch.pages.getOrNull(i)?.let { previewId = it.id }
                },
                onBack = { previewId = null },
                onAdjust = { meta ->
                    previewId = null
                    croppingId = meta.id
                },
                onRotate = { rotatePage(it.id) },
                onToggleDeskew = { toggleDeskew(it.id) },
                onFilter = { meta, mode -> setPageFilter(meta.id, mode) },
                onFilterAll = { setAllFilters(it) },
                onDelete = { meta ->
                    scope.launch(Dispatchers.IO) { pageStore.delete(meta) }
                    batch = batch.remove(meta.id)
                    previewId = null
                },
                onSaveAnnotations = { meta, strokes, sig, stamp -> saveAnnotations(meta, strokes, sig, stamp) },
                onClean = { meta, strokes, alpha -> cleanPage(meta, strokes, alpha) },
                modifier = screenModifier,
            )
            else -> when (tab) {
                Tab.Scan -> ScannerScreen(
                    pageCount = batch.count,
                    mode = mode,
                    quad = liveQuad,
                    frameAspect = frameAspect,
                    guides = guides,
                    torchOn = torchOn,
                    capturing = capturing,
                    notice = notice,
                    hasPermission = hasPermission,
                    onPermissionChange = { hasPermission = it },
                    onModeChange = { mode = it },
                    docType = docType,
                    onDocTypeChange = {
                        docType = it
                        settingsStore.defaultDocType = it
                        // Entering Book defaults to the 2-page spread; leaving clears it
                        // so other presets never split.
                        bookSpread = it == DocType.BOOK
                        it.defaultColorMode()?.let { preset ->
                            mode = preset
                            settingsStore.defaultColorMode = preset
                        }
                    },
                    bookSpread = bookSpread,
                    onBookSpreadChange = { bookSpread = it },
                    contentRotation = contentRotation,
                    sidewaysHeld = sidewaysHeld,
                    onCapture = ::capture,
                    onNext = { tab = Tab.Pages },
                    onFlip = {
                        camera.flip()
                        stabilizer.reset()
                        liveQuad = null
                    },
                    onTorch = {
                        torchOn = !torchOn
                        camera.setTorch(torchOn)
                    },
                    onGuides = { guides = !guides },
                    targetFolderName = pendingFolderId?.let { id ->
                        folders.firstOrNull { it.id == id }?.name
                    },
                    onImport = {
                        importLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                        )
                    },
                    cameraView = { viewModifier ->
                        AndroidView(
                            factory = { camera.newPreview(!sidewaysHeld) },
                            modifier = viewModifier,
                        )
                    },
                    modifier = screenModifier,
                )
                Tab.Pages -> PagesScreen(
                    pages = batch.pages,
                    loadThumb = ::loadThumbBitmap,
                    onSelect = { previewId = it },
                    onSlice = { slicingId = it },
                    onDelete = { id ->
                        batch.pages.firstOrNull { it.id == id }?.let { meta ->
                            scope.launch(Dispatchers.IO) { pageStore.delete(meta) }
                        }
                        batch = batch.remove(id)
                    },
                    onMove = { id, delta -> batch = batch.move(id, delta) },
                    onExport = { exporting = true },
                    onClear = {
                        batch.pages.forEach { meta ->
                            scope.launch(Dispatchers.IO) { pageStore.delete(meta) }
                        }
                        batch = batch.clear()
                    },
                    modifier = screenModifier,
                )
                Tab.Library -> LibraryScreen(
                    docs = docs.filter { it.id != trash?.id },
                    folders = folders,
                    currentFolderId = libraryFolderId,
                    query = libraryQuery,
                    filter = libraryFilter,
                    grid = libraryGrid,
                    onQueryChange = { libraryQuery = it },
                    onFilterChange = { libraryFilter = it },
                    searchScope = librarySearchScope,
                    onSearchScopeChange = { librarySearchScope = it },
                    datePreset = libraryDatePreset,
                    onDatePresetChange = { libraryDatePreset = it },
                    dateFromMs = libraryDateFrom,
                    dateToMs = libraryDateTo,
                    onDateRangeChange = { from, to ->
                        libraryDateFrom = from
                        libraryDateTo = to
                    },
                    onToggleView = {
                        libraryGrid = !libraryGrid
                        settingsStore.libraryGrid = libraryGrid
                    },
                    onOpenFolder = { libraryFolderId = it },
                    onNewFolder = { name ->
                        scope.launch(Dispatchers.IO) {
                            libraryStore.addFolder(name)
                            refreshLibrary()
                        }
                    },
                    onDeleteFolder = { id ->
                        scope.launch(Dispatchers.IO) {
                            libraryStore.deleteFolder(id)
                            refreshLibrary()
                        }
                        if (libraryFolderId == id) libraryFolderId = null
                    },
                    onOpen = { doc ->
                        val intent = Intent(Intent.ACTION_VIEW).apply {
                            setDataAndType(
                                Uri.parse(doc.uri),
                                if (doc.name.endsWith(".pdf")) "application/pdf" else "image/*",
                            )
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        context.startActivity(Intent.createChooser(intent, doc.name))
                    },
                    onDelete = { id ->
                        val old = trash
                        trash = docs.firstOrNull { it.id == id }
                        if (old != null && old.id != id) commitTrash(old)
                    },
                    related = semanticHits.filter { hit -> docs.any { it.id == hit.id } },
                    onToggleFavorite = { id ->
                        scope.launch(Dispatchers.IO) {
                            libraryStore.toggleFavorite(id)
                            refreshLibrary()
                        }
                    },
                    onMove = { id, folderId ->
                        scope.launch(Dispatchers.IO) {
                            libraryStore.moveDoc(id, folderId)
                            refreshLibrary()
                        }
                    },
                    onSetTags = { id, tags ->
                        scope.launch(Dispatchers.IO) {
                            libraryStore.setTags(id, tags)
                            refreshLibrary()
                        }
                    },
                    onRename = { id, name ->
                        scope.launch(Dispatchers.IO) {
                            if (!libraryStore.rename(id, name)) {
                                withContext(Dispatchers.Main) {
                                    libraryNotice = "Rename failed"
                                }
                            }
                            refreshLibrary()
                        }
                    },
                    onPrintDoc = { printDoc(it) },
                    onModify = { modifyDoc(it) },
                    onMergeFolder = { mergeFolder(it) },
                    onSplit = { id, spec -> splitDoc(id, spec) },
                    onCompare = { a, b -> diffIds = a to b },
                    onTranslate = { id, source, target -> translateDoc(id, source, target) },
                    onSendRemote = { sendRemote(it) },
                    onSummarize = { id ->
                        docs.firstOrNull { it.id == id }?.let { doc ->
                            summaryDoc = doc.name to summarize(doc.ocrText)
                        }
                    },
                    notice = libraryNotice,
                    showUndo = trash != null,
                    undoSecs = trashSecs,
                    onUndo = { trash = null },
                    onNewScan = {
                        pendingFolderId = libraryFolderId
                        tab = Tab.Scan
                    },
                    onRules = { showRules = true },
                    onSettings = { showSettings = true },
                    onBackup = { showRemote = true },
                    syncStatus = syncStatus,
                    modifier = screenModifier,
                )
            }
        }
    }

    DisposableEffect(lifecycleOwner, hasPermission, tab) {
        if (hasPermission && tab == Tab.Scan) camera.bind(lifecycleOwner)
        onDispose { camera.unbind() }
    }
}

/** Gallery photo decoded within a memory-safe bound, or null. */
private fun decodeImport(context: android.content.Context, uri: android.net.Uri): android.graphics.Bitmap? {
    val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
        ?: return null
    var bitmap = android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        ?: return null
    val longest = maxOf(bitmap.width, bitmap.height)
    if (longest > 4000) {
        val scale = 4000f / longest
        val scaled = android.graphics.Bitmap.createScaledBitmap(
            bitmap,
            (bitmap.width * scale).toInt(),
            (bitmap.height * scale).toInt(),
            true,
        )
        bitmap.recycle()
        bitmap = scaled
    }
    return bitmap
}
