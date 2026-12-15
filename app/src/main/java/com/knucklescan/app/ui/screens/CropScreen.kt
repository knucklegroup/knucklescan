package com.knucklescan.app.ui.screens

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitTouchSlopOrCancellation
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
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
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.knucklescan.app.ui.components.OutlineButton
import com.knucklescan.app.ui.components.PrimaryButton
import com.knucklescan.scanner.Point
import com.knucklescan.scanner.Quad
import com.knucklescan.scanner.createQuad
import kotlin.math.hypot

// Crop screen: the source frame with four draggable corner handles.
// One finger on a handle moves it; pinch zooms up to 5x and one finger
// pans while zoomed in. Pinching back out resets the view.

private const val MIN_SCALE = 1f
private const val MAX_SCALE = 5f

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
    var scale by remember { mutableStateOf(MIN_SCALE) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    val scaleRef = rememberUpdatedState(scale)
    val offsetRef = rememberUpdatedState(offset)
    val cornersRef = rememberUpdatedState(corners)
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
            val originX = (boxW - fittedW) / 2f
            val originY = (boxH - fittedH) / 2f
            val fittedWdp = with(density) { fittedW.toDp() }
            val fittedHdp = with(density) { fittedH.toDp() }

            fun screenToContent(pos: Offset, s: Float, o: Offset): Offset =
                Offset((pos.x - originX - o.x) / s, (pos.y - originY - o.y) / s)

            fun clampOffset(o: Offset, s: Float): Offset {
                if (s <= MIN_SCALE) return Offset.Zero
                val maxX = (fittedW * s - fittedW) / 2f
                val maxY = (fittedH * s - fittedH) / 2f
                return Offset(o.x.coerceIn(-maxX, maxX), o.y.coerceIn(-maxY, maxY))
            }

            Box(
                Modifier
                    .fillMaxSize()
                    .pointerInput(fittedW, fittedH, originX, originY) {
                        awaitEachGesture {
                            var s = scaleRef.value
                            var o = offsetRef.value
                            val down = awaitFirstDown()
                            val startLocal = screenToContent(down.position, s, o)
                            val nearest = cornersRef.value.indices.minByOrNull { i ->
                                val p = cornersRef.value[i]
                                hypot(
                                    (p.x * fittedW - startLocal.x) * s,
                                    (p.y * fittedH - startLocal.y) * s,
                                )
                            }
                            val corner = nearest?.takeIf { i ->
                                val p = cornersRef.value[i]
                                hypot(
                                    (p.x * fittedW - startLocal.x) * s,
                                    (p.y * fittedH - startLocal.y) * s,
                                ) < touchSlop
                            }
                            if (corner != null) {
                                val slop = awaitTouchSlopOrCancellation(down.id) { change, _ ->
                                    change.consume()
                                }
                                if (slop != null) {
                                    while (true) {
                                        val event = awaitPointerEvent()
                                        val change = event.changes.firstOrNull { it.id == down.id }
                                        if (change == null || !change.pressed) break
                                        val c = screenToContent(change.position, s, o)
                                        val nx = (c.x / fittedW).toDouble().coerceIn(0.0, 1.0)
                                        val ny = (c.y / fittedH).toDouble().coerceIn(0.0, 1.0)
                                        corners = cornersRef.value.toMutableList()
                                            .also { it[corner] = Point(nx, ny) }
                                        change.consume()
                                    }
                                }
                            } else {
                                while (true) {
                                    val event = awaitPointerEvent()
                                    if (event.changes.all { !it.pressed }) break
                                    val newScale = (s * event.calculateZoom())
                                        .coerceIn(MIN_SCALE, MAX_SCALE)
                                    o = clampOffset((o + event.calculatePan()) * (newScale / s), newScale)
                                    s = newScale
                                    scale = s
                                    offset = o
                                    event.changes.forEach { it.consume() }
                                }
                            }
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    Modifier
                        .size(fittedWdp, fittedHdp)
                        .graphicsLayer(
                            scaleX = scale,
                            scaleY = scale,
                            translationX = offset.x,
                            translationY = offset.y,
                            transformOrigin = TransformOrigin(0f, 0f),
                        ),
                ) {
                    if (image != null) {
                        Image(
                            bitmap = image.asImageBitmap(),
                            contentDescription = "Page to adjust",
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        Text(
                            "Loading…",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White,
                            modifier = Modifier.align(Alignment.Center),
                        )
                    }
                    CropCanvas(
                        quad = createQuad(corners),
                        modifier = Modifier.fillMaxSize(),
                    )
                }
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
