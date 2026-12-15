package com.knucklescan.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.knucklescan.app.ui.components.OutlineButton
import com.knucklescan.app.ui.components.PrimaryButton
import com.knucklescan.app.ui.components.SectionTitle
import com.knucklescan.app.ui.components.SegmentedControl
import com.knucklescan.app.ui.state.ExportFormat
import com.knucklescan.app.ui.state.ExportOptions
import androidx.compose.ui.graphics.Color

// Export: format, file name, and the OCR text layer. One primary action;
// the result is written to the Library.

private val Formats = listOf(ExportFormat.PDF, ExportFormat.JPEG)

@Composable
fun ExportScreen(
    options: ExportOptions,
    pageCount: Int,
    saving: Boolean,
    error: String?,
    onChange: (ExportOptions) -> Unit,
    onSave: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        SectionTitle(if (saving) "Saving…" else "Export ($pageCount pages)")
        if (error != null) {
            Text(
                error,
                style = MaterialTheme.typography.bodyMedium,
                color = Color.Red,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
        }
        Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            SegmentedControl(
                options = Formats,
                selected = options.format,
                label = { if (it == ExportFormat.PDF) "PDF" else "JPEG" },
                onSelect = { onChange(options.copy(format = it)) },
            )
            OutlinedTextField(
                value = options.fileName,
                onValueChange = { onChange(options.copy(fileName = it)) },
                label = { Text("File name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(
                    checked = options.ocrEnabled,
                    onCheckedChange = { onChange(options.copy(ocrEnabled = it)) },
                    colors = CheckboxDefaults.colors(
                        checkedColor = MaterialTheme.colorScheme.primary,
                    ),
                )
                Text("Searchable text (on-device OCR)", style = MaterialTheme.typography.bodyMedium)
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.End),
        ) {
            OutlineButton("Cancel", onCancel)
            PrimaryButton("Save", onSave)
        }
    }
}
