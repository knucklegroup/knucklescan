package com.knucklescan.app.ui.screens

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.knucklescan.app.data.InkPoint
import com.knucklescan.app.data.InkStroke
import com.knucklescan.app.data.InkTool
import com.knucklescan.app.data.PageMeta
import com.knucklescan.app.ui.components.KnuckleDialog

/** Stroke widths, in page pixels, shared by the canvas preview and burn-in. */
fun penWidth(pageWidth: Int): Float = (pageWidth / 300f).coerceAtLeast(3f)
fun highlightWidth(pageWidth: Int): Float = penWidth(pageWidth) * 7f

// Freehand annotation over the fitted page. One finger draws; the pager is
// locked while annotating, so every touch belongs to the pen.
@Composable
fun AnnotateCanvas(
    meta: PageMeta,
    tool: InkTool,
    strokes: List<InkStroke>,
    loadBitmap: suspend (PageMeta) -> Bitmap?,
    onStroke: (InkStroke) -> Unit,
    modifier: Modifier = Modifier,
) {
    var bitmap by remember(meta.id) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(meta) {
        bitmap?.recycle()
        bitmap = null
        bitmap = loadBitmap(meta)
    }
    DisposableEffect(meta.id) {
        onDispose {
            bitmap?.recycle()
            bitmap = null
        }
    }
    val image = bitmap ?: return
    var live by remember(meta.id) { mutableStateOf<List<InkPoint>?>(null) }
    BoxWithConstraints(modifier.fillMaxSize().background(Color.Black)) {
        val boxW = constraints.maxWidth.toFloat()
        val boxH = constraints.maxHeight.toFloat()
        val fit = minOf(boxW / image.width, boxH / image.height)
        val drawW = image.width * fit
        val drawH = image.height * fit
        val originX = (boxW - drawW) / 2f
        val originY = (boxH - drawH) / 2f

        fun toBitmap(pos: Offset): InkPoint = InkPoint(
            x = ((pos.x - originX) / fit).coerceIn(0f, image.width.toFloat()),
            y = ((pos.y - originY) / fit).coerceIn(0f, image.height.toFloat()),
        )

        fun drawInk(pts: List<InkPoint>, highlight: Boolean, draw: androidx.compose.ui.graphics.drawscope.DrawScope) {
            if (pts.size < 2) return
            val path = Path()
            val first = pts[0]
            path.moveTo(originX + first.x * fit, originY + first.y * fit)
            for (i in 1 until pts.size) {
                path.lineTo(originX + pts[i].x * fit, originY + pts[i].y * fit)
            }
            with(draw) {
                if (highlight) {
                    drawPath(
                        path,
                        Color.Gray.copy(alpha = 0.45f),
                        style = Stroke(width = highlightWidth(image.width) * fit),
                    )
                } else {
                    drawPath(
                        path,
                        Color.Black,
                        style = Stroke(width = penWidth(image.width) * fit),
                    )
                }
            }
        }

        Canvas(
            Modifier.fillMaxSize().pointerInput(meta.id, tool) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val pts = mutableListOf(toBitmap(down.position))
                    live = pts.toList()
                    while (true) {
                        val event = awaitPointerEvent()
                        val pressed = event.changes.firstOrNull { it.pressed }
                        if (pressed == null) break
                        pts.add(toBitmap(pressed.position))
                        live = pts.toList()
                        event.changes.forEach { it.consume() }
                    }
                    live = null
                    if (pts.size >= 2) {
                        onStroke(InkStroke(pts.toList(), tool == InkTool.HIGHLIGHT))
                    }
                }
            },
        ) {
            drawImage(
                image = image.asImageBitmap(),
                dstOffset = IntOffset(originX.toInt(), originY.toInt()),
                dstSize = IntSize(drawW.toInt(), drawH.toInt()),
            )
            strokes.forEach { drawInk(it.points, it.highlight, this) }
            live?.let { drawInk(it, tool == InkTool.HIGHLIGHT, this) }
        }
    }
}

// Signature capture pad: freehand squiggle on a 3:1 card, returned as
// 0..1-normalized strokes so any page size can stamp it.
@Composable
fun SignatureDialog(
    onDismiss: () -> Unit,
    onSave: (List<List<InkPoint>>) -> Unit,
) {
    var strokes by remember { mutableStateOf(listOf<List<InkPoint>>()) }
    var live by remember { mutableStateOf<List<InkPoint>?>(null) }
    KnuckleDialog(
        onDismiss = onDismiss,
        title = "Sign here",
        confirmText = "Stamp",
        onConfirm = { onSave(strokes) },
    ) {
        Canvas(
            Modifier.fillMaxWidth().aspectRatio(3f).background(Color.White)
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val size = this.size
                        fun norm(pos: Offset): InkPoint = InkPoint(
                            x = (pos.x / size.width).coerceIn(0f, 1f),
                            y = (pos.y / size.height).coerceIn(0f, 1f),
                        )
                        val pts = mutableListOf(norm(down.position))
                        live = pts.toList()
                        while (true) {
                            val event = awaitPointerEvent()
                            val pressed = event.changes.firstOrNull { it.pressed }
                            if (pressed == null) break
                            pts.add(norm(pressed.position))
                            live = pts.toList()
                            event.changes.forEach { it.consume() }
                        }
                        live = null
                        if (pts.size >= 2) strokes = strokes + listOf(pts.toList())
                    }
                },
        ) {
            fun trace(pts: List<InkPoint>) {
                if (pts.size < 2) return
                val path = Path()
                path.moveTo(pts[0].x * size.width, pts[0].y * size.height)
                for (i in 1 until pts.size) {
                    path.lineTo(pts[i].x * size.width, pts[i].y * size.height)
                }
                drawPath(path, Color.Black, style = Stroke(width = 5f))
            }
            strokes.forEach { trace(it) }
            live?.let { trace(it) }
        }
    }
}
