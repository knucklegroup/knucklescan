package com.knucklescan.app.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.knucklescan.app.ui.components.SegmentedControl
import com.knucklescan.app.ui.icons.Capture
import com.knucklescan.scanner.ColorMode
import com.knucklescan.scanner.Quad

// Camera screen: viewfinder, live quad outline, enhancement-mode selector,
// shutter. The camera preview is provided by the caller so capture,
// analysis, and lifecycle stay in one owner.

private val Modes = listOf(ColorMode.COLOR, ColorMode.GRAYSCALE, ColorMode.BLACK_AND_WHITE)

private fun modeLabel(mode: ColorMode): String = when (mode) {
    ColorMode.ORIGINAL -> "Original"
    ColorMode.COLOR -> "Color"
    ColorMode.GRAYSCALE -> "Gray"
    ColorMode.BLACK_AND_WHITE -> "B&W"
}

@Composable
fun ScannerScreen(
    pageCount: Int,
    mode: ColorMode,
    quad: Quad?,
    /** Width over height of the frame the quad was detected in; null stretches. */
    frameAspect: Float?,
    capturing: Boolean,
    notice: String?,
    hasPermission: Boolean,
    onPermissionChange: (Boolean) -> Unit,
    onModeChange: (ColorMode) -> Unit,
    onCapture: () -> Unit,
    cameraView: @Composable (Modifier) -> Unit,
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

    Column(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Box(Modifier.weight(1f).fillMaxWidth().background(Color.Black)) {
            if (hasPermission) {
                cameraView(Modifier.fillMaxSize())
                quad?.let { detected -> QuadOverlay(detected, frameAspect, Modifier.fillMaxSize()) }
                Text(
                    text = when {
                        notice != null -> notice
                        capturing -> "Processing…"
                        quad != null -> "Document found"
                        else -> "Point at a document"
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White,
                    modifier = Modifier.align(Alignment.TopCenter).padding(top = 16.dp),
                )
            } else {
                Text(
                    text = "Camera access is needed to scan.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White,
                    modifier = Modifier.align(Alignment.Center),
                )
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SegmentedControl(
                options = Modes,
                selected = mode,
                label = ::modeLabel,
                onSelect = onModeChange,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = "$pageCount pages",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 12.dp),
            )
        }
        Box(Modifier.fillMaxWidth().padding(bottom = 24.dp), contentAlignment = Alignment.Center) {
            IconButton(onClick = onCapture, enabled = hasPermission && !capturing) {
                Icon(Capture, contentDescription = "Capture page", tint = MaterialTheme.colorScheme.primary)
            }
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
        // Dim everything outside the document so the border reads clearly.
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
