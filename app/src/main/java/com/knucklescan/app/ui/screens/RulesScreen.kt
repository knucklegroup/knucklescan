package com.knucklescan.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.knucklescan.app.data.FolderMeta
import com.knucklescan.app.data.Rule
import com.knucklescan.app.ui.components.ContentRow
import com.knucklescan.app.ui.components.KnuckleDialog
import com.knucklescan.app.ui.components.RowIconButton
import com.knucklescan.app.ui.icons.Back
import com.knucklescan.app.ui.icons.Delete
import com.knucklescan.app.ui.icons.Plus

// Automation rules: keyword or receipt match on new documents, then tag
// and/or move to a folder. Everything runs on-device after each export.
@Composable
fun RulesScreen(
    rules: List<Rule>,
    folders: List<FolderMeta>,
    onAdd: (name: String, keyword: String, autoTag: String, folderId: Long?, receiptsOnly: Boolean) -> Unit,
    onDelete: (Long) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var showAdd by remember { mutableStateOf(false) }

    Column(modifier.fillMaxSize().background(color = MaterialTheme.colorScheme.background)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().padding(start = 4.dp, end = 16.dp, top = 8.dp),
        ) {
            RowIconButton(Back, "Back", onBack)
            Text("Rules", style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.weight(1f))
            RowIconButton(Plus, "Add rule", { showAdd = true })
        }
        Text(
            "Rules run on-device after every export.",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
        )
        if (rules.isEmpty()) {
            Column(
                modifier = Modifier
                    .padding(horizontal = 16.dp, vertical = 4.dp)
                    .border(1.dp, MaterialTheme.colorScheme.outline, MaterialTheme.shapes.medium)
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    "Example",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    "“Receipts filer”: when new text mentions “total” and looks " +
                        "like a receipt, tag it #receipt and move it to Receipts. " +
                        "Add your own rule with + above.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            LazyColumn(Modifier.fillMaxSize()) {
                items(rules, key = { it.id }) { rule ->
                    val folder = folders.firstOrNull { it.id == rule.folderId }?.name
                    ContentRow(
                        title = rule.name,
                        meta = buildString {
                            if (rule.receiptsOnly) append("receipts")
                            if (rule.keyword.isNotBlank()) {
                                if (isNotEmpty()) append(" · ")
                                append("\"${rule.keyword}\"")
                            }
                            if (rule.autoTag.isNotBlank()) append(" → #${rule.autoTag}")
                            if (folder != null) append(" → $folder")
                        }.ifEmpty { "matches everything" },
                        onClick = {},
                        trailing = {
                            RowIconButton(Delete, "Delete rule", { onDelete(rule.id) })
                        },
                    )
                }
            }
        }
    }

    if (showAdd) {
        var name by remember { mutableStateOf("") }
        var keyword by remember { mutableStateOf("") }
        var autoTag by remember { mutableStateOf("") }
        var folderId by remember { mutableStateOf<Long?>(null) }
        var receiptsOnly by remember { mutableStateOf(false) }
        KnuckleDialog(
            onDismiss = { showAdd = false },
            title = "New rule",
            confirmText = "Add",
            onConfirm = {
                onAdd(
                    name.ifBlank { "Rule" },
                    keyword.trim(),
                    autoTag.trim(),
                    folderId,
                    receiptsOnly,
                )
                showAdd = false
            },
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Name") }, singleLine = true)
                OutlinedTextField(value = keyword, onValueChange = { keyword = it }, label = { Text("Keyword (optional)") }, singleLine = true)
                OutlinedTextField(value = autoTag, onValueChange = { autoTag = it }, label = { Text("Tag to add (optional)") }, singleLine = true)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Receipts only", Modifier.weight(1f))
                    Switch(
                        checked = receiptsOnly,
                        onCheckedChange = { receiptsOnly = it },
                        colors = SwitchDefaults.colors(
                            checkedTrackColor = MaterialTheme.colorScheme.primary,
                            checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                    )
                }
                Text("Move to folder", style = MaterialTheme.typography.labelMedium)
                FolderPickRow("Leave in place", selected = folderId == null, onClick = { folderId = null })
                folders.forEach { folder ->
                    FolderPickRow(
                        folder.name,
                        selected = folderId == folder.id,
                        onClick = { folderId = folder.id },
                    )
                }
            }
        }
    }
}

@Composable
private fun FolderPickRow(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth(),
    ) {
        RadioButton(
            selected = selected,
            onClick = onClick,
            colors = RadioButtonDefaults.colors(selectedColor = MaterialTheme.colorScheme.primary),
        )
        Spacer(Modifier.width(4.dp))
        Text(label, style = MaterialTheme.typography.bodyLarge)
    }
}
