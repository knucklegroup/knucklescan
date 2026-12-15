package com.knucklescan.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.knucklescan.app.data.DocMeta
import com.knucklescan.app.ui.components.ContentRow
import com.knucklescan.app.ui.components.EmptyState
import com.knucklescan.app.ui.components.RowIconButton
import com.knucklescan.app.ui.icons.Delete
import com.knucklescan.app.ui.icons.FileText
import com.knucklescan.app.ui.icons.Next
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// Library: finished documents, newest first. Tap to open, delete to remove.
// Exported files also live in Download/knucklescan.

@Composable
fun LibraryScreen(
    docs: List<DocMeta>,
    onOpen: (DocMeta) -> Unit,
    onDelete: (Long) -> Unit,
    onSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 12.dp)) {
            Text(
                "Library",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Spacer(Modifier.weight(1f))
            TextButton(onClick = onSettings) { Text("Settings") }
        }
        if (docs.isEmpty()) {
            EmptyState("Nothing saved yet. Exported documents appear here.")
        } else {
            LazyColumn(Modifier.fillMaxSize()) {
                items(docs, key = { it.id }) { doc ->
                    ContentRow(
                        title = doc.name,
                        meta = "${doc.pageCount} pages · ${formatDate(doc.updatedMs)}",
                        leading = { Icon(FileText, contentDescription = null) },
                        trailing = {
                            RowIconButton(Delete, "Delete document", { onDelete(doc.id) })
                            RowIconButton(Next, "Open document", { onOpen(doc) })
                        },
                        onClick = { onOpen(doc) },
                    )
                }
            }
        }
    }
}

private fun formatDate(ms: Long): String =
    SimpleDateFormat("d MMM yyyy", Locale.getDefault()).format(Date(ms))
