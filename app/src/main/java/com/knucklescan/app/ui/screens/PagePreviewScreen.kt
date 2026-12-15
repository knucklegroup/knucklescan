package com.knucklescan.app.ui.screens

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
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
import com.knucklescan.app.ui.components.SegmentedControl
import com.knucklescan.app.ui.components.ToolButton
import com.knucklescan.app.ui.icons.Close
import com.knucklescan.app.ui.icons.Crop
import com.knucklescan.app.ui.icons.Delete
import com.knucklescan.app.ui.icons.Rotate
import com.knucklescan.scanner.ColorMode

// Page preview: the processed page large, with its mode and crop state.
// From here the user adjusts the crop, deletes the page, or goes back
// to the batch. Export stays at batch level.

@Composable
fun PagePreviewScreen(
    image: Bitmap?,
    title: String,
    meta: String,
    filter: ColorMode,
    busy: Boolean,
    onBack: () -> Unit,
    onAdjust: () -> Unit,
    onRotate: () -> Unit,
    onFilter: (ColorMode) -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = onBack)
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
        // Every tool carries a caption, and the filter is an explicit
        // Color / Gray / B&W strip instead of a mystery cycling icon.
        Column(Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
            Text(
                "Filter",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp),
            )
            SegmentedControl(
                options = ColorMode.entries,
                selected = filter,
                label = {
                    when (it) {
                        ColorMode.COLOR -> "Color"
                        ColorMode.GRAYSCALE -> "Gray"
                        ColorMode.BLACK_AND_WHITE -> "B&W"
                        ColorMode.ORIGINAL -> "Original"
                    }
                },
                onSelect = onFilter,
                enabled = !busy,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp),
            )
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ToolButton(Rotate, "Rotate", onRotate, enabled = !busy)
                ToolButton(Crop, "Adjust", onAdjust, enabled = !busy, emphasized = true)
                ToolButton(Delete, "Delete", onDelete)
            }
        }
    }
}
