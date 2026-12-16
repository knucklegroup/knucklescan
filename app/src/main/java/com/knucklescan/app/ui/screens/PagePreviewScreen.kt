package com.knucklescan.app.ui.screens

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import com.knucklescan.app.ui.state.SigStamp
import com.knucklescan.app.ui.state.colorMode
import com.knucklescan.app.ui.components.KnuckleDialog
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.knucklescan.app.data.InkPoint
import com.knucklescan.app.data.InkStroke
import com.knucklescan.app.data.InkTool
import com.knucklescan.app.data.PageMeta
import com.knucklescan.app.ui.components.RowIconButton
import com.knucklescan.app.ui.components.ToolButton
import com.knucklescan.app.ui.icons.Back
import com.knucklescan.app.ui.icons.Check
import com.knucklescan.app.ui.icons.Close
import com.knucklescan.app.ui.icons.Crop
import com.knucklescan.app.ui.icons.Delete
import com.knucklescan.app.ui.icons.Eraser
import com.knucklescan.app.ui.icons.Marker
import com.knucklescan.app.ui.icons.Pen
import com.knucklescan.app.ui.icons.Rotate
import com.knucklescan.app.ui.icons.Sign
import com.knucklescan.scanner.ColorMode

// One page in the preview pager: processed bitmap with its title,
// filter state and actions. The bitmap is decoded on demand per page.
data class PreviewPage(
    val meta: PageMeta,
    val title: String,
    val subtitle: String,
    val filter: ColorMode,
)

// Page preview: swipe sideways to move between pages, pinch to zoom.
// Every tool carries a caption; the filter is an explicit strip.
@Composable
fun PagePreviewScreen(
    pages: List<PreviewPage>,
    index: Int,
    version: Int,
    busy: Boolean,
    notice: String?,
    loadBitmap: suspend (PageMeta) -> Bitmap?,
    onIndexChange: (Int) -> Unit,
    onBack: () -> Unit,
    onAdjust: (PageMeta) -> Unit,
    onRotate: (PageMeta) -> Unit,
    onToggleDeskew: (PageMeta) -> Unit,
    onFilter: (PageMeta, ColorMode) -> Unit,
    onFilterAll: (ColorMode) -> Unit,
    onDelete: (PageMeta) -> Unit,
    onSaveAnnotations: (PageMeta, List<InkStroke>, List<List<InkPoint>>?, SigStamp?) -> Unit,
    onClean: (PageMeta, List<InkStroke>, Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = onBack)
    val pagerState = rememberPagerState(
        initialPage = index.coerceIn(0, (pages.size - 1).coerceAtLeast(0)),
        pageCount = { pages.size },
    )
    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.currentPage }.collect { onIndexChange(it) }
    }
    LaunchedEffect(index) {
        if (index in 0 until pages.size && pagerState.currentPage != index) {
            pagerState.scrollToPage(index)
        }
    }
    val current = pages.getOrNull(pagerState.currentPage)
    // Pages zoomed past 1x lock sideways swiping until pinched back.
    val zoomed = remember { mutableStateMapOf<Long, Boolean>() }
    var annotating by remember { mutableStateOf(false) }
    var inkTool by remember { mutableStateOf(InkTool.PEN) }
    var penColor by remember { mutableStateOf(InkPalette[0]) }
    var markColor by remember { mutableStateOf(InkPalette[4]) }
    var customColor by remember { mutableStateOf(0xFF9C27B0.toInt()) }
    var showCustom by remember { mutableStateOf(false) }
    val inkColor = if (inkTool == InkTool.HIGHLIGHT) markColor else penColor
    var showSign by remember { mutableStateOf(false) }
    var pendingSig by remember { mutableStateOf<List<List<InkPoint>>?>(null) }
    var sigStamp by remember { mutableStateOf<SigStamp?>(null) }
    var strokes by remember(current?.meta?.id) { mutableStateOf(listOf<InkStroke>()) }
    var cleaning by remember { mutableStateOf(false) }
    var cleanStrokes by remember(current?.meta?.id) { mutableStateOf(listOf<InkStroke>()) }
    var cleanAlpha by remember { mutableStateOf(0.8f) }
    var cleanColor by remember { mutableStateOf(0xFFFFFFFF.toInt()) }
    var picking by remember { mutableStateOf(false) }

    fun exitAnnotate() {
        annotating = false
        strokes = emptyList()
        pendingSig = null
        sigStamp = null
    }

    fun exitCleaning() {
        cleaning = false
        cleanStrokes = emptyList()
        picking = false
    }

    Column(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Row(
            Modifier.fillMaxWidth().padding(start = 4.dp, end = 16.dp, top = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (annotating) {
                RowIconButton(Close, "Discard annotations", ::exitAnnotate)
            } else if (cleaning) {
                RowIconButton(Close, "Discard cleanup", ::exitCleaning)
            } else {
                RowIconButton(Close, "Back to pages", onBack)
            }
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        if (annotating) "Annotate" else if (cleaning) "Cleanup" else current?.title ?: "",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    if (!annotating && !cleaning && current != null) {
                        DeskewBadge(
                            applied = current.meta.deskew,
                            enabled = !busy,
                            onClick = { onToggleDeskew(current.meta) },
                        )
                    }
                }
                Text(
                    if (annotating) {
                        "Draw with one finger" + (pendingSig?.let { " · signature ready" } ?: "")
                    } else {
                        (current?.subtitle ?: "") + (notice?.let { " · $it" } ?: "")
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        HorizontalPager(
            state = pagerState,
            key = { pages[it].meta.id },
            modifier = Modifier.weight(1f).fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            userScrollEnabled = !annotating && !cleaning && zoomed[current?.meta?.id] != true,
        ) { page ->
            val item = pages[page]
            if (annotating && page == pagerState.currentPage) {
                AnnotateCanvas(
                    meta = item.meta,
                    tool = inkTool,
                    color = inkColor,
                    strokes = strokes,
                    loadBitmap = loadBitmap,
                    onStroke = { strokes = strokes + it },
                    signature = pendingSig,
                    sigStamp = sigStamp,
                    onSigStamp = { sigStamp = it },
                )
            } else if (cleaning && page == pagerState.currentPage) {
                AnnotateCanvas(
                    meta = item.meta,
                    tool = InkTool.HIGHLIGHT,
                    color = cleanColor,
                    strokes = cleanStrokes,
                    loadBitmap = loadBitmap,
                    onStroke = { cleanStrokes = cleanStrokes + it },
                    zoomEnabled = true,
                    alphaScale = cleanAlpha,
                    solidInk = true,
                    picking = picking,
                    onPickColor = {
                        cleanColor = it
                        picking = false
                    },
                )
            } else {
                ZoomablePageImage(
                    meta = item.meta,
                    version = version,
                    loadBitmap = loadBitmap,
                    onZoomed = { zoomed[item.meta.id] = it },
                    onDisposePage = { zoomed.remove(item.meta.id) },
                )
            }
        }
        if (annotating) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                InkPalette.forEach { swatch ->
                    ColorDot(
                        color = swatch,
                        selected = swatch == inkColor,
                        onClick = {
                            if (inkTool == InkTool.HIGHLIGHT) markColor = swatch else penColor = swatch
                        },
                    )
                }
                ColorDot(
                    color = customColor,
                    selected = inkColor !in InkPalette,
                    onClick = { showCustom = true },
                )
            }
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ToolButton(Pen, "Pen", { inkTool = InkTool.PEN }, enabled = !busy)
                ToolButton(Marker, "Highlight", { inkTool = InkTool.HIGHLIGHT }, enabled = !busy)
                ToolButton(
                    Back,
                    "Undo",
                    { strokes = strokes.dropLast(1) },
                    enabled = !busy && strokes.isNotEmpty(),
                )
                ToolButton(
                    Delete,
                    "Clear",
                    { strokes = emptyList(); pendingSig = null; sigStamp = null },
                    enabled = !busy && (strokes.isNotEmpty() || pendingSig != null),
                )
                ToolButton(Sign, "Sign", { showSign = true }, enabled = !busy)
                ToolButton(
                    Check,
                    "Save",
                    {
                        current?.meta?.let { onSaveAnnotations(it, strokes, pendingSig, sigStamp) }
                        exitAnnotate()
                    },
                    enabled = !busy && (strokes.isNotEmpty() || pendingSig != null),
                    emphasized = true,
                )
            }
        }
        if (cleaning) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 2.dp),
            ) {
                ColorDot(
                    color = cleanColor,
                    selected = picking,
                    onClick = { picking = true },
                )
                Slider(
                    value = cleanAlpha,
                    onValueChange = { cleanAlpha = it },
                    valueRange = 0.1f..1f,
                    modifier = Modifier.weight(1f),
                )
                RowIconButton(
                    Back,
                    if (picking) "Pick a cover color from the page" else "Undo",
                    { cleanStrokes = cleanStrokes.dropLast(1) },
                )
                RowIconButton(
                    Close,
                    "Clear",
                    { cleanStrokes = emptyList() },
                )
                ToolButton(
                    Check,
                    "Apply",
                    {
                        val meta = current?.meta
                        val mask = cleanStrokes
                        val alpha = cleanAlpha
                        exitCleaning()
                        if (meta != null) onClean(meta, mask, alpha)
                    },
                    enabled = !busy && cleanStrokes.isNotEmpty(),
                    emphasized = true,
                )
            }
        }
        if (annotating && showSign) {
            SignatureDialog(
                onDismiss = { showSign = false },
                onSave = {
                    pendingSig = it
                    sigStamp = null
                    showSign = false
                },
            )
        }
        if (annotating && showCustom) {
            val startHsv = remember(customColor) {
                FloatArray(3).also { android.graphics.Color.colorToHSV(customColor, it) }
            }
            var hue by remember(customColor) { mutableStateOf(startHsv[0]) }
            var sat by remember(customColor) { mutableStateOf(startHsv[1]) }
            var valV by remember(customColor) { mutableStateOf(startHsv[2]) }
            val picked = android.graphics.Color.HSVToColor(floatArrayOf(hue, sat, valV))
            KnuckleDialog(
                onDismiss = { showCustom = false },
                title = "Custom color",
                confirmText = "Use",
                onConfirm = {
                    customColor = picked
                    if (inkTool == InkTool.HIGHLIGHT) markColor = picked else penColor = picked
                    showCustom = false
                },
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    HueWheel(
                        hue = hue,
                        preview = Color(picked),
                        onHue = { hue = it },
                    )
                    HsvSlider("Saturation", sat, 0f..1f) { sat = it }
                    HsvSlider("Brightness", valV, 0f..1f) { valV = it }
                }
            }
        }
        if (!annotating) Column(Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
            // Compact single-row filter strip: a label plus a scrolling chip
            // row, so all six modes fit without wrapping or overflow.
            Row(
                Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "Filter",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                val filterListState = rememberLazyListState()
                val selectedIndex = ColorMode.entries.indexOf(current?.filter ?: ColorMode.COLOR)
                LaunchedEffect(selectedIndex) {
                    filterListState.scrollToItem(selectedIndex)
                }
                LazyRow(
                    state = filterListState,
                    modifier = Modifier.weight(1f).padding(start = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    items(ColorMode.entries, key = { it.name }) { mode ->
                        val active = mode == (current?.filter ?: ColorMode.COLOR)
                        Text(
                            text = shortFilterLabel(mode),
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            color = if (active) MaterialTheme.colorScheme.onPrimary
                            else MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier
                                .background(
                                    if (active) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.background,
                                    MaterialTheme.shapes.small,
                                )
                                .border(
                                    1.dp,
                                    MaterialTheme.colorScheme.primary,
                                    MaterialTheme.shapes.small,
                                )
                                .clickable(enabled = !busy && current != null) {
                                    val meta = current?.meta
                                    if (meta != null) onFilter(meta, mode)
                                }
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                        )
                    }
                }
            }
            if (pages.size > 1) {
                Text(
                    "Apply to all pages",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .align(Alignment.End)
                        .clickable(enabled = !busy && current != null) {
                            val meta = current?.meta
                            if (meta != null) onFilterAll(meta.colorMode())
                        }
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                )
            }
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ToolButton(
                    Rotate,
                    "Rotate",
                    { current?.meta?.let(onRotate) },
                    enabled = !busy && current != null,
                )
                ToolButton(
                    Crop,
                    "Adjust",
                    { current?.meta?.let(onAdjust) },
                    enabled = !busy && current != null,
                    emphasized = true,
                )
                ToolButton(
                    Pen,
                    "Annotate",
                    {
                        strokes = emptyList()
                        pendingSig = null
                        annotating = true
                    },
                    enabled = !busy && !cleaning && current != null,
                )
                ToolButton(
                    Eraser,
                    "Cleanup",
                    {
                        cleanStrokes = emptyList()
                        cleaning = true
                    },
                    enabled = !busy && !annotating && current != null,
                )
                ToolButton(
                    Delete,
                    "Delete",
                    { current?.meta?.let(onDelete) },
                    enabled = current != null,
                )
            }
        }
    }
}

// One processed page: pinch to zoom up to 5x, drag to pan while zoomed.
// A single finger at 1x is never consumed, so the pager keeps swiping.
private const val PREVIEW_MIN_SCALE = 1f
private const val PREVIEW_MAX_SCALE = 5f

@Composable
private fun ZoomablePageImage(
    meta: PageMeta,
    version: Int,
    loadBitmap: suspend (PageMeta) -> Bitmap?,
    onZoomed: (Boolean) -> Unit,
    onDisposePage: () -> Unit,
) {
    var bitmap by remember(meta.id) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(meta, version) {
        bitmap?.recycle()
        bitmap = null
        bitmap = loadBitmap(meta)
    }
    DisposableEffect(meta.id) {
        onDispose {
            bitmap?.recycle()
            bitmap = null
            onDisposePage()
        }
    }
    var scale by remember(meta.id) { mutableStateOf(PREVIEW_MIN_SCALE) }
    var offset by remember(meta.id) { mutableStateOf(Offset.Zero) }
    val scaleRef = rememberUpdatedState(scale)
    val offsetRef = rememberUpdatedState(offset)
    val zoomRef = rememberUpdatedState(onZoomed)
    LaunchedEffect(scale) { zoomRef.value(scale > PREVIEW_MIN_SCALE) }

    BoxWithConstraints(
        Modifier.fillMaxSize().background(Color.Black),
        contentAlignment = Alignment.Center,
    ) {
        val density = LocalDensity.current
        val boxW = with(density) { maxWidth.toPx() }
        val boxH = with(density) { maxHeight.toPx() }

        fun clamp(o: Offset, s: Float): Offset {
            if (s <= PREVIEW_MIN_SCALE) return Offset.Zero
            val maxX = (boxW * s - boxW) / 2f
            val maxY = (boxH * s - boxH) / 2f
            return Offset(o.x.coerceIn(-maxX, maxX), o.y.coerceIn(-maxY, maxY))
        }

        val image = bitmap
        if (image != null) {
            Image(
                bitmap = image.asImageBitmap(),
                contentDescription = "Page",
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(8.dp)
                    .graphicsLayer(
                        scaleX = scale,
                        scaleY = scale,
                        translationX = offset.x,
                        translationY = offset.y,
                    )
                    .pointerInput(meta.id, boxW, boxH) {
                        awaitEachGesture {
                            var s = scaleRef.value
                            var o = offsetRef.value
                            awaitFirstDown(requireUnconsumed = false)
                            var zooming = false
                            while (true) {
                                val event = awaitPointerEvent()
                                val pressed = event.changes.filter { it.pressed }
                                if (pressed.isEmpty()) break
                                if (pressed.size >= 2) {
                                    zooming = true
                                    val newScale =
                                        (s * event.calculateZoom())
                                            .coerceIn(PREVIEW_MIN_SCALE, PREVIEW_MAX_SCALE)
                                    o = clamp(o + event.calculatePan(), newScale)
                                    s = newScale
                                    scale = s
                                    offset = o
                                    event.changes.forEach { it.consume() }
                                } else if (zooming) {
                                    break
                                } else if (s > PREVIEW_MIN_SCALE) {
                                    o = clamp(o + event.calculatePan(), s)
                                    offset = o
                                    event.changes.forEach { it.consume() }
                                }
                                // Single finger at 1x: consume nothing, pager swipes.
                            }
                        }
                    },
            )
        } else {
            Text(
                "Loading…",
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White,
            )
        }
    }
}

/** Ink palette: black plus four colors, shared by pen and highlighter. */
private val InkPalette = listOf(
    0xFF000000.toInt(),
    0xFFD32F2F.toInt(),
    0xFF1565C0.toInt(),
    0xFF2E7D32.toInt(),
    0xFFF9A825.toInt(),
)

/** Hue wheel: drag or tap the ring to pick a hue, preview in the middle. */
@Composable
private fun HueWheel(hue: Float, preview: Color, onHue: (Float) -> Unit) {
    val sweep = remember {
        Brush.sweepGradient((0..24).map { Color.hsv(it * 15f, 1f, 1f) })
    }
    BoxWithConstraints(
        contentAlignment = Alignment.Center,
        modifier = Modifier.size(208.dp),
    ) {
        val side = constraints.maxWidth.toFloat()
        Canvas(
            Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        fun pick(pos: Offset) {
                            val dx = pos.x - side / 2f
                            val dy = pos.y - side / 2f
                            if (dx * dx + dy * dy < 1f) return
                            var h = Math.toDegrees(atan2(dy, dx).toDouble()).toFloat()
                            if (h < 0f) h += 360f
                            onHue(h)
                        }
                        pick(down.position)
                        while (true) {
                            val event = awaitPointerEvent()
                            val pressed = event.changes.firstOrNull { it.pressed } ?: break
                            pick(pressed.position)
                            event.changes.forEach { it.consume() }
                        }
                    }
                },
        ) {
            val radius = size.minDimension / 2f
            val ringWidth = radius * 0.32f
            drawCircle(sweep, radius = radius - ringWidth / 2f, style = Stroke(width = ringWidth))
            drawCircle(preview, radius = radius - ringWidth)
            val knobAngle = Math.toRadians(hue.toDouble())
            val knobRadius = radius - ringWidth / 2f
            val knob = Offset(
                center.x + cos(knobAngle).toFloat() * knobRadius,
                center.y + sin(knobAngle).toFloat() * knobRadius,
            )
            drawCircle(Color.White, radius = ringWidth * 0.32f, center = knob)
            drawCircle(
                Color.hsv(hue, 1f, 1f),
                radius = ringWidth * 0.2f,
                center = knob,
                style = Stroke(width = 3f),
            )
        }
    }
}

/** Short single-line chip labels; Whiteboard is shortened so the strip fits. */
private fun shortFilterLabel(mode: ColorMode): String = when (mode) {
    ColorMode.COLOR -> "Color"
    ColorMode.GRAYSCALE -> "Gray"
    ColorMode.BLACK_AND_WHITE -> "B&W"
    ColorMode.ORIGINAL -> "Original"
    ColorMode.WHITEBOARD -> "Board"
    ColorMode.LIGHT_TEXT -> "Light text"
}

@Composable
private fun HsvSlider(label: String, value: Float, range: ClosedFloatingPointRange<Float>, onChange: (Float) -> Unit) {
    Column {
        Text(
            "$label ${value.toInt()}",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Slider(value = value, onValueChange = onChange, valueRange = range)
    }
}

/** Small toggle pill beside the page title: applied shows Undeskew, else Deskew. */
@Composable
private fun DeskewBadge(applied: Boolean, enabled: Boolean, onClick: () -> Unit) {
    Text(
        text = if (applied) "Undeskew" else "Deskew",
        style = MaterialTheme.typography.labelSmall,
        color = if (applied) MaterialTheme.colorScheme.onPrimary
        else MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier
            .padding(start = 8.dp)
            .background(
                if (applied) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.surfaceVariant,
                MaterialTheme.shapes.small,
            )
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 5.dp),
    )
}

@Composable
private fun ColorDot(color: Int, selected: Boolean, onClick: () -> Unit) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier.size(40.dp).clickable(onClick = onClick),
    ) {
        Box(
            modifier = Modifier
                .size(24.dp)
                .background(Color(color), CircleShape)
                .then(
                    if (selected) {
                        Modifier.border(2.dp, MaterialTheme.colorScheme.primary, CircleShape)
                    } else {
                        Modifier
                    },
                ),
        )
    }
}
