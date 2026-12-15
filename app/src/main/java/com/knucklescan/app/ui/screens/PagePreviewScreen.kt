package com.knucklescan.app.ui.screens

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.knucklescan.app.data.PageMeta
import com.knucklescan.app.ui.components.RowIconButton
import com.knucklescan.app.ui.components.SegmentedControl
import com.knucklescan.app.ui.components.ToolButton
import com.knucklescan.app.ui.icons.Close
import com.knucklescan.app.ui.icons.Crop
import com.knucklescan.app.ui.icons.Delete
import com.knucklescan.app.ui.icons.Rotate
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
    loadBitmap: suspend (PageMeta) -> Bitmap?,
    onIndexChange: (Int) -> Unit,
    onBack: () -> Unit,
    onAdjust: (PageMeta) -> Unit,
    onRotate: (PageMeta) -> Unit,
    onFilter: (PageMeta, ColorMode) -> Unit,
    onDelete: (PageMeta) -> Unit,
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

    Column(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Row(
            Modifier.fillMaxWidth().padding(start = 4.dp, end = 16.dp, top = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RowIconButton(Close, "Back to pages", onBack)
            Column(Modifier.weight(1f)) {
                Text(
                    current?.title ?: "",
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    current?.subtitle ?: "",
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
            userScrollEnabled = zoomed[current?.meta?.id] != true,
        ) { page ->
            val item = pages[page]
            ZoomablePageImage(
                meta = item.meta,
                version = version,
                loadBitmap = loadBitmap,
                onZoomed = { zoomed[item.meta.id] = it },
                onDisposePage = { zoomed.remove(item.meta.id) },
            )
        }
        Column(Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
            Text(
                "Filter",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp),
            )
            SegmentedControl(
                options = ColorMode.entries,
                selected = current?.filter ?: ColorMode.COLOR,
                label = {
                    when (it) {
                        ColorMode.COLOR -> "Color"
                        ColorMode.GRAYSCALE -> "Gray"
                        ColorMode.BLACK_AND_WHITE -> "B&W"
                        ColorMode.ORIGINAL -> "Original"
                    }
                },
                onSelect = { mode ->
                    val meta = current?.meta
                    if (meta != null) onFilter(meta, mode)
                },
                enabled = !busy && current != null,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp),
            )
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
