package com.knucklescan.app.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.rotate
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.knucklescan.app.ui.components.SegmentedControl
import com.knucklescan.app.ui.components.doubleTapToCapture
import com.knucklescan.app.ui.icons.Back
import com.knucklescan.app.ui.icons.Capture
import com.knucklescan.app.ui.icons.Flash
import com.knucklescan.app.ui.icons.Flip
import com.knucklescan.app.ui.icons.Guides
import com.knucklescan.app.ui.icons.Image
import com.knucklescan.app.ui.icons.Next
import com.knucklescan.scanner.ColorMode
import com.knucklescan.scanner.DocType
import com.knucklescan.scanner.Quad
import com.knucklescan.scanner.label
import com.knucklescan.scanner.mapQuadToCanvas

// Full-bleed camera: preview fills the screen, controls float over it.
// Top corners hold close and next; the ring shutter floats above a bottom
// toolbar with flip, flash, guides, and gallery import.

private val Modes = listOf(ColorMode.COLOR, ColorMode.GRAYSCALE, ColorMode.BLACK_AND_WHITE)

private fun modeLabel(mode: ColorMode): String = when (mode) {
    ColorMode.ORIGINAL -> "Original"
    ColorMode.COLOR -> "Color"
    ColorMode.GRAYSCALE -> "Gray"
    ColorMode.BLACK_AND_WHITE -> "B&W"
}

private val ToolbarOff = Color(0xFF8A8A8A)

@Composable
fun ScannerScreen(
    pageCount: Int,
    mode: ColorMode,
    quad: Quad?,
    frameAspect: Float?,
    guides: Boolean,
    torchOn: Boolean,
    capturing: Boolean,
    notice: String?,
    hasPermission: Boolean,
    onPermissionChange: (Boolean) -> Unit,
    onModeChange: (ColorMode) -> Unit,
    docType: DocType = DocType.DOCUMENT,
    onDocTypeChange: (DocType) -> Unit = {},
    bookSpread: Boolean = false,
    onBookSpreadChange: (Boolean) -> Unit = {},
    contentRotation: Float = 0f,
    sidewaysHeld: Boolean = false,
    onCapture: () -> Unit,
    onNext: () -> Unit,
    onFlip: () -> Unit,
    onTorch: () -> Unit,
    onGuides: () -> Unit,
    onImport: () -> Unit,
    cameraView: @Composable (Modifier) -> Unit,
    targetFolderName: String? = null,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    // Same order in every orientation; landscape just compacts so the
    // preview keeps the screen.
    val landscape =
        LocalConfiguration.current.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE
    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted -> onPermissionChange(granted) }

    LaunchedEffect(Unit) {
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED
        if (granted != hasPermission) onPermissionChange(granted)
        if (!granted) launcher.launch(Manifest.permission.CAMERA)
    }

    Box(modifier.fillMaxSize().background(Color.Black)) {
        // Sideways-held phones see the preview fitted, not cropped: the
        // overlay must use the same fit transform or the box drifts.
        if (hasPermission) {
            cameraView(Modifier.fillMaxSize())
            // Double-tap to capture. Never consumes, so tap-to-focus keeps working.
            Box(
                Modifier.fillMaxSize()
                    .doubleTapToCapture(onCapture, enabled = !capturing),
            )
            // Spread mode draws its own live halves; the whole-frame outline
            // would double-draw over them.
            val spreadMode = docType == DocType.BOOK && bookSpread
            if (!spreadMode) {
                quad?.let { detected ->
                    QuadOverlay(detected, frameAspect, fill = !sidewaysHeld, modifier = Modifier.fillMaxSize())
                }
            }
            if (guides) GuidesOverlay(Modifier.fillMaxSize())
            if (spreadMode) {
                SpreadOverlay(
                    liveQuad = quad,
                    frameAspect = frameAspect,
                    fill = !sidewaysHeld,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        // Top block stacks controls and status so the notice always sits
        // directly under the bar instead of floating at a fixed offset that
        // can collide with the preset pager on short screens.
        Column(
            Modifier.align(Alignment.TopCenter).fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (docType == DocType.BOOK) {
                    Text(
                        text = "Pages",
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White,
                    )
                    Spacer(Modifier.width(8.dp))
                    SegmentedControl(
                        options = listOf(false, true),
                        selected = bookSpread,
                        label = { if (it) "2" else "1" },
                        onSelect = onBookSpreadChange,
                    )
                }
                Spacer(Modifier.weight(1f))
                SegmentedControl(
                    options = Modes,
                    selected = mode,
                    label = ::modeLabel,
                    onSelect = onModeChange,
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "$pageCount",
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White,
                )
                Spacer(Modifier.weight(1f))
            }
            Text(
                text = when {
                    notice != null -> notice
                    capturing -> "Processing…"
                    quad != null -> "Document found"
                    docType == DocType.BOOK && bookSpread -> "Align the spine with the dotted line"
                    else -> "Point at a document"
                },
                style = MaterialTheme.typography.labelMedium,
                color = Color.White,
                modifier = Modifier.padding(top = 6.dp),
            )
            if (targetFolderName != null) {
                Text(
                    text = "Saving this in $targetFolderName",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.8f),
                )
            }
        }
        if (!hasPermission) {
            Text(
                text = "Camera access is needed to scan.",
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White,
                modifier = Modifier.align(Alignment.Center),
            )
        }
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            val hasPages = pageCount > 0
            val pagesTint = Color.White
            DocTypePager(
                docType = docType,
                onDocTypeChange = onDocTypeChange,
                rotated = kotlin.math.abs(contentRotation) > 1f,
                contentRotation = contentRotation,
            )
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.fillMaxWidth(),
            ) {
                ShutterButton(onClick = onCapture, enabled = hasPermission && !capturing, compact = landscape)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .clickable(enabled = hasPages, onClick = onNext)
                        .padding(end = 8.dp, top = 4.dp, bottom = 4.dp),
                ) {
                    Text(
                        text = if (hasPages) "Go to Pages" else "No Scans yet",
                        style = MaterialTheme.typography.labelMedium,
                        color = pagesTint,
                    )
                    if (hasPages) {
                        Icon(Next, contentDescription = "Review pages", tint = pagesTint)
                    }
                }
            }
            Row(
                Modifier.fillMaxWidth().background(Color.Black).padding(vertical = if (landscape) 6.dp else 10.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onFlip) {
                    Icon(Flip, contentDescription = "Flip camera", tint = Color.White, modifier = Modifier.rotate(contentRotation))
                }
                IconButton(onClick = onTorch) {
                    Icon(
                        Flash,
                        contentDescription = "Flash",
                        tint = if (torchOn) Color.White else ToolbarOff,
                        modifier = Modifier.rotate(contentRotation),
                    )
                }
                IconButton(onClick = onGuides) {
                    Icon(
                        Guides,
                        contentDescription = "Alignment guides",
                        tint = if (guides) Color.White else ToolbarOff,
                        modifier = Modifier.rotate(contentRotation),
                    )
                }
                IconButton(onClick = onImport) {
                    Icon(Image, contentDescription = "Import from gallery", tint = Color.White, modifier = Modifier.rotate(contentRotation))
                }
            }
        }
    }
}

/**
 * Chevron capture-preset selector: < prev | CURRENT | next >. Tapping a
 * chevron or a neighbor cycles presets with wraparound. Neighbor labels hide
 * while the device is held sideways so nothing overlaps.
 */
@Composable
private fun DocTypePager(
    docType: DocType,
    onDocTypeChange: (DocType) -> Unit,
    rotated: Boolean,
    contentRotation: Float,
) {
    val entries = DocType.entries
    val index = entries.indexOf(docType).coerceAtLeast(0)
    val prev = entries[(index + entries.size - 1) % entries.size]
    val next = entries[(index + 1) % entries.size]
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
    ) {
        IconButton(onClick = { onDocTypeChange(prev) }) {
            Icon(
                Back,
                contentDescription = "Previous type: ${prev.label()}",
                tint = Color.White,
                modifier = Modifier.rotate(contentRotation),
            )
        }
        if (!rotated) {
            Text(
                text = prev.label(),
                style = MaterialTheme.typography.labelMedium,
                color = Color.White.copy(alpha = 0.55f),
                maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                textAlign = androidx.compose.ui.text.style.TextAlign.End,
                modifier = Modifier.weight(1f, fill = false).clickable { onDocTypeChange(prev) }
                    .padding(horizontal = 4.dp),
            )
            Text("|", style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.3f))
        }
        Text(
            text = docType.label(),
            style = MaterialTheme.typography.titleMedium,
            color = Color.White,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 12.dp),
        )
        if (!rotated) {
            Text("|", style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.3f))
            Text(
                text = next.label(),
                style = MaterialTheme.typography.labelMedium,
                color = Color.White.copy(alpha = 0.55f),
                maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                textAlign = androidx.compose.ui.text.style.TextAlign.Start,
                modifier = Modifier.weight(1f, fill = false).clickable { onDocTypeChange(next) }
                    .padding(horizontal = 4.dp),
            )
        }
        IconButton(onClick = { onDocTypeChange(next) }) {
            Icon(
                Next,
                contentDescription = "Next type: ${next.label()}",
                tint = Color.White,
                modifier = Modifier.rotate(contentRotation),
            )
        }
    }
}

@Composable
private fun ShutterButton(onClick: () -> Unit, enabled: Boolean, compact: Boolean = false) {
    val ring = if (compact) 72.dp else 84.dp
    val inner = if (compact) 56.dp else 64.dp
    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(bottom = 8.dp)) {
        Canvas(Modifier.size(ring)) {
            drawCircle(
                Color.White,
                radius = size.minDimension / 2f - 3f,
                style = Stroke(width = 6f),
            )
        }
        IconButton(onClick = onClick, enabled = enabled, modifier = Modifier.size(inner)) {
            Icon(Capture, contentDescription = "Capture page", tint = Color.White, modifier = Modifier.size(inner - 12.dp))
        }
    }
}

/**
 * Book-spread overlay: a pre-drawn dotted spine runs the full height of the
 * screen as the binder-alignment guide, and the two half-page boxes are
 * drawn live from detection — the detected quad split down its middle, or
 * the full frame halved when nothing is detected yet.
 */
@Composable
private fun SpreadOverlay(
    liveQuad: Quad?,
    frameAspect: Float?,
    fill: Boolean = true,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier) {
        val white = Color.White
        // Half-frames leave the spine side open: a solid middle edge would
        // fill the dotted spine's gaps and make it read as a solid line.
        fun half(a: Offset, b: Offset, c: Offset, d: Offset) {
            drawLine(white, a, b, strokeWidth = 4f)
            drawLine(white, b, c, strokeWidth = 4f)
            drawLine(white, c, d, strokeWidth = 4f)
        }
        // Persistent binder guide: full-height dotted center line, drawn
        // before the live boxes so it reads as one unbroken guide. A dark
        // underlay keeps it visible on white paper as well as dark scenes.
        val midX = size.width / 2f
        val dashes = PathEffect.dashPathEffect(floatArrayOf(48f, 32f))
        drawLine(
            color = Color.Black.copy(alpha = 0.55f),
            start = Offset(midX, 0f),
            end = Offset(midX, size.height),
            strokeWidth = 11f,
            pathEffect = dashes,
        )
        drawLine(
            color = white.copy(alpha = 0.9f),
            start = Offset(midX, 0f),
            end = Offset(midX, size.height),
            strokeWidth = 5f,
            pathEffect = dashes,
        )
        if (liveQuad != null) {
            val pts = mapQuad(liveQuad, frameAspect, fill, size.width, size.height)
            val top = (pts[0] + pts[1]) / 2f
            val bottom = (pts[3] + pts[2]) / 2f
            half(bottom, pts[3], pts[0], top)
            half(top, pts[1], pts[2], bottom)
        } else {
            val w = size.width
            val h = size.height
            half(Offset(midX, h), Offset(0f, h), Offset(0f, 0f), Offset(midX, 0f))
            half(Offset(midX, 0f), Offset(w, 0f), Offset(w, h), Offset(midX, h))
        }
    }
}

/** Detection corners into canvas pixels through the shared preview transform. */
private fun mapQuad(quad: Quad, frameAspect: Float?, fill: Boolean, w: Float, h: Float): List<Offset> =
    mapQuadToCanvas(quad, frameAspect, w.toDouble(), h.toDouble(), fill)
        .map { Offset(it.x.toFloat(), it.y.toFloat()) }

/** Rule-of-thirds alignment guides. */
@Composable
private fun GuidesOverlay(modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val color = Color.White.copy(alpha = 0.5f)
        for (i in 1..2) {
            val x = size.width * i / 3f
            drawLine(color, Offset(x, 0f), Offset(x, size.height), strokeWidth = 2f)
            val y = size.height * i / 3f
            drawLine(color, Offset(0f, y), Offset(size.width, y), strokeWidth = 2f)
        }
    }
}

/**
 * Live detection outline. The preview fills and center-crops the camera
 * frame, so frame coordinates are mapped through that same crop transform
 * instead of a naive stretch; otherwise the border visibly drifts.
 */
@Composable
private fun QuadOverlay(
    quad: Quad,
    frameAspect: Float?,
    fill: Boolean = true,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier) {
        val pts = mapQuad(quad, frameAspect, fill, size.width, size.height)
        val scrim = androidx.compose.ui.graphics.Path().apply {
            fillType = androidx.compose.ui.graphics.PathFillType.EvenOdd
            moveTo(0f, 0f); lineTo(size.width, 0f); lineTo(size.width, size.height); lineTo(0f, size.height); close()
            moveTo(pts[0].x, pts[0].y)
            for (i in 1..3) lineTo(pts[i].x, pts[i].y)
            close()
        }
        drawPath(scrim, Color.Black.copy(alpha = 0.35f), style = androidx.compose.ui.graphics.drawscope.Fill)
        for (i in pts.indices) {
            drawLine(Color.White, pts[i], pts[(i + 1) % 4], strokeWidth = 4f)
        }
    }
}
