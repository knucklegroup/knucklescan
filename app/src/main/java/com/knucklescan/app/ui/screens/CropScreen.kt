package com.knucklescan.app.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.knucklescan.app.ui.components.OutlineButton
import com.knucklescan.app.ui.components.PrimaryButton
import com.knucklescan.scanner.Point
import com.knucklescan.scanner.Quad
import com.knucklescan.scanner.createQuad
import kotlin.math.hypot

// Crop screen: the captured frame with four draggable corner handles.
// Dragging a handle re-fits the perspective quad; Apply re-runs extraction.

@Composable
fun CropScreen(
    initial: Quad,
    onApply: (Quad) -> Unit,
    onRetake: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var corners by remember(initial) {
        mutableStateOf(listOf(initial.topLeft, initial.topRight, initial.bottomRight, initial.bottomLeft))
    }
    var dragCorner by remember { mutableStateOf<Int?>(null) }
    Column(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        var frameSize by remember { mutableStateOf(IntSize.Zero) }
        val touchSlop = with(LocalDensity.current) { 48.dp.toPx() }
        Box(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(Color.Black)
                .onSizeChanged { frameSize = it }
                .pointerInput(frameSize) {
                    detectDragGestures(
                        onDragStart = { start ->
                            val nearest = corners.indices.minByOrNull { i ->
                                val p = corners[i]
                                val dx = p.x * frameSize.width - start.x
                                val dy = p.y * frameSize.height - start.y
                                hypot(dx, dy)
                            }
                            dragCorner = nearest?.takeIf { i ->
                                val p = corners[i]
                                hypot(
                                    p.x * frameSize.width - start.x,
                                    p.y * frameSize.height - start.y,
                                ) < touchSlop
                            }
                        },
                        onDrag = { change, _ ->
                            dragCorner?.let { i ->
                                val nx = (change.position.x / frameSize.width.toFloat())
                                    .toDouble().coerceIn(0.0, 1.0)
                                val ny = (change.position.y / frameSize.height.toFloat())
                                    .toDouble().coerceIn(0.0, 1.0)
                                corners = corners.toMutableList().also { it[i] = Point(nx, ny) }
                            }
                            change.consume()
                        },
                        onDragEnd = { dragCorner = null },
                        onDragCancel = { dragCorner = null },
                    )
                },
        ) {
            CropCanvas(createQuad(corners), Modifier.fillMaxSize())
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
