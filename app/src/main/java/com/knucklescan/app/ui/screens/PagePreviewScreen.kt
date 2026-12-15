package com.knucklescan.app.ui.screens

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import com.knucklescan.app.ui.components.RowIconButton
import com.knucklescan.app.ui.icons.Adjustments
import com.knucklescan.app.ui.icons.Close
import com.knucklescan.app.ui.icons.Crop
import com.knucklescan.app.ui.icons.Delete
import com.knucklescan.app.ui.icons.Rotate

// Page preview: the processed page large, with its mode and crop state.
// From here the user adjusts the crop, deletes the page, or goes back
// to the batch. Export stays at batch level.

@Composable
fun PagePreviewScreen(
    image: Bitmap?,
    title: String,
    meta: String,
    filterLabel: String,
    busy: Boolean,
    onBack: () -> Unit,
    onAdjust: () -> Unit,
    onRotate: () -> Unit,
    onFilter: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Row(
            Modifier.fillMaxWidth().padding(start = 4.dp, end = 16.dp, top = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RowIconButton(Close, "Back to pages", onBack)
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(
                    meta,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Box(
            Modifier.weight(1f).fillMaxWidth().background(Color.Black),
            contentAlignment = Alignment.Center,
        ) {
            if (image != null) {
                Image(
                    bitmap = image.asImageBitmap(),
                    contentDescription = title,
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
        // Current mode stays visible in the header meta line above.
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onDelete) {
                Icon(Delete, contentDescription = "Delete page")
            }
            IconButton(onClick = onRotate) {
                Icon(Rotate, contentDescription = "Rotate 90 degrees")
            }
            IconButton(onClick = onFilter, enabled = !busy) {
                Icon(Adjustments, contentDescription = "Filter, currently $filterLabel")
            }
            FilledIconButton(
                onClick = onAdjust,
                enabled = !busy,
                colors = IconButtonDefaults.filledIconButtonColors(
                    containerColor = MaterialTheme.colorScheme.onBackground,
                    contentColor = MaterialTheme.colorScheme.background,
                ),
            ) {
                Icon(Crop, contentDescription = "Adjust crop")
            }
        }
    }
}
