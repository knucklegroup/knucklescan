package com.knucklescan.app.ui.screens

import android.graphics.Bitmap
import android.graphics.Matrix
import androidx.activity.compose.BackHandler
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
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import com.knucklescan.app.ui.icons.Back
import com.knucklescan.app.ui.icons.Check
import com.knucklescan.app.ui.icons.Rotate
import com.knucklescan.app.ui.icons.ScanCorners
import com.knucklescan.scanner.Point
import com.knucklescan.scanner.Quad
import com.knucklescan.scanner.createQuad
import kotlin.math.hypot

// Crop screen: the source frame with four draggable corner handles.
// One finger on a handle moves it; pinch zooms up to 5x and one finger
// pans while zoomed in. Rotate turns the working view 90 degrees at a
// time; Apply folds the rotation into the page and re-extracts.

private const val MIN_SCALE = 1f
private const val MAX_SCALE = 5f

@Composable
fun CropScreen(
    image: Bitmap?,
    initial: Quad,
    onApply: (Quad, Int) -> Unit,
    onBack: () -> Unit,
    onRetake: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // System back only closes the screen; the page is kept. Deleting is
    // always the explicit retake action.
    BackHandler(onBack = onBack)
    var corners by remember(initial) {
        mutableStateOf(listOf(initial.topLeft, initial.topRight, initial.bottomRight, initial.bottomLeft))
    }
    var scale by remember { mutableStateOf(MIN_SCALE) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    // Quarter-turns of the working view, clockwise. Folded into the page on Apply.
    var turns by remember { mutableStateOf(0) }
    val scaleRef = rememberUpdatedState(scale)
    val offsetRef = rememberUpdatedState(offset)
    val cornersRef = rememberUpdatedState(corners)
    val density = LocalDensity.current
    val touchSlop = with(density) { 48.dp.toPx() }

    val viewImage = remember(image, turns) {
        if (image == null || turns == 0) image else rotateClockwise(image, turns)
    }
    val viewAspect = if (viewImage != null && viewImage.height > 0) {
        viewImage.width.toFloat() / viewImage.height.toFloat()
    } else {
        1f
    }

    Column(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        BoxWithConstraints(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(Color.Black),
        ) {
            val boxW = with(density) { maxWidth.toPx() }
            val boxH = with(density) { maxHeight.toPx() }
            // Fit the page into the box, centered; the quad lives in that rect.
            val fittedW = minOf(boxW, boxH * viewAspect)
            val fittedH = minOf(boxH, boxW / viewAspect)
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
                    if (viewImage != null) {
                        Image(
                            bitmap = viewImage.asImageBitmap(),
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
                }
                // Handles stay a constant screen size however far the zoom goes.
                CropCanvas(
                    quad = createQuad(corners),
                    scale = scale,
                    offset = offset,
                    modifier = Modifier.size(fittedWdp, fittedHdp),
                )
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(Back, contentDescription = "Back, keep this page")
            }
            IconButton(
                onClick = {
                    corners = corners.map { Point(1.0 - it.y, it.x) }
                    scale = MIN_SCALE
                    offset = Offset.Zero
                    turns = (turns + 1) % 4
                },
            ) {
                Icon(Rotate, contentDescription = "Rotate 90 degrees")
            }
            IconButton(onClick = onRetake) {
                Icon(ScanCorners, contentDescription = "Retake, discard this page")
            }
            FilledIconButton(
                onClick = { onApply(createQuad(corners), turns * 90) },
                colors = IconButtonDefaults.filledIconButtonColors(
                    containerColor = MaterialTheme.colorScheme.onBackground,
                    contentColor = MaterialTheme.colorScheme.background,
                ),
            ) {
                Icon(Check, contentDescription = "Apply crop")
            }
        }
    }
}

private fun rotateClockwise(source: Bitmap, turns: Int): Bitmap {
    val matrix = Matrix().apply { postRotate(90f * turns) }
    return Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
}

@Composable
private fun CropCanvas(quad: Quad, scale: Float, offset: Offset, modifier: Modifier = Modifier) {
    val pts = listOf(quad.topLeft, quad.topRight, quad.bottomRight, quad.bottomLeft)
    Canvas(modifier) {
        val px = pts.map {
            Offset(
                (it.x * size.width * scale + offset.x).toFloat(),
                (it.y * size.height * scale + offset.y).toFloat(),
            )
        }
        for (i in px.indices) drawLine(Color.White, px[i], px[(i + 1) % 4], strokeWidth = 4f)
        px.forEach { drawCircle(Color.White, radius = 18f, center = it) }
    }
}
