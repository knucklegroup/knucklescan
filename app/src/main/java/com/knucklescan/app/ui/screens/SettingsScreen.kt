package com.knucklescan.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.knucklescan.app.data.OcrLanguageStore
import com.knucklescan.app.ui.components.PrimaryButton
import com.knucklescan.app.ui.components.SectionTitle
import com.knucklescan.app.ui.components.SegmentedControl
import com.knucklescan.scanner.ColorMode

// Settings: default enhancement, OCR toggle, JPEG quality, OCR languages.
// Everything else stays automatic, in the FairScan spirit.

private val Modes = listOf(ColorMode.COLOR, ColorMode.GRAYSCALE, ColorMode.BLACK_AND_WHITE)
private val Qualities = listOf(70, 85, 95)

@Composable
fun SettingsScreen(
    defaultMode: ColorMode,
    ocrEnabled: Boolean,
    jpegQuality: Int,
    ocrLangs: Set<String>,
    downloadingLang: String?,
    langError: String?,
    onModeChange: (ColorMode) -> Unit,
    onOcrChange: (Boolean) -> Unit,
    onQualityChange: (Int) -> Unit,
    onToggleLang: (String) -> Unit,
    onRemote: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        SectionTitle("Settings")
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Default enhancement", style = MaterialTheme.typography.bodyLarge)
                SegmentedControl(
                    options = Modes,
                    selected = defaultMode,
                    label = {
                        when (it) {
                            ColorMode.COLOR -> "Color"
                            ColorMode.GRAYSCALE -> "Gray"
                            ColorMode.BLACK_AND_WHITE -> "B&W"
                            ColorMode.ORIGINAL -> "Original"
                        }
                    },
                    onSelect = onModeChange,
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(
                    checked = ocrEnabled,
                    onCheckedChange = onOcrChange,
                    colors = CheckboxDefaults.colors(
                        checkedColor = MaterialTheme.colorScheme.primary,
                    ),
                )
                Text("Searchable text (on-device OCR)", style = MaterialTheme.typography.bodyMedium)
            }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("JPEG quality", style = MaterialTheme.typography.bodyLarge)
                SegmentedControl(
                    options = Qualities,
                    selected = jpegQuality,
                    label = { "$it" },
                    onSelect = onQualityChange,
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("OCR languages", style = MaterialTheme.typography.bodyLarge)
                OcrLanguageStore.SUPPORTED.forEach { (code, name) ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            checked = code in ocrLangs,
                            onCheckedChange = { onToggleLang(code) },
                            enabled = downloadingLang == null,
                            colors = CheckboxDefaults.colors(
                                checkedColor = MaterialTheme.colorScheme.primary,
                            ),
                        )
                        Text(
                            name + if (downloadingLang == code) " — downloading…" else "",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
                if (langError != null) {
                    Text(
                        langError,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
            Text(
                "All processing happens on this device. Nothing is uploaded. " +
                    "Extra language files download only when you tap them.",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Row(
            Modifier.fillMaxWidth().padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.End),
        ) {
            TextButton(onClick = onRemote) { Text("Remote backup") }
            PrimaryButton("Done", onBack)
        }
    }
}
