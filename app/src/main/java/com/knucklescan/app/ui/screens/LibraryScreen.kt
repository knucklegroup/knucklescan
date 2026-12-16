package com.knucklescan.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.Divider
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.rememberDatePickerState
import com.knucklescan.app.ui.components.KnuckleDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import com.knucklescan.app.data.DocMeta
import com.knucklescan.app.data.FolderMeta
import com.knucklescan.app.ui.components.ContentRow
import com.knucklescan.app.ui.components.EmptyState
import com.knucklescan.app.ui.components.PrimaryButton
import com.knucklescan.app.ui.components.RowIconButton
import com.knucklescan.app.ui.icons.Adjustments
import com.knucklescan.app.ui.icons.Back
import com.knucklescan.app.ui.icons.Cloud
import com.knucklescan.app.ui.icons.Delete
import com.knucklescan.app.ui.icons.Settings
import com.knucklescan.app.ui.icons.FileText
import com.knucklescan.app.ui.icons.Compare
import com.knucklescan.app.ui.icons.Crop
import com.knucklescan.app.ui.icons.Folder
import com.knucklescan.app.ui.icons.Grid
import com.knucklescan.app.ui.icons.List
import com.knucklescan.app.ui.icons.Merge
import com.knucklescan.app.ui.icons.Next
import com.knucklescan.app.ui.icons.Pen
import com.knucklescan.app.ui.icons.Printer
import com.knucklescan.app.ui.icons.Split
import com.knucklescan.app.ui.icons.Plus
import com.knucklescan.app.ui.icons.Close
import com.knucklescan.app.ui.icons.Search
import com.knucklescan.app.ui.icons.Star
import com.knucklescan.app.ocr.TranslationService
import com.knucklescan.app.ui.icons.Tag
import com.knucklescan.app.ui.state.SyncStatus
import com.knucklescan.app.ui.icons.Summary
import com.knucklescan.app.ui.icons.Translate
import com.knucklescan.app.ui.icons.Upload
import com.knucklescan.app.ui.state.DatePreset
import com.knucklescan.app.ui.state.DocFilter
import com.knucklescan.app.ui.state.SearchScope
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

// Documents hub: search, type filters, folders, favorites, and a list/grid
// switch over exported documents. Offline and monochrome throughout.

/** Matches the query against whichever fields the search scope selects. */
private fun matchesQuery(doc: DocMeta, query: String, scope: SearchScope): Boolean {
    val q = query.trim()
    if (q.isEmpty()) return true
    if (scope == SearchScope.ALL || scope == SearchScope.NAME) {
        if (doc.name.contains(q, ignoreCase = true)) return true
    }
    if (scope == SearchScope.ALL || scope == SearchScope.TAGS) {
        if (doc.tags.any { it.contains(q, ignoreCase = true) }) return true
    }
    if (scope == SearchScope.ALL || scope == SearchScope.TEXT) {
        if (doc.ocrText.contains(q, ignoreCase = true)) return true
    }
    return false
}

private fun startOfDay(ms: Long): Long {
    val cal = Calendar.getInstance()
    cal.timeInMillis = ms
    cal.set(Calendar.HOUR_OF_DAY, 0)
    cal.set(Calendar.MINUTE, 0)
    cal.set(Calendar.SECOND, 0)
    cal.set(Calendar.MILLISECOND, 0)
    return cal.timeInMillis
}

private const val DAY_MS = 24 * 60 * 60 * 1000L

/** True when the document's date falls inside the selected preset or custom range. */
private fun matchesDate(
    doc: DocMeta,
    preset: DatePreset,
    fromMs: Long?,
    toMs: Long?,
    now: Long = System.currentTimeMillis(),
): Boolean {
    if (preset == DatePreset.ANY) return true
    if (preset == DatePreset.CUSTOM) {
        if (fromMs != null && doc.updatedMs < startOfDay(fromMs)) return false
        if (toMs != null && doc.updatedMs > startOfDay(toMs) + DAY_MS - 1) return false
        return true
    }
    val cal = Calendar.getInstance()
    cal.timeInMillis = startOfDay(now)
    when (preset) {
        DatePreset.TODAY -> Unit
        DatePreset.LAST_7_DAYS -> cal.add(Calendar.DAY_OF_YEAR, -6)
        DatePreset.LAST_30_DAYS -> cal.add(Calendar.DAY_OF_YEAR, -29)
        DatePreset.LAST_3_MONTHS -> cal.add(Calendar.MONTH, -3)
        else -> return true
    }
    return doc.updatedMs >= cal.timeInMillis
}

private fun datePresetLabel(preset: DatePreset): String = when (preset) {
    DatePreset.ANY -> "Any time"
    DatePreset.TODAY -> "Today"
    DatePreset.LAST_7_DAYS -> "Last 7 days"
    DatePreset.LAST_30_DAYS -> "Last 30 days"
    DatePreset.LAST_3_MONTHS -> "Last 3 months"
    DatePreset.CUSTOM -> "Custom"
}

private fun searchScopeLabel(scope: SearchScope): String = when (scope) {
    SearchScope.ALL -> "Everywhere"
    SearchScope.NAME -> "Name"
    SearchScope.TAGS -> "Tags"
    SearchScope.TEXT -> "Text"
}

private fun dateChipLabel(preset: DatePreset, fromMs: Long?, toMs: Long?): String {
    if (preset != DatePreset.CUSTOM) return datePresetLabel(preset)
    if (fromMs == null && toMs == null) return "Custom"
    return "${formatDay(fromMs)} – ${formatDay(toMs)}"
}

private fun formatDay(ms: Long?): String =
    if (ms == null) "Pick" else SimpleDateFormat("d MMM yyyy", Locale.getDefault()).format(Date(ms))

private fun tagLine(doc: DocMeta): String =
    if (doc.tags.isEmpty()) {
        ""
    } else {
        val shown = doc.tags.take(3).joinToString(" #", prefix = " #")
        val extra = if (doc.tags.size > 3) " +${doc.tags.size - 3}" else ""
        " ·$shown$extra"
    }

private fun filterLabel(filter: DocFilter): String = when (filter) {
    DocFilter.ALL -> "All"
    DocFilter.FAVORITES -> "Favorites"
    DocFilter.PDF -> "PDF"
    DocFilter.IMAGES -> "Images"
}

@Composable
fun LibraryScreen(
    docs: List<DocMeta>,
    folders: List<FolderMeta>,
    currentFolderId: Long?,
    query: String,
    filter: DocFilter,
    grid: Boolean,
    onQueryChange: (String) -> Unit,
    onFilterChange: (DocFilter) -> Unit,
    searchScope: SearchScope = SearchScope.ALL,
    onSearchScopeChange: (SearchScope) -> Unit = {},
    datePreset: DatePreset = DatePreset.ANY,
    onDatePresetChange: (DatePreset) -> Unit = {},
    dateFromMs: Long? = null,
    dateToMs: Long? = null,
    onDateRangeChange: (Long?, Long?) -> Unit = { _, _ -> },
    onToggleView: () -> Unit,
    onOpenFolder: (Long?) -> Unit,
    onNewFolder: (String) -> Unit,
    onDeleteFolder: (Long) -> Unit,
    onOpen: (DocMeta) -> Unit,
    onDelete: (Long) -> Unit,
    onToggleFavorite: (Long) -> Unit,
    onMove: (Long, Long?) -> Unit,
    onSetTags: (Long, List<String>) -> Unit,
    onRename: (Long, String) -> Unit,
    onPrintDoc: (Long) -> Unit,
    onModify: (Long) -> Unit,
    onMergeFolder: (Long) -> Unit,
    onSplit: (Long, String) -> Unit,
    onCompare: (Long, Long) -> Unit,
    onTranslate: (Long, String, String) -> Unit,
    related: List<DocMeta> = emptyList(),
    onSendRemote: (Long) -> Unit,
    onSummarize: (Long) -> Unit,
    notice: String?,
    showUndo: Boolean = false,
    undoSecs: Int = 10,
    onUndo: () -> Unit = {},
    onNewScan: () -> Unit,
    onRules: () -> Unit,
    onSettings: () -> Unit,
    onBackup: () -> Unit = {},
    syncStatus: SyncStatus = SyncStatus.NOT_CONNECTED,
    modifier: Modifier = Modifier,
) {
    var showNewFolder by remember { mutableStateOf(false) }
    var newFolderName by remember { mutableStateOf("") }
    var moveDocId by remember { mutableStateOf<Long?>(null) }
    var tagDocId by remember { mutableStateOf<Long?>(null) }
    var renameDocId by remember { mutableStateOf<Long?>(null) }
    var splitDocId by remember { mutableStateOf<Long?>(null) }
    var compareSource by remember { mutableStateOf<Long?>(null) }
    var translateDocId by remember { mutableStateOf<Long?>(null) }
    var showDateDialog by remember { mutableStateOf(false) }

    val folderName = folders.firstOrNull { it.id == currentFolderId }?.name
    val visibleDocs = docs.filter { doc ->
        (currentFolderId == null || doc.folderId == currentFolderId) &&
            matchesQuery(doc, query, searchScope) &&
            matchesDate(doc, datePreset, dateFromMs, dateToMs) &&
            when (filter) {
                DocFilter.ALL -> true
                DocFilter.FAVORITES -> doc.favorite
                DocFilter.PDF -> doc.isPdf
                DocFilter.IMAGES -> !doc.isPdf
            }
    }
    val counts = remember(docs) { docs.groupBy { it.folderId }.mapValues { it.value.size } }
    val backupTint = when (syncStatus) {
        SyncStatus.SYNCED -> Color(0xFF66BB6A)
        SyncStatus.UNSYNCED -> Color(0xFFF9A625)
        SyncStatus.NOT_CONNECTED -> Color(0xFFC62828)
    }
    val backupDescription = when (syncStatus) {
        SyncStatus.SYNCED -> "Backup (synced)"
        SyncStatus.UNSYNCED -> "Backup (unsynced)"
        SyncStatus.NOT_CONNECTED -> "Backup (not connected)"
    }
    val statusShort = when (syncStatus) {
        SyncStatus.SYNCED -> "Synced"
        SyncStatus.UNSYNCED -> "Unsynced"
        SyncStatus.NOT_CONNECTED -> "Not Connected"
    }
    val visibleIds = remember(visibleDocs) { visibleDocs.map { it.id }.toSet() }
    val relatedVisible = remember(related, visibleIds, currentFolderId, query) {
        if (query.isBlank()) emptyList()
        else related.filter { hit ->
            (currentFolderId == null || hit.folderId == currentFolderId) &&
                !visibleIds.contains(hit.id)
        }.take(5)
    }

    LazyVerticalGrid(
        columns = GridCells.Fixed(2),
        contentPadding = PaddingValues(16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier.fillMaxSize(),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    folderName ?: "Library",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Spacer(Modifier.weight(1f))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.clickable(onClick = onBackup).padding(vertical = 8.dp),
                ) {
                    Icon(Cloud, contentDescription = backupDescription, tint = backupTint)
                    Spacer(Modifier.width(4.dp))
                    Text(
                        statusShort,
                        style = MaterialTheme.typography.labelMedium,
                        color = backupTint,
                    )
                }
                RowIconButton(Adjustments, "Rules", onRules)
                RowIconButton(Settings, "Settings", onSettings)
            }
        }
        item(span = { GridItemSpan(maxLineSpan) }) {
            OutlinedTextField(
                value = query,
                onValueChange = onQueryChange,
                placeholder = { Text("Search name, tag, or text") },
                leadingIcon = { Icon(Search, contentDescription = null) },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        RowIconButton(Close, "Clear search", { onQueryChange("") })
                    }
                },
                singleLine = true,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (query.isNotBlank()) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                ) {
                    SearchScope.entries.forEach { entry ->
                        FilterChip(
                            label = searchScopeLabel(entry),
                            selected = searchScope == entry,
                            onClick = { onSearchScopeChange(entry) },
                        )
                    }
                }
            }
        }
        item(span = { GridItemSpan(maxLineSpan) }) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f).horizontalScroll(rememberScrollState()),
                ) {
                    DocFilter.entries.forEach { entry ->
                        FilterChip(
                            label = filterLabel(entry),
                            selected = filter == entry,
                            onClick = { onFilterChange(entry) },
                        )
                    }
                    FilterChip(
                        label = dateChipLabel(datePreset, dateFromMs, dateToMs),
                        selected = datePreset != DatePreset.ANY,
                        onClick = { showDateDialog = true },
                    )
                }
                Spacer(Modifier.width(8.dp))
                RowIconButton(if (grid) List else Grid, "Toggle view", onToggleView)
            }
        }
        if (currentFolderId != null) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                PrimaryButton("+ New Scan", onNewScan, Modifier.fillMaxWidth())
            }
        }
        if (notice != null) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Text(
                    notice,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (showUndo) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "Deleted",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = onUndo) { Text("Undo ($undoSecs)") }
                }
            }
        }
        if (relatedVisible.isNotEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Text("Related by meaning", style = MaterialTheme.typography.titleMedium)
            }
            items(
                relatedVisible,
                key = { it.id },
                span = { GridItemSpan(maxLineSpan) },
            ) { doc ->
                ContentRow(
                    title = doc.name,
                    meta = "Related by meaning · ${doc.pageCount} pages${tagLine(doc)}",
                    leading = { Icon(FileText, contentDescription = null) },
                    trailing = { RowIconButton(Next, "Open document", { onOpen(doc) }) },
                    onClick = { onOpen(doc) },
                )
            }
        }
        item(span = { GridItemSpan(maxLineSpan) }) {
            Text("Files", style = MaterialTheme.typography.titleMedium)
        }
        DocsSection(
            grid = grid,
            visibleDocs = visibleDocs,
            showEmpty = visibleDocs.isEmpty() && relatedVisible.isEmpty() &&
                (currentFolderId != null || folders.isEmpty()),
            onOpen = onOpen,
            onDelete = onDelete,
            onToggleFavorite = onToggleFavorite,
            onMoveDoc = { moveDocId = it },
            onEditTags = { tagDocId = it },
            onRenameDoc = { renameDocId = it },
            onPrintDoc = onPrintDoc,
            onModifyDoc = onModify,
            onSplit = { splitDocId = it },
            onCompare = { compareSource = it },
            onTranslate = { translateDocId = it },
            onSendRemote = onSendRemote,
            onSummarize = onSummarize,
        )
        if (currentFolderId == null) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Text("Folders", style = MaterialTheme.typography.titleMedium)
            }
            if (grid) {
                items(folders, key = { it.id }) { folder ->
                    FolderCard(
                        folder = folder,
                        count = counts[folder.id] ?: 0,
                        onOpen = { onOpenFolder(folder.id) },
                        onMerge = { onMergeFolder(folder.id) },
                        onDelete = { onDeleteFolder(folder.id) },
                    )
                }
            } else {
                items(
                    folders,
                    key = { it.id },
                    span = { GridItemSpan(maxLineSpan) },
                ) { folder ->
                    ContentRow(
                        title = folder.name,
                        meta = "${counts[folder.id] ?: 0} items",
                        leading = { Icon(Folder, contentDescription = null) },
                        trailing = {
                            RowIconButton(Merge, "Merge PDFs in folder", { onMergeFolder(folder.id) })
                            RowIconButton(Delete, "Delete folder", { onDeleteFolder(folder.id) })
                            RowIconButton(Next, "Open folder", { onOpenFolder(folder.id) })
                        },
                        onClick = { onOpenFolder(folder.id) },
                    )
                }
            }
            item(span = { GridItemSpan(maxLineSpan) }) {
                TextButton(onClick = { newFolderName = ""; showNewFolder = true }) {
                    Text("+ New folder")
                }
            }
        } else {
            item(span = { GridItemSpan(maxLineSpan) }) {
                TextButton(onClick = { onOpenFolder(null) }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Back, contentDescription = null)
                        Text("All documents")
                    }
                }
            }
        }
    }

    if (showDateDialog) {
        DateFilterDialog(
            preset = datePreset,
            fromMs = dateFromMs,
            toMs = dateToMs,
            onDismiss = { showDateDialog = false },
            onApply = { nextPreset, nextFrom, nextTo ->
                onDatePresetChange(nextPreset)
                onDateRangeChange(nextFrom, nextTo)
                showDateDialog = false
            },
        )
    }

    if (showNewFolder) {
        KnuckleDialog(
            onDismiss = { showNewFolder = false },
            title = "New folder",
            confirmText = "Create",
            onConfirm = { onNewFolder(newFolderName); showNewFolder = false },
        ) {
            OutlinedTextField(
                value = newFolderName,
                onValueChange = { newFolderName = it },
                placeholder = { Text("Folder name") },
                singleLine = true,
            )
        }
    }

    val renaming = docs.firstOrNull { it.id == renameDocId }
    if (renaming != null) {
        var renameText by remember(renaming) {
            mutableStateOf(renaming.name.substringBeforeLast('.', renaming.name))
        }
        KnuckleDialog(
            onDismiss = { renameDocId = null },
            title = "Rename",
            confirmText = "Rename",
            onConfirm = {
                onRename(renaming.id, renameText)
                renameDocId = null
            },
        ) {
            OutlinedTextField(
                value = renameText,
                onValueChange = { renameText = it },
                placeholder = { Text("Document name") },
                singleLine = true,
            )
        }
    }

    val tagging = docs.firstOrNull { it.id == tagDocId }
    if (tagging != null) {
        var tagText by remember(tagging) { mutableStateOf(tagging.tags.joinToString(", ")) }
        KnuckleDialog(
            onDismiss = { tagDocId = null },
            title = "Tags",
            confirmText = "Save",
            onConfirm = {
                onSetTags(tagging.id, tagText.split(",", ";", "\n"))
                tagDocId = null
            },
        ) {
            OutlinedTextField(
                value = tagText,
                onValueChange = { tagText = it },
                placeholder = { Text("receipt, 2026, work") },
                singleLine = true,
            )
        }
    }

    val translating = docs.firstOrNull { it.id == translateDocId }
    if (translating != null) {
        var source by remember(translating) { mutableStateOf(TranslationService.LANGUAGES[0].first) }
        var target by remember(translating) { mutableStateOf(TranslationService.LANGUAGES[1].first) }
        KnuckleDialog(
            onDismiss = { translateDocId = null },
            title = "Translate ${translating.name}",
            confirmText = "Translate",
            onConfirm = {
                if (source != target) onTranslate(translating.id, source, target)
                translateDocId = null
            },
        ) {
            LazyColumn {
                item {
                    Text("From", style = MaterialTheme.typography.labelMedium)
                }
                items(TranslationService.LANGUAGES, key = { it.first }) { (code, label) ->
                    FolderChoice(label = label, selected = source == code, onClick = { source = code })
                }
                item {
                    Text("To", style = MaterialTheme.typography.labelMedium)
                }
                items(TranslationService.LANGUAGES, key = { it.first }) { (code, label) ->
                    FolderChoice(label = label, selected = target == code, onClick = { target = code })
                }
            }
        }
    }

    val comparing = docs.firstOrNull { it.id == compareSource }
    if (comparing != null) {
        val candidates = docs.filter { it.id != comparing.id && it.ocrText.isNotBlank() }
        var target by remember(comparing) {
            mutableStateOf(candidates.firstOrNull()?.id)
        }
        KnuckleDialog(
            onDismiss = { compareSource = null },
            title = "Compare with…",
            confirmText = "Compare",
            onConfirm = {
                val picked = target
                if (picked != null) onCompare(comparing.id, picked)
                compareSource = null
            },
        ) {
            LazyColumn {
                if (candidates.isEmpty()) {
                    item {
                        Text("No other searchable documents yet.")
                    }
                }
                items(candidates, key = { it.id }) { candidate ->
                    FolderChoice(
                        label = candidate.name,
                        selected = target == candidate.id,
                        onClick = { target = candidate.id },
                    )
                }
            }
        }
    }

    val splitting = docs.firstOrNull { it.id == splitDocId }
    if (splitting != null) {
        var spec by remember(splitting) { mutableStateOf("") }
        KnuckleDialog(
            onDismiss = { splitDocId = null },
            title = "Split ${splitting.name}",
            confirmText = "Split",
            onConfirm = {
                onSplit(splitting.id, spec)
                splitDocId = null
            },
        ) {
            OutlinedTextField(
                value = spec,
                onValueChange = { spec = it },
                placeholder = { Text("Pages, e.g. 1-3,5 (of ${splitting.pageCount})") },
                singleLine = true,
            )
        }
    }

    val moving = docs.firstOrNull { it.id == moveDocId }
    if (moving != null) {
        var target by remember(moving) { mutableStateOf(moving.folderId) }
        KnuckleDialog(
            onDismiss = { moveDocId = null },
            title = "Move to folder",
            confirmText = "Move",
            onConfirm = { onMove(moving.id, target); moveDocId = null },
        ) {
            LazyColumn {
                item {
                    FolderChoice(
                        label = "All documents",
                        selected = target == null,
                        onClick = { target = null },
                    )
                }
                items(folders, key = { it.id }) { folder ->
                    FolderChoice(
                        label = folder.name,
                        selected = target == folder.id,
                        onClick = { target = folder.id },
                    )
                }
            }
        }
    }
}

@Composable
private fun FilterChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Text(
        text = label,
        style = MaterialTheme.typography.labelMedium,
        color = if (selected) MaterialTheme.colorScheme.onPrimary
        else MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier
            .background(
                if (selected) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.surfaceVariant,
                MaterialTheme.shapes.small,
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
    )
}

/** Date presets plus an explicit from/to range, applied on confirm. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DateFilterDialog(
    preset: DatePreset,
    fromMs: Long?,
    toMs: Long?,
    onDismiss: () -> Unit,
    onApply: (DatePreset, Long?, Long?) -> Unit,
) {
    var tempPreset by remember(preset) { mutableStateOf(preset) }
    var tempFrom by remember(fromMs) { mutableStateOf(fromMs) }
    var tempTo by remember(toMs) { mutableStateOf(toMs) }
    var pickingFrom by remember { mutableStateOf<Boolean?>(null) }

    KnuckleDialog(
        onDismiss = onDismiss,
        title = "Filter by date",
        confirmText = "Apply",
        onConfirm = { onApply(tempPreset, tempFrom, tempTo) },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            DatePreset.entries.forEach { entry ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth().clickable { tempPreset = entry },
                ) {
                    RadioButton(
                        selected = tempPreset == entry,
                        onClick = { tempPreset = entry },
                    )
                    Text(datePresetLabel(entry), style = MaterialTheme.typography.bodyMedium)
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                TextButton(onClick = { pickingFrom = true }) {
                    Text("From: ${formatDay(tempFrom)}")
                }
                TextButton(onClick = { pickingFrom = false }) {
                    Text("To: ${formatDay(tempTo)}")
                }
            }
        }
    }

    if (pickingFrom != null) {
        val from = pickingFrom == true
        val pickerState = rememberDatePickerState(
            initialSelectedDateMillis = (if (from) tempFrom else tempTo)
                ?: System.currentTimeMillis(),
        )
        DatePickerDialog(
            onDismissRequest = { pickingFrom = null },
            confirmButton = {
                TextButton(
                    onClick = {
                        val picked = pickerState.selectedDateMillis
                        if (picked != null) {
                            if (from) tempFrom = picked else tempTo = picked
                            tempPreset = DatePreset.CUSTOM
                        }
                        pickingFrom = null
                    },
                ) { Text("OK") }
            },
            dismissButton = {
                TextButton(onClick = { pickingFrom = null }) { Text("Cancel") }
            },
        ) {
            DatePicker(state = pickerState)
        }
    }
}

@Composable
private fun FavoriteButton(favorite: Boolean, onClick: () -> Unit) {
    androidx.compose.material3.IconButton(onClick = onClick) {
        Icon(
            Star,
            contentDescription = if (favorite) "Unfavorite" else "Favorite",
            tint = if (favorite) MaterialTheme.colorScheme.onBackground
            else MaterialTheme.colorScheme.outline,
        )
    }
}

@Composable
private fun DocCard(
    doc: DocMeta,
    onOpen: () -> Unit,
    onToggleFavorite: () -> Unit,
    onMove: () -> Unit,
    onEditTags: () -> Unit,
    onRename: () -> Unit,
    onPrint: () -> Unit,
    onModify: () -> Unit,
    onSplit: (() -> Unit)?,
    onCompare: (() -> Unit)?,
    onTranslate: (() -> Unit)?,
    onSendRemote: () -> Unit,
    onSummarize: (() -> Unit)?,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outline, MaterialTheme.shapes.medium)
            .clickable(onClick = onOpen)
            .padding(12.dp),
    ) {
        Icon(FileText, contentDescription = null, modifier = Modifier.size(32.dp))
        Spacer(Modifier.height(8.dp))
        Text(
            text = doc.name,
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            "${doc.pageCount} pages · ${formatDate(doc.updatedMs)}${tagLine(doc)}",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(4.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.horizontalScroll(rememberScrollState()),
        ) {
            FavoriteButton(doc.favorite, onToggleFavorite)
            Spacer(Modifier.weight(1f))
            RowIconButton(Tag, "Edit tags", onEditTags)
            RowIconButton(Pen, "Rename", onRename)
            RowIconButton(Printer, "Print", onPrint)
            RowIconButton(Crop, "Modify scan", onModify)
            if (onSplit != null) {
                RowIconButton(Split, "Split pages out", onSplit)
            }
            if (onCompare != null) {
                RowIconButton(Compare, "Compare with another", onCompare)
            }
            if (onTranslate != null) {
                RowIconButton(Translate, "Translate text", onTranslate)
            }
            if (onSummarize != null) {
                RowIconButton(Summary, "Summarize text", onSummarize)
            }
            RowIconButton(Upload, "Send to remote backup", onSendRemote)
            RowIconButton(Folder, "Move to folder", onMove)
        }
    }
}

/** Document row: filename on its own full-width line, meta plus actions below. */
@Composable
private fun DocRow(
    doc: DocMeta,
    onOpen: () -> Unit,
    trailing: @Composable RowScope.() -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                shape = MaterialTheme.shapes.medium,
            )
            .border(
                width = 1.dp,
                color = MaterialTheme.colorScheme.outline,
                shape = MaterialTheme.shapes.medium,
            )
            .clickable(onClick = onOpen)
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Text(
            text = doc.name,
            style = MaterialTheme.typography.bodyLarge,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(2.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "${doc.pageCount} pages · ${formatDate(doc.updatedMs)}${tagLine(doc)}",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.horizontalScroll(rememberScrollState()),
            ) {
                trailing()
            }
        }
    }
}

@Composable
private fun FolderCard(
    folder: FolderMeta,
    count: Int,
    onOpen: () -> Unit,
    onMerge: () -> Unit,
    onDelete: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outline, MaterialTheme.shapes.medium)
            .clickable(onClick = onOpen)
            .padding(12.dp),
    ) {
        Icon(Folder, contentDescription = null, modifier = Modifier.size(72.dp))
        Spacer(Modifier.height(8.dp))
        Text(folder.name, style = MaterialTheme.typography.bodyLarge, maxLines = 2)
        Text(
            "$count items",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(4.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.horizontalScroll(rememberScrollState()),
        ) {
            RowIconButton(Merge, "Merge PDFs in folder", onMerge)
            RowIconButton(Delete, "Delete folder", onDelete)
        }
    }
}

/** Documents section: grid cards or swipeable rows, driven by the view toggle. */
private fun LazyGridScope.DocsSection(
    grid: Boolean,
    visibleDocs: List<DocMeta>,
    showEmpty: Boolean,
    onOpen: (DocMeta) -> Unit,
    onDelete: (Long) -> Unit,
    onToggleFavorite: (Long) -> Unit,
    onMoveDoc: (Long) -> Unit,
    onEditTags: (Long) -> Unit,
    onRenameDoc: (Long) -> Unit,
    onPrintDoc: (Long) -> Unit,
    onModifyDoc: (Long) -> Unit,
    onSplit: (Long) -> Unit,
    onCompare: (Long) -> Unit,
    onTranslate: (Long) -> Unit,
    onSendRemote: (Long) -> Unit,
    onSummarize: (Long) -> Unit,
) {
    if (showEmpty) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            EmptyState("Nothing here yet. Exported documents appear in this view.")
        }
    } else if (grid) {
        items(visibleDocs, key = { it.id }) { doc ->
            SwipeToDeleteDoc(onDelete = { onDelete(doc.id) }) {
                DocCard(
                    doc = doc,
                    onOpen = { onOpen(doc) },
                    onToggleFavorite = { onToggleFavorite(doc.id) },
                    onMove = { onMoveDoc(doc.id) },
                    onEditTags = { onEditTags(doc.id) },
                    onRename = { onRenameDoc(doc.id) },
                    onPrint = { onPrintDoc(doc.id) },
                    onModify = { onModifyDoc(doc.id) },
                    onSplit = if (doc.isPdf) ({ onSplit(doc.id) }) else null,
                    onCompare = if (doc.ocrText.isNotBlank()) ({ onCompare(doc.id) }) else null,
                    onTranslate = if (doc.ocrText.isNotBlank()) ({ onTranslate(doc.id) }) else null,
                    onSendRemote = { onSendRemote(doc.id) },
                    onSummarize = if (doc.ocrText.isNotBlank()) ({ onSummarize(doc.id) }) else null,
                )
            }
        }
    } else {
        items(
            visibleDocs,
            key = { it.id },
            span = { GridItemSpan(maxLineSpan) },
        ) { doc ->
            SwipeToDeleteDoc(onDelete = { onDelete(doc.id) }) {
                DocRow(
                    doc = doc,
                    onOpen = { onOpen(doc) },
                    trailing = {
                        FavoriteButton(doc.favorite, { onToggleFavorite(doc.id) })
                        RowIconButton(Tag, "Edit tags", { onEditTags(doc.id) })
                        RowIconButton(Pen, "Rename", { onRenameDoc(doc.id) })
                        RowIconButton(Printer, "Print", { onPrintDoc(doc.id) })
                        RowIconButton(Crop, "Modify scan", { onModifyDoc(doc.id) })
                        if (doc.isPdf) {
                            RowIconButton(Split, "Split pages out", { onSplit(doc.id) })
                        }
                        if (doc.ocrText.isNotBlank()) {
                            RowIconButton(Compare, "Compare with another", { onCompare(doc.id) })
                            RowIconButton(Translate, "Translate text", { onTranslate(doc.id) })
                            RowIconButton(Summary, "Summarize text", { onSummarize(doc.id) })
                        }
                        RowIconButton(Upload, "Send to remote backup", { onSendRemote(doc.id) })
                        RowIconButton(Next, "Open document", { onOpen(doc) })
                    },
                )
            }
        }
    }
}

/** Right-to-left swipe tints the card itself red and deletes; shared by grid and list. */
@Composable
private fun SwipeToDeleteDoc(
    onDelete: () -> Unit,
    content: @Composable () -> Unit,
) {
    val dismissState = rememberSwipeToDismissBoxState(
        confirmValueChange = { value ->
            if (value == SwipeToDismissBoxValue.EndToStart) {
                onDelete()
                true
            } else {
                false
            }
        },
    )
    val density = LocalDensity.current
    val redAlpha = if (dismissState.dismissDirection != SwipeToDismissBoxValue.Settled) {
        val fullSwipe = with(density) { 240.dp.toPx() }
        (abs(dismissState.requireOffset()) / fullSwipe).coerceIn(0.15f, 0.6f)
    } else {
        0f
    }
    SwipeToDismissBox(
        state = dismissState,
        enableDismissFromStartToEnd = false,
        backgroundContent = {},
    ) {
        Box {
            content()
            if (redAlpha > 0f) {
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .background(Color(0xFFC62828).copy(alpha = redAlpha)),
                )
            }
        }
    }
}

@Composable
private fun FolderChoice(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 4.dp),
    ) {
        androidx.compose.material3.RadioButton(
            selected = selected,
            onClick = onClick,
            colors = RadioButtonDefaults.colors(selectedColor = MaterialTheme.colorScheme.primary),
        )
        Text(label, style = MaterialTheme.typography.bodyLarge)
    }
}

private fun formatDate(ms: Long): String =
    SimpleDateFormat("d MMM yyyy", Locale.getDefault()).format(Date(ms))
