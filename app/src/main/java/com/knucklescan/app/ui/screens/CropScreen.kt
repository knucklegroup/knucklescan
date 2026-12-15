package com.knucklescan.app.ui.screens

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.knucklescan.app.ui.components.OutlineButton
import com.knucklescan.app.ui.components.PrimaryButton
import com.knucklescan.scanner.Point
import com.knucklescan.scanner.Quad
import com.knucklescan.scanner.createQuad
import kotlin.math.hypot

// Crop screen: the processed page with four draggable corner handles.
// Dragging a handle re-fits the perspective quad; Apply re-runs extraction
// from the saved source frame.

@Composable
fun CropScreen(
    image: Bitmap?,
    initial: Quad,
    onApply: (Quad) -> Unit,
    onRetake: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var corners by remember(initial) {
        mutableStateOf(listOf(initial.topLeft, initial.topRight, initial.bottomRight, initial.bottomLeft))
    }
    var dragCorner by remember { mutableStateOf<Int?>(null) }
    val density = LocalDensity.current
    val touchSlop = with(density) { 48.dp.toPx() }

    Column(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        BoxWithConstraints(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(Color.Black),
        ) {
            val boxW = with(density) { maxWidth.toPx() }
            val boxH = with(density) { maxHeight.toPx() }
            val aspect = if (image != null && image.height > 0) {
                image.width.toFloat() / image.height.toFloat()
            } else {
                1f
            }
            // Fit the page into the box, centered; the quad lives in that rect.
            val fittedW = minOf(boxW, boxH * aspect)
            val fittedH = minOf(boxH, boxW / aspect)
            val offsetX = (boxW - fittedW) / 2f
            val offsetY = (boxH - fittedH) / 2f
            val fittedWdp = with(density) { fittedW.toDp() }
            val fittedHdp = with(density) { fittedH.toDp() }

            Box(
                Modifier
                    .fillMaxSize()
                    .pointerInput(fittedW, fittedH, offsetX, offsetY) {
                        detectDragGestures(
                            onDragStart = { start ->
                                val local = Offset(start.x - offsetX, start.y - offsetY)
                                val nearest = corners.indices.minByOrNull { i ->
                                    val p = corners[i]
                                    hypot(
                                        p.x * fittedW - local.x,
                                        p.y * fittedH - local.y,
                                    )
                                }
                                dragCorner = nearest?.takeIf { i ->
                                    val p = corners[i]
                                    hypot(
                                        p.x * fittedW - local.x,
                                        p.y * fittedH - local.y,
                                    ) < touchSlop
                                }
                            },
                            onDrag = { change, _ ->
                                dragCorner?.let { i ->
                                    val nx = ((change.position.x - offsetX) / fittedW)
                                        .toDouble().coerceIn(0.0, 1.0)
                                    val ny = ((change.position.y - offsetY) / fittedH)
                                        .toDouble().coerceIn(0.0, 1.0)
                                    corners = corners.toMutableList().also { it[i] = Point(nx, ny) }
                                }
                                change.consume()
                            },
                            onDragEnd = { dragCorner = null },
                            onDragCancel = { dragCorner = null },
                        )
                    },
                contentAlignment = Alignment.Center,
            ) {
                if (image != null) {
                    Image(
                        bitmap = image.asImageBitmap(),
                        contentDescription = "Page to adjust",
                        modifier = Modifier.size(fittedWdp, fittedHdp),
                    )
                } else {
                    Text(
                        "Loading…",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White,
                    )
                }
                CropCanvas(
                    quad = createQuad(corners),
                    modifier = Modifier.size(fittedWdp, fittedHdp),
                )
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.End),
        ) {
            OutlineButton("Retake", onRetake)
            PrimaryButton("Apply", { onApply(createQuad(corners)) })
        }
    }
}

@Composable
private fun CropCanvas(quad: Quad, modifier: Modifier = Modifier) {
    val pts = listOf(quad.topLeft, quad.topRight, quad.bottomRight, quad.bottomLeft)
    Canvas(modifier) {
        val px = pts.map { Offset((it.x * size.width).toFloat(), (it.y * size.height).toFloat()) }
        for (i in px.indices) drawLine(Color.White, px[i], px[(i + 1) % 4], strokeWidth = 4f)
        px.forEach { drawCircle(Color.White, radius = 18f, center = it) }
    }
}
