package com.knucklescan.app.ui.screens

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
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
        ) { page ->
            val item = pages[page]
            ZoomablePageImage(meta = item.meta, version = version, loadBitmap = loadBitmap)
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

// Decodes one processed page on demand and shows it centered.
// Zoom and pan land in the next commit; this one only pages and loads.
@Composable
private fun ZoomablePageImage(
    meta: PageMeta,
    version: Int,
    loadBitmap: suspend (PageMeta) -> Bitmap?,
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
        }
    }
    Box(
        Modifier.fillMaxSize().background(Color.Black),
        contentAlignment = Alignment.Center,
    ) {
        val image = bitmap
        if (image != null) {
            Image(
                bitmap = image.asImageBitmap(),
                contentDescription = "Page",
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize().padding(8.dp),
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
