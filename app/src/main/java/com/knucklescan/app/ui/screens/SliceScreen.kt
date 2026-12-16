package com.knucklescan.app.ui.screens

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.knucklescan.app.ui.components.PrimaryButton
import com.knucklescan.app.ui.components.RowIconButton
import com.knucklescan.app.ui.icons.Close
import com.knucklescan.app.ui.icons.Split

// Slice editor: drag the cut line (or nudge the slider) to split one page
// into two. A vertical cut makes left/right pages, a horizontal cut makes
// top/bottom pages. The original page is replaced by the two halves.

/** Cut-line travel, kept clear of the page edges so halves stay usable. */
private const val MIN_RATIO = 0.15f
private const val MAX_RATIO = 0.85f

@Composable
fun SliceScreen(
    bitmap: Bitmap?,
    busy: Boolean,
    notice: String?,
    onConfirm: (vertical: Boolean, ratio: Float) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // System back only closes the editor; the page is kept whole.
    BackHandler(onBack = onBack)
    var vertical by remember { mutableStateOf(true) }
    var ratio by remember { mutableFloatStateOf(0.5f) }
    val density = LocalDensity.current

    val halfLabels = if (bitmap != null) {
        if (vertical) {
            val left = (bitmap.width * ratio).toInt()
            "Left ${left}x${bitmap.height} · Right ${bitmap.width - left}x${bitmap.height}"
        } else {
            val top = (bitmap.height * ratio).toInt()
            "Top ${bitmap.width}x$top · Bottom ${bitmap.width}x${bitmap.height - top}"
        }
    } else {
        ""
    }

    Column(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Row(
            Modifier.fillMaxWidth().padding(start = 4.dp, end = 16.dp, top = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RowIconButton(Close, "Back to pages", onBack)
            Column(Modifier.weight(1f)) {
                Text("Slice page", style = MaterialTheme.typography.titleMedium)
                Text(
                    (if (vertical) "Vertical cut: left + right pages" else "Horizontal cut: top + bottom pages") +
                        (notice?.let { " · $it" } ?: ""),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(
                onClick = { vertical = true },
                enabled = !busy,
            ) {
                Icon(
                    Split,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp).rotate(90f),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    "Vertical",
                    style = MaterialTheme.typography.labelLarge,
                    color = if (vertical) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            }
            TextButton(
                onClick = { vertical = false },
                enabled = !busy,
            ) {
                Icon(
                    Split,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    "Horizontal",
                    style = MaterialTheme.typography.labelLarge,
                    color = if (!vertical) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            }
        }
        BoxWithConstraints(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(Color.Black),
            contentAlignment = Alignment.Center,
        ) {
            val image = bitmap?.asImageBitmap()
            if (image != null && bitmap != null) {
                val boxW = with(density) { maxWidth.toPx() }
                val boxH = with(density) { maxHeight.toPx() }
                val aspect = bitmap.width.toFloat() / bitmap.height.toFloat()
                // Fit the page into the box, centered; the cut lives in that rect.
                val fittedW = minOf(boxW, boxH * aspect)
                val fittedH = minOf(boxH, boxW / aspect)
                val fittedWdp = with(density) { fittedW.toDp() }
                val fittedHdp = with(density) { fittedH.toDp() }
                androidx.compose.foundation.layout.Box(
                    Modifier
                        .size(fittedWdp, fittedHdp)
                        .pointerInput(vertical, fittedW, fittedH) {
                            awaitEachGesture {
                                // Down sets the cut; dragging slides it.
                                val down = awaitFirstDown()
                                val first = if (vertical) {
                                    down.position.x / fittedW
                                } else {
                                    down.position.y / fittedH
                                }
                                ratio = first.coerceIn(MIN_RATIO, MAX_RATIO)
                                down.consume()
                                while (true) {
                                    val event = awaitPointerEvent()
                                    val change = event.changes.firstOrNull { it.id == down.id }
                                    if (change == null || !change.pressed) break
                                    val next = if (vertical) {
                                        change.position.x / fittedW
                                    } else {
                                        change.position.y / fittedH
                                    }
                                    ratio = next.coerceIn(MIN_RATIO, MAX_RATIO)
                                    change.consume()
                                }
                            }
                        },
                ) {
                    Image(
                        bitmap = image,
                        contentDescription = null,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.FillBounds,
                    )
                    Canvas(Modifier.fillMaxSize()) {
                        val dash = PathEffect.dashPathEffect(floatArrayOf(14f, 10f), 0f)
                        if (vertical) {
                            val x = size.width * ratio
                            drawLine(Color.Black, Offset(x, 0f), Offset(x, size.height), strokeWidth = 5f)
                            drawLine(
                                Color.White, Offset(x, 0f), Offset(x, size.height),
                                strokeWidth = 2.5f, pathEffect = dash,
                            )
                            drawCircle(Color.White, 16f, Offset(x, size.height / 2f))
                            drawCircle(Color.Black, 16f, Offset(x, size.height / 2f), style = Stroke(4f))
                        } else {
                            val y = size.height * ratio
                            drawLine(Color.Black, Offset(0f, y), Offset(size.width, y), strokeWidth = 5f)
                            drawLine(
                                Color.White, Offset(0f, y), Offset(size.width, y),
                                strokeWidth = 2.5f, pathEffect = dash,
                            )
                            drawCircle(Color.White, 16f, Offset(size.width / 2f, y))
                            drawCircle(Color.Black, 16f, Offset(size.width / 2f, y), style = Stroke(4f))
                        }
                    }
                }
            } else {
                Text(
                    "Loading page…",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White,
                )
            }
        }
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
            Text(
                halfLabels,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Slider(
                value = ratio,
                onValueChange = { ratio = it.coerceIn(MIN_RATIO, MAX_RATIO) },
                valueRange = MIN_RATIO..MAX_RATIO,
                enabled = !busy && bitmap != null,
            )
            Spacer(Modifier.height(4.dp))
            PrimaryButton(
                "Slice into 2 pages",
                { onConfirm(vertical, ratio) },
                Modifier.fillMaxWidth(),
            )
        }
    }
}
