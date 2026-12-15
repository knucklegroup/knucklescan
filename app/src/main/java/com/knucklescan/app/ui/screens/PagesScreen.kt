package com.knucklescan.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.knucklescan.app.data.PageMeta
import com.knucklescan.app.ui.components.ContentRow
import com.knucklescan.app.ui.components.EmptyState
import com.knucklescan.app.ui.components.PrimaryButton
import com.knucklescan.app.ui.components.RowIconButton
import com.knucklescan.app.ui.components.SectionTitle
import com.knucklescan.app.ui.icons.Delete
import com.knucklescan.app.ui.icons.Down
import com.knucklescan.app.ui.icons.Next
import com.knucklescan.app.ui.icons.Up
import com.knucklescan.app.ui.state.describe

// Batch screen: the pages of the current document in capture order.
// Tap a row to adjust it, delete to drop it, Export when the batch is done.

@Composable
fun PagesScreen(
    pages: List<PageMeta>,
    onSelect: (Long) -> Unit,
    onDelete: (Long) -> Unit,
    onMove: (Long, Int) -> Unit,
    onExport: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        SectionTitle("Pages (${pages.size})")
        if (pages.isEmpty()) {
            EmptyState("No pages yet. Capture the first page to start.")
        } else {
            LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
                items(pages, key = { it.id }) { page ->
                    val position = pages.indexOf(page)
                    ContentRow(
                        title = "Page ${position + 1}",
                        meta = page.describe(),
                        onClick = { onSelect(page.id) },
                        trailing = {
                            if (position > 0) {
                                RowIconButton(Up, "Move page earlier", { onMove(page.id, -1) })
                            }
                            if (position < pages.size - 1) {
                                RowIconButton(Down, "Move page later", { onMove(page.id, 1) })
                            }
                            RowIconButton(Delete, "Delete page", { onDelete(page.id) })
                            RowIconButton(Next, "Preview page", { onSelect(page.id) })
                        },
                    )
                }
            }
            Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                PrimaryButton("Export", onExport, Modifier.fillMaxWidth())
            }
        }
    }
}
