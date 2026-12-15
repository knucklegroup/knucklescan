package com.knucklescan.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.knucklescan.app.data.RemoteConfig
import com.knucklescan.app.ui.state.SyncStatus
import com.knucklescan.app.ui.components.PrimaryButton
import com.knucklescan.app.ui.components.RowIconButton
import com.knucklescan.app.ui.components.SegmentedControl
import com.knucklescan.app.ui.icons.Back

// Bring-your-own-server backup: WebDAV (Nextcloud, ownCloud) or any
// S3-compatible store (MinIO, garage, AWS). Keys stay in app-private
// storage on this device; documents upload only when you send them.
@Composable
fun RemoteScreen(
    config: RemoteConfig,
    busy: Boolean,
    result: String?,
    status: SyncStatus,
    files: List<String>,
    filesBusy: Boolean,
    onRefreshFiles: () -> Unit,
    onSave: (RemoteConfig) -> Unit,
    onTest: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var type by remember(config) { mutableStateOf(config.type) }
    var endpoint by remember(config) { mutableStateOf(config.endpoint) }
    var bucket by remember(config) { mutableStateOf(config.bucket) }
    var username by remember(config) { mutableStateOf(config.username) }
    var secret by remember(config) { mutableStateOf(config.secret) }
    var region by remember(config) { mutableStateOf(config.region) }
    var autoSend by remember(config) { mutableStateOf(config.autoSend) }

    fun current() = RemoteConfig(
        type = type,
        endpoint = endpoint.trim(),
        bucket = bucket.trim(),
        username = username.trim(),
        secret = secret,
        region = region.trim().ifBlank { "us-east-1" },
        autoSend = autoSend,
    )

    Column(modifier.fillMaxSize().background(color = MaterialTheme.colorScheme.background)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().padding(start = 4.dp, end = 16.dp, top = 8.dp),
        ) {
            RowIconButton(Back, "Back", onBack)
            Text("Remote backup", style = MaterialTheme.typography.titleLarge)
        }
        val statusColor = when (status) {
            SyncStatus.SYNCED -> Color(0xFF66BB6A)
            SyncStatus.UNSYNCED -> Color(0xFFF9A625)
            SyncStatus.NOT_CONNECTED -> Color(0xFFC62828)
        }
        val statusLabel = when (status) {
            SyncStatus.SYNCED -> "Synced"
            SyncStatus.UNSYNCED -> "Unsynced"
            SyncStatus.NOT_CONNECTED -> "Not Connected"
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(10.dp)
                    .background(statusColor, CircleShape),
            ) {}
            Text(
                statusLabel,
                style = MaterialTheme.typography.labelMedium,
                color = statusColor,
            )
        }
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Type", style = MaterialTheme.typography.labelMedium)
            SegmentedControl(
                options = listOf("webdav", "s3"),
                selected = type,
                label = { if (it == "s3") "S3" else "WebDAV" },
                onSelect = { type = it },
                enabled = !busy,
            )
            OutlinedTextField(
                value = endpoint,
                onValueChange = { endpoint = it },
                label = {
                    Text(if (type == "s3") "Endpoint (https://…)" else "WebDAV URL (https://…/remote.php/dav/…)")
                },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = bucket,
                onValueChange = { bucket = it },
                label = { Text(if (type == "s3") "Bucket" else "Subfolder (optional)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            if (type == "s3") {
                OutlinedTextField(
                    value = region,
                    onValueChange = { region = it },
                    label = { Text("Region") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            OutlinedTextField(
                value = username,
                onValueChange = { username = it },
                label = { Text(if (type == "s3") "Access key" else "User") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = secret,
                onValueChange = { secret = it },
                label = { Text(if (type == "s3") "Secret key" else "Password") },
                singleLine = true,
                visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
                modifier = Modifier.fillMaxWidth(),
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Send new exports automatically", Modifier.weight(1f))
                Switch(
                    checked = autoSend,
                    onCheckedChange = { autoSend = it },
                    enabled = !busy,
                    colors = SwitchDefaults.colors(
                        checkedTrackColor = MaterialTheme.colorScheme.primary,
                        checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                )
            }
            if (result != null) {
                Text(result, style = MaterialTheme.typography.labelMedium)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (filesBusy) "Remote files" else "Remote files (${files.size})",
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = onRefreshFiles, enabled = !busy && !filesBusy) {
                    Text("Refresh")
                }
            }
            if (filesBusy) {
                Text(
                    "Loading…",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else if (files.isEmpty()) {
                Text(
                    "No files shown. Save, then Refresh.",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                files.take(100).forEach { name ->
                    Text(
                        name,
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Text(
                "Keys never leave this device except to sign your own uploads.",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Row(
            Modifier.fillMaxWidth().padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.End),
        ) {
            TextButton(onClick = onTest, enabled = !busy) { Text("Test") }
            PrimaryButton("Save", { onSave(current()) })
        }
    }
}
