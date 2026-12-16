package com.knucklescan.app.ui.screens

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.knucklescan.app.data.PageMeta
import com.knucklescan.app.ui.components.EmptyState
import com.knucklescan.app.ui.components.OutlineButton
import com.knucklescan.app.ui.components.PrimaryButton
import com.knucklescan.app.ui.components.SectionTitle
import com.knucklescan.app.ui.icons.Delete
import com.knucklescan.app.ui.icons.Split
import com.knucklescan.app.ui.state.describe

// Batch screen: pages as draggable thumbnail blocks in capture order.
// Long-press a block to drag it; tap to adjust; Export when the batch is done.

@Composable
fun PagesScreen(
    pages: List<PageMeta>,
    loadThumb: suspend (PageMeta) -> Bitmap?,
    onSelect: (Long) -> Unit,
    onDelete: (Long) -> Unit,
    onSlice: (Long) -> Unit,
    onMove: (Long, Int) -> Unit,
    onExport: () -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val gridState = rememberLazyGridState()
    var draggingId by remember { mutableStateOf<Long?>(null) }
    val itemTops = remember { mutableStateMapOf<Long, Offset>() }
    val itemSizes = remember { mutableStateMapOf<Long, IntSize>() }

    Column(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        SectionTitle("Pages (${pages.size})")
        if (pages.isEmpty()) {
            EmptyState("No pages yet. Capture the first page to start.")
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                state = gridState,
                userScrollEnabled = draggingId == null,
                contentPadding = PaddingValues(16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.weight(1f).fillMaxWidth(),
            ) {
                itemsIndexed(pages, key = { _, page -> page.id }) { index, page ->
                    val dragging = draggingId == page.id
                    Box(
                        modifier = Modifier
                            .onGloballyPositioned {
                                itemTops[page.id] = it.positionInWindow()
                                itemSizes[page.id] = it.size
                            }
                            .zIndex(if (dragging) 1f else 0f)
                            .graphicsLayer {
                                val s = if (dragging) 1.05f else 1f
                                scaleX = s
                                scaleY = s
                            }
                            .shadow(if (dragging) 8.dp else 0.dp)
                            .pointerInput(page.id) {
                                detectDragGesturesAfterLongPress(
                                    onDragStart = { draggingId = page.id },
                                    onDragEnd = { draggingId = null },
                                    onDragCancel = { draggingId = null },
                                    onDrag = { change, _ ->
                                        val start = itemTops[page.id]
                                            ?: return@detectDragGesturesAfterLongPress
                                        val touch = start + change.position
                                        val target = itemTops.entries.firstOrNull { (id, top) ->
                                            id != page.id && itemSizes[id]?.let { size ->
                                                touch.x in top.x..(top.x + size.width) &&
                                                    touch.y in top.y..(top.y + size.height)
                                            } == true
                                        }?.key
                                        if (target != null) {
                                            val from = pages.indexOfFirst { it.id == page.id }
                                            val to = pages.indexOfFirst { it.id == target }
                                            if (from >= 0 && to >= 0 && from != to) {
                                                onMove(page.id, to - from)
                                            }
                                            change.consume()
                                        }
                                    },
                                )
                            }
                            .border(
                                1.dp,
                                if (dragging) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.outline
                                },
                                MaterialTheme.shapes.medium,
                            )
                            .clickable(onClick = { onSelect(page.id) })
                            .padding(8.dp),
                    ) {
                        Column {
                            PageThumb(
                                page = page,
                                index = index,
                                loadThumb = loadThumb,
                                onDelete = { onDelete(page.id) },
                                onSlice = { onSlice(page.id) },
                            )
                        }
                    }
                }
            }
            Row(
                Modifier.fillMaxWidth().padding(16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlineButton("Clear", onClear)
                PrimaryButton("Export", onExport, Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun PageThumb(
    page: PageMeta,
    index: Int,
    loadThumb: suspend (PageMeta) -> Bitmap?,
    onDelete: () -> Unit,
    onSlice: () -> Unit,
) {
    var thumb by remember(page.fileName) { mutableStateOf<androidx.compose.ui.graphics.ImageBitmap?>(null) }
    LaunchedEffect(page.fileName) {
        thumb = try {
            loadThumb(page)?.asImageBitmap()
        } catch (_: Exception) {
            null
        }
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(0.75f)
            .background(MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.shapes.small),
        contentAlignment = Alignment.Center,
    ) {
        thumb?.let {
            Image(
                bitmap = it,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = androidx.compose.ui.layout.ContentScale.Crop,
            )
        }
        Text(
            text = "Page ${index + 1}",
            style = MaterialTheme.typography.labelSmall,
            color = Color.White,
            modifier = Modifier
                .align(Alignment.TopStart)
                .background(Color.Black.copy(alpha = 0.6f), MaterialTheme.shapes.small)
                .padding(horizontal = 6.dp, vertical = 2.dp),
        )
        Row(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(2.dp),
        ) {
            IconButton(
                onClick = onSlice,
                modifier = Modifier
                    .background(Color.Black.copy(alpha = 0.6f), CircleShape)
                    .size(32.dp),
            ) {
                Icon(Split, contentDescription = "Slice page", tint = Color.White)
            }
            IconButton(
                onClick = onDelete,
                modifier = Modifier
                    .background(Color.Black.copy(alpha = 0.6f), CircleShape)
                    .size(32.dp),
            ) {
                Icon(Delete, contentDescription = "Delete page", tint = Color.White)
            }
        }
    }
    Text(
        text = page.describe(),
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        modifier = Modifier.padding(top = 4.dp),
    )
}
