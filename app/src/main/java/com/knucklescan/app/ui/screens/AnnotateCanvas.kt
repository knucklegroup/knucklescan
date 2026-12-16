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
import com.knucklescan.app.ui.state.SigStamp
import com.knucklescan.app.ui.state.defaultSigStamp
import com.knucklescan.app.ui.state.sigRectPx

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
    signature: List<List<InkPoint>>? = null,
    sigStamp: SigStamp? = null,
    onSigStamp: ((SigStamp) -> Unit)? = null,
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
    // Draggable signature stamp, glued to the page in image fractions so it
    // survives zoom and pan. Reports the default spot upward when one arrives.
    val sigDefault = remember(signature, image.width, image.height) {
        signature?.let { defaultSigStamp(image.width.toFloat(), image.height.toFloat()) }
    }
    val stamp = sigStamp ?: sigDefault
    LaunchedEffect(signature) {
        if (signature != null && sigStamp == null && sigDefault != null) {
            onSigStamp?.invoke(sigDefault)
        }
    }
    // Gesture-time reads must not restart the gesture: parent state moves
    // under every drag event, so the loop follows refs, not keys.
    val stampRef = androidx.compose.runtime.rememberUpdatedState(stamp)
    val sigCallback = androidx.compose.runtime.rememberUpdatedState(onSigStamp)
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
            Modifier.fillMaxSize().pointerInput(meta.id, tool, color, zoomEnabled, picking, signature) {
                awaitEachGesture {
                    val first = awaitFirstDown(requireUnconsumed = false)
                    // A touch inside the stamp drags it; anywhere else draws.
                    val cur = stampRef.value
                    val stampHit = if (!picking && signature != null && cur != null && sigCallback.value != null) {
                        val b = toBitmap(first.position)
                        val r = sigRectPx(image.width.toFloat(), image.height.toFloat(), cur)
                        val pad = 24f / (fit * zoom.coerceAtLeast(1f))
                        b.x in r[0] - pad..r[2] + pad && b.y in r[1] - pad..r[3] + pad
                    } else {
                        false
                    }
                    if (stampHit && cur != null) {
                        var last = toBitmap(first.position)
                        var cx = cur.cx
                        var cy = cur.cy
                        while (true) {
                            val event = awaitPointerEvent()
                            val pressed = event.changes.firstOrNull { it.pressed } ?: break
                            val b = toBitmap(pressed.position)
                            val wFrac = cur.w
                            val hFrac = wFrac * image.width / (3f * image.height)
                            cx = (cx + (b.x - last.x) / image.width)
                                .coerceIn(wFrac / 2f, 1f - wFrac / 2f)
                            cy = (cy + (b.y - last.y) / image.height)
                                .coerceIn(hFrac / 2f, 1f - hFrac / 2f)
                            last = b
                            sigCallback.value?.invoke(SigStamp(cx, cy, wFrac))
                            event.changes.forEach { it.consume() }
                        }
                    } else if (picking) {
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
            if (signature != null && stamp != null) {
                val r = sigRectPx(image.width.toFloat(), image.height.toFloat(), stamp)
                val wPx = r[2] - r[0]
                val hPx = r[3] - r[1]
                val a = toScreen(r[0], r[1])
                val b = toScreen(r[2], r[3])
                val frame = Path().apply {
                    moveTo(a.x, a.y)
                    lineTo(b.x, a.y)
                    lineTo(b.x, b.y)
                    lineTo(a.x, b.y)
                    close()
                }
                drawPath(
                    frame,
                    Color.White.copy(alpha = 0.9f),
                    style = Stroke(
                        width = 3f,
                        pathEffect = androidx.compose.ui.graphics.PathEffect
                            .dashPathEffect(floatArrayOf(14f, 10f)),
                    ),
                )
                signature.forEach { s ->
                    drawInk(
                        s.map { InkPoint(r[0] + it.x * wPx, r[1] + it.y * hPx) },
                        false,
                        android.graphics.Color.BLACK,
                        this,
                    )
                }
            }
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
