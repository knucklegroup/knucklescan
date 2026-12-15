package com.knucklescan.app.ui.navigation

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.knucklescan.app.camera.DocCamera
import com.knucklescan.app.data.DocMeta
import com.knucklescan.app.data.LibraryStore
import com.knucklescan.app.data.PageStore
import com.knucklescan.app.data.SettingsStore
import com.knucklescan.app.data.toQuad
import com.knucklescan.app.export.ExportRunner
import com.knucklescan.app.ocr.TessOcr
import com.knucklescan.app.scan.ScanFlow
import com.knucklescan.app.scan.SegmentationService
import com.knucklescan.app.ui.icons.Folder as FolderIcon
import com.knucklescan.app.ui.icons.Pages as PagesIcon
import com.knucklescan.app.ui.icons.ScanCorners as ScanIcon
import com.knucklescan.app.ui.screens.CropScreen
import com.knucklescan.app.ui.screens.ExportScreen
import com.knucklescan.app.ui.screens.LibraryScreen
import com.knucklescan.app.ui.screens.PagesScreen
import com.knucklescan.app.ui.screens.ScannerScreen
import com.knucklescan.app.ui.screens.SettingsScreen
import com.knucklescan.app.ui.state.BatchState
import com.knucklescan.app.ui.state.ExportOptions
import com.knucklescan.app.ui.state.add
import com.knucklescan.app.ui.state.clear
import com.knucklescan.app.ui.state.remove
import com.knucklescan.app.ui.state.update
import com.knucklescan.scanner.ColorMode
import com.knucklescan.scanner.ImageSize
import com.knucklescan.scanner.Mode
import com.knucklescan.scanner.Quad
import com.knucklescan.scanner.detectDocumentQuad
import com.knucklescan.scanner.scaledTo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext
import java.util.concurrent.Executors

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
    val libraryStore = remember { LibraryStore(context) }
    val settingsStore = remember { SettingsStore(context) }
    val segmenter = remember { SegmentationService(context) }
    val tessOcr = remember { TessOcr(context) }
    val flow = remember { ScanFlow(context, segmenter, pageStore, settingsStore) }
    val exporter = remember { ExportRunner(context, pageStore, libraryStore, tessOcr) }
    val camera = remember { DocCamera(context) }
    val liveMutex = remember { Mutex() }

    var tab by remember { mutableStateOf(Tab.Scan) }
    var batch by remember { mutableStateOf(BatchState()) }
    var mode by remember { mutableStateOf(settingsStore.defaultColorMode) }
    var liveQuad by remember { mutableStateOf<Quad?>(null) }
    var frameAspect by remember { mutableStateOf<Float?>(null) }
    var capturing by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf<String?>(null) }
    var hasPermission by remember { mutableStateOf(false) }
    var croppingId by remember { mutableStateOf<Long?>(null) }
    var exporting by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var exportError by remember { mutableStateOf<String?>(null) }
    var exportOptions by remember { mutableStateOf(ExportOptions(ocrEnabled = settingsStore.ocrEnabled)) }
    var showSettings by remember { mutableStateOf(false) }
    var docs by remember { mutableStateOf(emptyList<DocMeta>()) }

    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) {
            try {
                segmenter.initialize()
            } catch (_: Exception) {
            }
            tessOcr.ensureInit()
        }
    }

    LaunchedEffect(tab) {
        if (tab == Tab.Library) {
            docs = withContext(Dispatchers.IO) { libraryStore.list() }
        }
    }

    // Live detection overlay while the Scan tab is visible.
    LaunchedEffect(hasPermission, tab) {
        liveQuad = null
        if (!hasPermission || tab != Tab.Scan) return@LaunchedEffect
        camera.analyze(bgExecutor, 800L) { frame ->
            frameAspect = frame.width.toFloat() / frame.height.toFloat()
            scope.launch(Dispatchers.Default) {
                if (!liveMutex.tryLock()) {
                    frame.recycle()
                    return@launch
                }
                try {
                    val segmentation = try {
                        segmenter.runSegmentation(frame)?.segmentation
                    } catch (_: Exception) {
                        null
                    }
                    val quad = try {
                        segmentation?.let { seg ->
                            // Quad comes back in mask pixels: map to frame pixels, then normalize.
                            detectDocumentQuad(seg, ImageSize(frame.width, frame.height), Mode.LIVE_ANALYSIS)
                                ?.scaledTo(
                                    seg.width.toDouble(), seg.height.toDouble(),
                                    frame.width.toDouble(), frame.height.toDouble(),
                                )
                                ?.scaledTo(frame.width.toDouble(), frame.height.toDouble(), 1.0, 1.0)
                        }
                    } catch (_: Exception) {
                        null
                    }
                    liveQuad = quad
                } finally {
                    liveMutex.unlock()
                    frame.recycle()
                }
            }
        }
    }

    DisposableEffect(lifecycleOwner) {
        onDispose { camera.clearAnalyzer() }
    }

    fun capture() {
        if (capturing) return
        capturing = true
        notice = null
        camera.takePhoto(
            mainExecutor,
            onPhoto = { bitmap ->
                scope.launch {
                    try {
                        val meta = flow.processCapture(bitmap, mode, System.currentTimeMillis())
                        batch = batch.add(meta)
                        tab = Tab.Pages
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

    Scaffold(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            NavigationBar(containerColor = MaterialTheme.colorScheme.background) {
                Tab.entries.forEach { entry ->
                    NavigationBarItem(
                        selected = tab == entry && croppingId == null && !exporting && !showSettings,
                        onClick = {
                            tab = entry
                            croppingId = null
                            exporting = false
                            showSettings = false
                        },
                        icon = { Icon(entry.icon, contentDescription = entry.label) },
                        label = { Text(entry.label) },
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
        },
    ) { padding ->
        val screenModifier = Modifier.padding(padding)
        val cropping = batch.pages.firstOrNull { it.id == croppingId }
        when {
            showSettings -> SettingsScreen(
                defaultMode = mode,
                ocrEnabled = exportOptions.ocrEnabled,
                jpegQuality = settingsStore.jpegQuality,
                onModeChange = {
                    mode = it
                    settingsStore.defaultColorMode = it
                },
                onOcrChange = {
                    exportOptions = exportOptions.copy(ocrEnabled = it)
                    settingsStore.ocrEnabled = it
                },
                onQualityChange = { settingsStore.jpegQuality = it },
                onBack = { showSettings = false },
                modifier = screenModifier,
            )
            exporting -> ExportScreen(
                options = exportOptions,
                pageCount = batch.count,
                saving = saving,
                error = exportError,
                onChange = { exportOptions = it },
                onSave = {
                    if (saving) return@ExportScreen
                    saving = true
                    exportError = null
                    scope.launch {
                        try {
                            exporter.export(batch.pages, exportOptions)
                            batch = batch.clear()
                            exporting = false
                            docs = withContext(Dispatchers.IO) { libraryStore.list() }
                            tab = Tab.Library
                        } catch (e: Exception) {
                            exportError = "Export failed: ${e.message}"
                        } finally {
                            saving = false
                        }
                    }
                },
                onCancel = { exporting = false },
                modifier = screenModifier,
            )
            cropping != null && cropping.toQuad() != null -> CropScreen(
                initial = cropping.toQuad()!!,
                onApply = { quad ->
                    val id = cropping.id
                    scope.launch {
                        try {
                            capturing = true
                            val updated = flow.reprocess(cropping, quad)
                            batch = batch.update(id) { updated }
                            croppingId = null
                        } catch (e: Exception) {
                            notice = "Adjust failed: ${e.message}"
                        } finally {
                            capturing = false
                        }
                    }
                },
                onRetake = {
                    val meta = cropping
                    scope.launch(Dispatchers.IO) { pageStore.delete(meta) }
                    batch = batch.remove(meta.id)
                    croppingId = null
                },
                modifier = screenModifier,
            )
            else -> when (tab) {
                Tab.Scan -> ScannerScreen(
                    pageCount = batch.count,
                    mode = mode,
                    quad = liveQuad,
                    frameAspect = frameAspect,
                    capturing = capturing,
                    notice = notice,
                    hasPermission = hasPermission,
                    onPermissionChange = { hasPermission = it },
                    onModeChange = { mode = it },
                    onCapture = ::capture,
                    cameraView = { viewModifier ->
                        AndroidView(
                            factory = { camera.newPreview() },
                            modifier = viewModifier,
                        )
                    },
                    modifier = screenModifier,
                )
                Tab.Pages -> PagesScreen(
                    pages = batch.pages,
                    onSelect = { croppingId = it },
                    onDelete = { id ->
                        batch.pages.firstOrNull { it.id == id }?.let { meta ->
                            scope.launch(Dispatchers.IO) { pageStore.delete(meta) }
                        }
                        batch = batch.remove(id)
                    },
                    onExport = { exporting = true },
                    modifier = screenModifier,
                )
                Tab.Library -> LibraryScreen(
                    docs = docs,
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
                        scope.launch(Dispatchers.IO) { libraryStore.remove(id) }
                        docs = docs.filterNot { it.id == id }
                    },
                    onSettings = { showSettings = true },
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
