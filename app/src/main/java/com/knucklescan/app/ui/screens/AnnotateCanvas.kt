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
    color: Int,
    strokes: List<InkStroke>,
    loadBitmap: suspend (PageMeta) -> Bitmap?,
    onStroke: (InkStroke) -> Unit,
    modifier: Modifier = Modifier,
    zoomEnabled: Boolean = false,
    alphaScale: Float = 1f,
    solidInk: Boolean = false,
    picking: Boolean = false,
    onPickColor: ((Int) -> Unit)? = null,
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
        var zoom by remember(meta.id) { mutableStateOf(1f) }
        var pan by remember(meta.id) { mutableStateOf(Offset.Zero) }
        val centerX = boxW / 2f
        val centerY = boxH / 2f

        fun clampPan(p: Offset, z: Float): Offset {
            if (z <= 1f) return Offset.Zero
            val maxX = (boxW * z - boxW) / 2f
            val maxY = (boxH * z - boxH) / 2f
            return Offset(p.x.coerceIn(-maxX, maxX), p.y.coerceIn(-maxY, maxY))
        }

        fun toScreen(px: Float, py: Float): Offset = Offset(
            centerX + (originX + px * fit - centerX) * zoom + pan.x,
            centerY + (originY + py * fit - centerY) * zoom + pan.y,
        )

        fun toBitmap(pos: Offset): InkPoint = InkPoint(
            x = (((pos.x - pan.x - centerX) / zoom + centerX - originX) / fit)
                .coerceIn(0f, image.width.toFloat()),
            y = (((pos.y - pan.y - centerY) / zoom + centerY - originY) / fit)
                .coerceIn(0f, image.height.toFloat()),
        )

        fun drawInk(pts: List<InkPoint>, highlight: Boolean, ink: Int, draw: androidx.compose.ui.graphics.drawscope.DrawScope) {
            if (pts.isEmpty()) return
            val paint = Color(ink)
            val baseWidth = (if (highlight) highlightWidth(image.width) else penWidth(image.width)) * fit * zoom
            with(draw) {
                if (pts.size == 1) {
                    val p = toScreen(pts[0].x, pts[0].y)
                    drawCircle(
                        paint.copy(alpha = if (highlight && !solidInk) 0.45f * alphaScale else alphaScale),
                        radius = (baseWidth / 2f).coerceAtLeast(2f),
                        center = p,
                    )
                    return
                }
                val path = Path()
                val first = toScreen(pts[0].x, pts[0].y)
                path.moveTo(first.x, first.y)
                for (i in 1 until pts.size) {
                    val p = toScreen(pts[i].x, pts[i].y)
                    path.lineTo(p.x, p.y)
                }
                if (highlight) {
                    drawPath(
                        path,
                        paint.copy(alpha = if (solidInk) alphaScale else 0.45f * alphaScale),
                        style = Stroke(width = baseWidth),
                    )
                } else {
                    drawPath(
                        path,
                        paint.copy(alpha = alphaScale),
                        style = Stroke(width = baseWidth),
                    )
                }
            }
        }

        Canvas(
            Modifier.fillMaxSize().pointerInput(meta.id, tool, color, zoomEnabled, picking) {
                awaitEachGesture {
                    val first = awaitFirstDown(requireUnconsumed = false)
                    if (picking) {
                        val sample = toBitmap(first.position)
                        val px = sample.x.toInt().coerceIn(0, image.width - 1)
                        val py = sample.y.toInt().coerceIn(0, image.height - 1)
                        onPickColor?.invoke(image.getPixel(px, py))
                        while (true) {
                            val event = awaitPointerEvent()
                            if (event.changes.none { it.pressed }) break
                            event.changes.forEach { it.consume() }
                        }
                        live = null
                    } else {
                    val pts = mutableListOf(toBitmap(first.position))
                    live = pts.toList()
                    var drawing = true
                    var lastCentroid = first.position
                    var lastDist = 0f
                    while (true) {
                        val event = awaitPointerEvent()
                        val pressed = event.changes.filter { it.pressed }
                        if (pressed.isEmpty()) break
                        if (zoomEnabled && pressed.size >= 2) {
                            if (drawing) {
                                drawing = false
                                pts.clear()
                                live = null
                            }
                            val centroid = pressed.fold(Offset.Zero) { acc, change ->
                                acc + change.position
                            } / pressed.size.toFloat()
                            val dist = (pressed[0].position - pressed[1].position).getDistance()
                            if (lastDist > 0f && dist > 0f) {
                                val next = (zoom * dist / lastDist).coerceIn(1f, 4f)
                                pan = clampPan(pan + (centroid - lastCentroid), next)
                                zoom = next
                                if (next <= 1f) pan = Offset.Zero
                            }
                            lastCentroid = centroid
                            lastDist = dist
                            event.changes.forEach { it.consume() }
                        } else {
                            if (!drawing) {
                                drawing = true
                                pts.add(toBitmap(pressed[0].position))
                                live = pts.toList()
                            } else {
                                val change = pressed[0]
                                pts.add(toBitmap(change.position))
                                live = pts.toList()
                            }
                            event.changes.forEach { it.consume() }
                            lastDist = 0f
                        }
                    }
                    live = null
                    if (drawing && pts.isNotEmpty()) {
                        onStroke(InkStroke(pts.toList(), tool == InkTool.HIGHLIGHT, color))
                    }
                    }
                }
            },
        ) {
            val scaledW = drawW * zoom
            val scaledH = drawH * zoom
            val imageCx = originX + drawW / 2f
            val imageCy = originY + drawH / 2f
            drawImage(
                image = image.asImageBitmap(),
                dstOffset = IntOffset(
                    (centerX + (imageCx - centerX) * zoom + pan.x - scaledW / 2f).toInt(),
                    (centerY + (imageCy - centerY) * zoom + pan.y - scaledH / 2f).toInt(),
                ),
                dstSize = IntSize(scaledW.toInt(), scaledH.toInt()),
            )
            strokes.forEach { drawInk(it.points, it.highlight, it.color, this) }
            live?.let { drawInk(it, tool == InkTool.HIGHLIGHT, color, this) }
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
