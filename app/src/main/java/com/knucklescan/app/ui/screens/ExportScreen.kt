package com.knucklescan.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.knucklescan.app.ui.components.RowIconButton
import com.knucklescan.app.ui.components.SegmentedControl
import com.knucklescan.app.export.parseTargetBytes
import com.knucklescan.app.ui.icons.Check
import com.knucklescan.app.ui.icons.Close
import com.knucklescan.app.ui.icons.FileText
import com.knucklescan.app.ui.icons.Image
import com.knucklescan.app.ui.icons.Printer
import com.knucklescan.app.ui.state.ExportFormat
import com.knucklescan.app.ui.state.ExportOptions

// Export sheet: format cards, filename, and options. The result lands in
// Download/knucklescan and appears in the library.

@Composable
fun ExportScreen(
    options: ExportOptions,
    pageCount: Int,
    saving: Boolean,
    error: String?,
    suggestion: String?,
    onUseSuggestion: () -> Unit,
    onChange: (ExportOptions) -> Unit,
    onSave: () -> Unit,
    onPrint: () -> Unit,
    printing: Boolean = false,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier.fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, top = 8.dp),
        ) {
            RowIconButton(Close, "Cancel export", onCancel)
            Text(
                if (saving) "Saving…" else "Export",
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.weight(1f).padding(start = 8.dp),
            )
            if (!saving && !printing) {
                RowIconButton(Printer, "Print pages", onPrint)
            }
            RowIconButton(Check, "Save export", onSave)
        }
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Spacer(Modifier.height(4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                FormatCard(
                    title = "PDF",
                    subtitle = if (options.ocrEnabled) "Searchable" else "Image only",
                    icon = { Icon(FileText, contentDescription = null) },
                    selected = options.format == ExportFormat.PDF,
                    onClick = { onChange(options.copy(format = ExportFormat.PDF)) },
                    modifier = Modifier.weight(1f),
                )
                FormatCard(
                    title = "JPEG",
                    subtitle = if (pageCount == 1) "Single image" else "One file per page",
                    icon = { Icon(Image, contentDescription = null) },
                    selected = options.format == ExportFormat.JPEG,
                    onClick = { onChange(options.copy(format = ExportFormat.JPEG)) },
                    modifier = Modifier.weight(1f),
                )
            }
            Text(
                if (options.format == ExportFormat.PDF) {
                    "All $pageCount pages in one file, saved to Downloads."
                } else {
                    "Each of the $pageCount pages saved as its own file."
                },
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text("File name", style = MaterialTheme.typography.labelMedium)
            if (suggestion != null && suggestion != options.fileName) {
                TextButton(onClick = onUseSuggestion) {
                    Text("Use suggestion: $suggestion")
                }
            }
            OutlinedTextField(
                value = options.fileName,
                onValueChange = { onChange(options.copy(fileName = it)) },
                singleLine = true,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth(),
            )
            if (options.format == ExportFormat.PDF) {
                var reveal by remember { mutableStateOf(false) }
                Text("Password (optional)", style = MaterialTheme.typography.labelMedium)
                OutlinedTextField(
                    value = options.password,
                    onValueChange = { onChange(options.copy(password = it.take(64))) },
                    singleLine = true,
                    shape = MaterialTheme.shapes.medium,
                    visualTransformation = if (reveal) {
                        androidx.compose.ui.text.input.VisualTransformation.None
                    } else {
                        androidx.compose.ui.text.input.PasswordVisualTransformation()
                    },
                    trailingIcon = {
                        androidx.compose.material3.TextButton(onClick = { reveal = !reveal }) {
                            Text(if (reveal) "Hide" else "Show")
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            Text("Max file size (optional)", style = MaterialTheme.typography.labelMedium)
            Text(
                "Shrinks the output to fit under this size. Empty means original quality.",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                val target = options.targetBytes
                var mega by remember(options.targetBytes) {
                    mutableStateOf(target == null || target >= 1024 * 1024)
                }
                OutlinedTextField(
                    value = target?.let {
                        val v = if (mega) it.toDouble() / (1024 * 1024) else it.toDouble() / 1024
                        if (v >= 100) v.toInt().toString() else v.toString()
                    }.orEmpty(),
                    onValueChange = { onChange(options.copy(targetBytes = parseTargetBytes(it, mega))) },
                    placeholder = { Text(if (mega) "e.g. 5" else "e.g. 500") },
                    singleLine = true,
                    shape = MaterialTheme.shapes.medium,
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                        keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal,
                    ),
                    modifier = Modifier.weight(1f),
                )
                SegmentedControl(
                    options = listOf("MB", "KB"),
                    selected = if (mega) "MB" else "KB",
                    label = { it },
                    onSelect = { mega = it == "MB" },
                )
            }
            Text("Options", style = MaterialTheme.typography.labelMedium)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    "Searchable text (on-device OCR)",
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(12.dp))
                Switch(
                    checked = options.ocrEnabled,
                    onCheckedChange = { onChange(options.copy(ocrEnabled = it)) },
                    colors = SwitchDefaults.colors(
                        checkedTrackColor = MaterialTheme.colorScheme.primary,
                        checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                        uncheckedTrackColor = MaterialTheme.colorScheme.outline,
                        uncheckedThumbColor = MaterialTheme.colorScheme.surfaceVariant,
                    ),
                )
            }
            if (error != null) {
                Text(error, style = MaterialTheme.typography.bodyMedium, color = Color.Red)
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun FormatCard(
    title: String,
    subtitle: String,
    icon: @Composable () -> Unit,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .border(
                width = if (selected) 2.dp else 1.dp,
                color = if (selected) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.outline,
                shape = MaterialTheme.shapes.large,
            )
            .clickable(onClick = onClick)
            .padding(16.dp),
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        Text(
            subtitle,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(24.dp))
        icon()
    }
}
