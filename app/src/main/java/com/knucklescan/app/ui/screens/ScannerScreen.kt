package com.knucklescan.app.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.knucklescan.app.ui.components.SegmentedControl
import com.knucklescan.app.ui.components.doubleTapToCapture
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
        if (hasPermission) {
            cameraView(Modifier.fillMaxSize())
            // Double-tap to capture. Never consumes, so tap-to-focus keeps working.
            Box(
                Modifier.fillMaxSize()
                    .doubleTapToCapture(onCapture, enabled = !capturing),
            )
            quad?.let { detected -> QuadOverlay(detected, frameAspect, Modifier.fillMaxSize()) }
            if (guides) GuidesOverlay(Modifier.fillMaxSize())
        }
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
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
                else -> "Point at a document"
            },
            style = MaterialTheme.typography.labelMedium,
            color = Color.White,
            modifier = Modifier.align(Alignment.TopCenter).padding(top = 64.dp),
        )
        if (targetFolderName != null) {
            Text(
                text = "Saving this in $targetFolderName",
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.8f),
                modifier = Modifier.align(Alignment.TopCenter).padding(top = 86.dp),
            )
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
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 4.dp),
            ) {
                DocType.entries.forEach { entry ->
                    DocTypeChip(
                        label = entry.label(),
                        selected = docType == entry,
                        onClick = { onDocTypeChange(entry) },
                    )
                }
            }
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.fillMaxWidth(),
            ) {
                ShutterButton(onClick = onCapture, enabled = hasPermission && !capturing)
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
                Modifier.fillMaxWidth().background(Color.Black).padding(vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onFlip) {
                    Icon(Flip, contentDescription = "Flip camera", tint = Color.White)
                }
                IconButton(onClick = onTorch) {
                    Icon(
                        Flash,
                        contentDescription = "Flash",
                        tint = if (torchOn) Color.White else ToolbarOff,
                    )
                }
                IconButton(onClick = onGuides) {
                    Icon(
                        Guides,
                        contentDescription = "Alignment guides",
                        tint = if (guides) Color.White else ToolbarOff,
                    )
                }
                IconButton(onClick = onImport) {
                    Icon(Image, contentDescription = "Import from gallery", tint = Color.White)
                }
            }
        }
    }
}

/** Capture preset chip: white fill when active, outline on black otherwise. */
@Composable
private fun DocTypeChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Text(
        text = label,
        style = MaterialTheme.typography.labelMedium,
        color = if (selected) Color.Black else Color.White,
        modifier = Modifier
            .background(
                color = if (selected) Color.White else Color.Transparent,
                shape = RoundedCornerShape(16.dp),
            )
            .border(
                width = 1.dp,
                color = if (selected) Color.White else Color(0xFF8A8A8A),
                shape = RoundedCornerShape(16.dp),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
    )
}

@Composable
private fun ShutterButton(onClick: () -> Unit, enabled: Boolean) {
    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(bottom = 8.dp)) {
        Canvas(Modifier.size(84.dp)) {
            drawCircle(
                Color.White,
                radius = size.minDimension / 2f - 3f,
                style = Stroke(width = 6f),
            )
        }
        IconButton(onClick = onClick, enabled = enabled, modifier = Modifier.size(64.dp)) {
            Icon(Capture, contentDescription = "Capture page", tint = Color.White, modifier = Modifier.size(52.dp))
        }
    }
}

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
private fun QuadOverlay(quad: Quad, frameAspect: Float?, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val pts = (if (frameAspect != null) {
            val scale = maxOf(size.width / frameAspect, size.height)
            val offsetX = (size.width - frameAspect * scale) / 2f
            val offsetY = (size.height - scale) / 2f
            listOf(quad.topLeft, quad.topRight, quad.bottomRight, quad.bottomLeft).map {
                Offset((it.x * frameAspect * scale + offsetX).toFloat(), (it.y * scale + offsetY).toFloat())
            }
        } else {
            listOf(quad.topLeft, quad.topRight, quad.bottomRight, quad.bottomLeft).map {
                Offset((it.x * size.width).toFloat(), (it.y * size.height).toFloat())
            }
        })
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
