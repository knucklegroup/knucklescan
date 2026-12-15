package com.knucklescan.app.ui.icons

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

// Filled 24dp icons in the Tabler filled spirit: solid silhouettes, 2dp
// geometry, no strokes, no emoji. Final art should be imported from the
// Tabler `*-filled.svg` set (MIT); see app/README.md. These placeholders
// keep the same slots, sizes, and monochrome fill so the swap is 1:1.
private fun filledIcon(name: String, block: ImageVector.Builder.() -> Unit): ImageVector =
    ImageVector.Builder(
        name = name,
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply(block).build()

private fun ImageVector.Builder.rect(x1: Float, y1: Float, x2: Float, y2: Float) {
    path(fill = SolidColor(Color.Black)) {
        moveTo(x1, y1)
        lineTo(x2, y1)
        lineTo(x2, y2)
        lineTo(x1, y2)
        close()
    }
}

/** Four viewfinder corners. */
val ScanCorners: ImageVector by lazy {
    filledIcon("ScanCorners") {
        path(fill = SolidColor(Color.Black)) {
            moveTo(3f, 9f); lineTo(3f, 3f); lineTo(9f, 3f); lineTo(9f, 5f)
            lineTo(5f, 5f); lineTo(5f, 9f); close()
            moveTo(15f, 3f); lineTo(21f, 3f); lineTo(21f, 9f); lineTo(19f, 9f)
            lineTo(19f, 5f); lineTo(15f, 5f); close()
            moveTo(21f, 15f); lineTo(21f, 21f); lineTo(15f, 21f); lineTo(15f, 19f)
            lineTo(19f, 19f); lineTo(19f, 15f); close()
            moveTo(9f, 21f); lineTo(3f, 21f); lineTo(3f, 15f); lineTo(5f, 15f)
            lineTo(5f, 19f); lineTo(9f, 19f); close()
        }
    }
}

/** Solid shutter disc. */
val Capture: ImageVector by lazy {
    filledIcon("Capture") {
        path(fill = SolidColor(Color.Black)) {
            moveTo(21f, 12f); lineTo(18.4f, 18.4f); lineTo(12f, 21f)
            lineTo(5.6f, 18.4f); lineTo(3f, 12f); lineTo(5.6f, 5.6f)
            lineTo(12f, 3f); lineTo(18.4f, 5.6f); close()
        }
    }
}

/** Crop: two corners crossed by full-bleed guides. */
val Crop: ImageVector by lazy {
    filledIcon("Crop") {
        path(fill = SolidColor(Color.Black)) {
            moveTo(3f, 9f); lineTo(3f, 3f); lineTo(9f, 3f); lineTo(9f, 5f)
            lineTo(5f, 5f); lineTo(5f, 9f); close()
            moveTo(21f, 15f); lineTo(21f, 21f); lineTo(15f, 21f); lineTo(15f, 19f)
            lineTo(19f, 19f); lineTo(19f, 15f); close()
        }
        rect(11f, 2f, 13f, 22f)
        rect(2f, 11f, 22f, 13f)
    }
}

/** Stacked pages: outlined back sheet, solid front sheet. */
val Pages: ImageVector by lazy {
    filledIcon("Pages") {
        path(
            fill = SolidColor(Color.Black),
            pathFillType = androidx.compose.ui.graphics.PathFillType.EvenOdd,
        ) {
            moveTo(7f, 2f); lineTo(21f, 2f); lineTo(21f, 16f); lineTo(19f, 16f)
            lineTo(19f, 4f); lineTo(7f, 4f); close()
        }
        rect(3f, 8f, 17f, 22f)
    }
}

/** Folder with tab. */
val Folder: ImageVector by lazy {
    filledIcon("Folder") {
        path(fill = SolidColor(Color.Black)) {
            moveTo(2f, 6f); lineTo(9f, 6f); lineTo(11f, 8f); lineTo(22f, 8f)
            lineTo(22f, 19f); lineTo(2f, 19f); close()
        }
    }
}

/** Document with three text lines. */
val FileText: ImageVector by lazy {
    filledIcon("FileText") {
        path(
            fill = SolidColor(Color.Black),
            pathFillType = androidx.compose.ui.graphics.PathFillType.EvenOdd,
        ) {
            moveTo(6f, 2f); lineTo(14f, 2f); lineTo(18f, 6f); lineTo(18f, 22f)
            lineTo(6f, 22f); close()
            moveTo(8f, 4f); lineTo(8f, 20f); lineTo(16f, 20f); lineTo(16f, 8f)
            lineTo(12f, 8f); lineTo(12f, 4f); close()
        }
        rect(10f, 11f, 14f, 13f)
        rect(10f, 14f, 14f, 16f)
        rect(10f, 17f, 13f, 19f)
    }
}

/** Tag pointing right, punched hole. */
val Tag: ImageVector by lazy {
    filledIcon("Tag") {
        path(
            fill = SolidColor(Color.Black),
            pathFillType = androidx.compose.ui.graphics.PathFillType.EvenOdd,
        ) {
            moveTo(2f, 4f); lineTo(12f, 4f); lineTo(20f, 12f); lineTo(12f, 20f)
            lineTo(2f, 20f); close()
            moveTo(6f, 10f); lineTo(8f, 10f); lineTo(8f, 12f); lineTo(6f, 12f); close()
        }
    }
}

/** Upload tray with rising arrow. */
val Export: ImageVector by lazy {
    filledIcon("Export") {
        path(fill = SolidColor(Color.Black)) {
            moveTo(11f, 3f); lineTo(13f, 3f); lineTo(13f, 13f); lineTo(11f, 13f); close()
            moveTo(7f, 8f); lineTo(12f, 3f); lineTo(17f, 8f); lineTo(17f, 10f)
            lineTo(12f, 5.5f); lineTo(7f, 10f); close()
        }
        rect(3f, 15f, 21f, 17f)
        rect(3f, 17f, 5f, 21f)
        rect(19f, 17f, 21f, 21f)
        rect(3f, 19f, 21f, 21f)
    }
}

/** Heavy check mark. */
val Check: ImageVector by lazy {
    filledIcon("Check") {
        path(fill = SolidColor(Color.Black)) {
            moveTo(10f, 17f); lineTo(4.5f, 11.5f); lineTo(3f, 13f); lineTo(10f, 20f)
            lineTo(21f, 6.5f); lineTo(19.5f, 5f); close()
        }
    }
}

/** Close cross. */
val Close: ImageVector by lazy {
    filledIcon("Close") {
        path(fill = SolidColor(Color.Black)) {
            moveTo(5f, 4f); lineTo(7f, 4f); lineTo(12f, 9f); lineTo(17f, 4f)
            lineTo(19f, 4f); lineTo(14f, 12f); lineTo(19f, 20f); lineTo(17f, 20f)
            lineTo(12f, 15f); lineTo(7f, 20f); lineTo(5f, 20f); lineTo(10f, 12f); close()
        }
    }
}

/** Trash bin. */
val Delete: ImageVector by lazy {
    filledIcon("Delete") {
        rect(4f, 5f, 20f, 7f)
        rect(10f, 3f, 14f, 5f)
        path(fill = SolidColor(Color.Black)) {
            moveTo(6f, 7f); lineTo(18f, 7f); lineTo(17f, 21f); lineTo(7f, 21f); close()
        }
    }
}

/** Picture: frame with sun and mountains, for image export. */
val Image: ImageVector by lazy {
    filledIcon("Image") {
        path(
            fill = SolidColor(Color.Black),
            pathFillType = androidx.compose.ui.graphics.PathFillType.EvenOdd,
        ) {
            moveTo(3f, 5f); lineTo(21f, 5f); lineTo(21f, 19f); lineTo(3f, 19f); close()
            moveTo(5f, 7f); lineTo(5f, 17f); lineTo(19f, 17f); lineTo(19f, 7f); close()
        }
        rect(8.5f, 8.5f, 11f, 11f)
        path(fill = SolidColor(Color.Black)) {
            moveTo(5f, 17f); lineTo(10f, 11f); lineTo(14f, 15f); lineTo(16f, 13f)
            lineTo(19f, 17f); close()
        }
    }
}

/** Up chevron for moving a page earlier. */
val Up: ImageVector by lazy {
    filledIcon("Up") {
        path(fill = SolidColor(Color.Black)) {
            moveTo(4f, 15f); lineTo(4f, 13f); lineTo(12f, 6f); lineTo(20f, 13f)
            lineTo(20f, 15f); lineTo(12f, 9.5f); close()
        }
    }
}

/** Down chevron for moving a page later. */
val Down: ImageVector by lazy {
    filledIcon("Down") {
        path(fill = SolidColor(Color.Black)) {
            moveTo(4f, 9f); lineTo(4f, 11f); lineTo(12f, 18f); lineTo(20f, 11f)
            lineTo(20f, 9f); lineTo(12f, 14.5f); close()
        }
    }
}

/** Back chevron for retake/back actions. */
val Back: ImageVector by lazy {
    filledIcon("Back") {
        path(fill = SolidColor(Color.Black)) {
            moveTo(15f, 4f); lineTo(13f, 4f); lineTo(6f, 12f); lineTo(13f, 20f)
            lineTo(15f, 20f); lineTo(9.5f, 12f); close()
        }
    }
}

/** Clockwise turn arrow: thick corner shaft with a solid head, lines only. */
val Rotate: ImageVector by lazy {
    filledIcon("Rotate") {
        // Shaft runs right along the top, turns down at the right end.
        rect(5f, 5f, 15f, 8f)
        rect(12f, 5f, 15f, 15f)
        // Head points down, ending the clockwise turn.
        path(fill = SolidColor(Color.Black)) {
            moveTo(13.5f, 20.5f); lineTo(17.5f, 14.5f); lineTo(9.5f, 14.5f); close()
        }
    }
}

/** Sliders for the filter cycle: three tracks with square thumbs. */
val Adjustments: ImageVector by lazy {
    filledIcon("Adjustments") {
        rect(3f, 5f, 21f, 7f)
        rect(3f, 11f, 21f, 13f)
        rect(3f, 17f, 21f, 19f)
        rect(8f, 4f, 12f, 8f)
        rect(13f, 10f, 17f, 14f)
        rect(6f, 16f, 10f, 20f)
    }
}

/** Two pages joining into one: merge. */
val Merge: ImageVector by lazy {
    filledIcon("Merge") {
        rect(4f, 3f, 10f, 9f)
        rect(14f, 3f, 20f, 9f)
        rect(11f, 11f, 13f, 15f)
        path(fill = SolidColor(Color.Black)) {
            moveTo(12f, 20f); lineTo(16.5f, 14.5f); lineTo(7.5f, 14.5f); close()
        }
    }
}

/** Three text lines: summary. */
val Summary: ImageVector by lazy {
    filledIcon("Summary") {
        rect(4f, 5f, 20f, 7f)
        rect(4f, 10f, 15f, 12f)
        rect(4f, 15f, 20f, 17f)
    }
}

/** Bar into an arrow head: translate/convert. */
val Translate: ImageVector by lazy {
    filledIcon("Translate") {
        rect(3f, 10f, 12f, 14f)
        path(fill = SolidColor(Color.Black)) {
            moveTo(12f, 6f); lineTo(21f, 12f); lineTo(12f, 18f); close()
        }
    }
}

/** Two pages side by side: compare. */
val Compare: ImageVector by lazy {
    filledIcon("Compare") {
        rect(3f, 5f, 11f, 19f)
        rect(13f, 5f, 21f, 19f)
    }
}

/** One page dividing in two: split. */
val Split: ImageVector by lazy {
    filledIcon("Split") {
        rect(4f, 3f, 20f, 8f)
        rect(4f, 11f, 10f, 21f)
        rect(14f, 11f, 20f, 21f)
    }
}

/** Diagonal pen with a nib: annotate. */
val Pen: ImageVector by lazy {
    filledIcon("Pen") {
        path(fill = SolidColor(Color.Black)) {
            moveTo(5f, 19f); lineTo(6.5f, 13.5f); lineTo(16.5f, 3.5f)
            lineTo(20.5f, 7.5f); lineTo(10.5f, 17.5f); close()
        }
        path(fill = SolidColor(Color.Black)) {
            moveTo(3f, 21f); lineTo(8f, 16f); lineTo(9f, 20.5f); close()
        }
    }
}

/** Marker pen pointing right: highlight. */
val Marker: ImageVector by lazy {
    filledIcon("Marker") {
        rect(3f, 9f, 17f, 15f)
        path(fill = SolidColor(Color.Black)) {
            moveTo(17f, 9f); lineTo(21f, 12f); lineTo(17f, 15f); close()
        }
    }
}

/** Pen-line squiggle: signature. A signature is a stroke, so it is drawn. */
val Sign: ImageVector by lazy {
    filledIcon("Sign") {
        path(
            fill = null,
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 2.2f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        ) {
            moveTo(3f, 16f)
            curveTo(6f, 8f, 8f, 8f, 10f, 14f)
            curveTo(12f, 20f, 14f, 20f, 15f, 12f)
            curveTo(15.5f, 8f, 18f, 8f, 21f, 13f)
        }
    }
}

/** Tray with an up arrow: send to remote. */
val Upload: ImageVector by lazy {
    filledIcon("Upload") {
        rect(3f, 15f, 21f, 17f)
        rect(3f, 17f, 5f, 21f)
        rect(19f, 17f, 21f, 21f)
        rect(3f, 19f, 21f, 21f)
        path(fill = SolidColor(Color.Black)) {
            moveTo(11f, 13f); lineTo(13f, 13f); lineTo(13f, 3f); lineTo(11f, 3f); close()
            moveTo(12f, 1f); lineTo(17f, 6f); lineTo(15f, 8f); lineTo(12f, 5f)
            lineTo(9f, 8f); lineTo(7f, 6f); close()
        }
    }
}

/** Forward chevron. */
val Next: ImageVector by lazy {
    filledIcon("Next") {
        path(fill = SolidColor(Color.Black)) {
            moveTo(9f, 4f); lineTo(11f, 4f); lineTo(18f, 12f); lineTo(11f, 20f)
            lineTo(9f, 20f); lineTo(14.5f, 12f); close()
        }
    }
}

/** Plus for adding a page or document. */
val Plus: ImageVector by lazy {
    filledIcon("Plus") {
        rect(11f, 4f, 13f, 20f)
        rect(4f, 11f, 20f, 13f)
    }
}

/** Magnifier: octagon ring with a handle. */
val Search: ImageVector by lazy {
    filledIcon("Search") {
        path(
            fill = SolidColor(Color.Black),
            pathFillType = androidx.compose.ui.graphics.PathFillType.EvenOdd,
        ) {
            moveTo(19f, 11f); lineTo(16.7f, 16.7f); lineTo(11f, 19f); lineTo(5.3f, 16.7f)
            lineTo(3f, 11f); lineTo(5.3f, 5.3f); lineTo(11f, 3f); lineTo(16.7f, 5.3f); close()
            moveTo(16f, 11f); lineTo(14.5f, 14.5f); lineTo(11f, 16f); lineTo(7.5f, 14.5f)
            lineTo(6f, 11f); lineTo(7.5f, 7.5f); lineTo(11f, 6f); lineTo(14.5f, 7.5f); close()
        }
        path(fill = SolidColor(Color.Black)) {
            moveTo(15.5f, 15.5f); lineTo(17f, 14f); lineTo(22f, 19f); lineTo(20.5f, 20.5f); close()
        }
    }
}

/** Five-point star; tint decides favorite state. */
val Star: ImageVector by lazy {
    filledIcon("Star") {
        path(fill = SolidColor(Color.Black)) {
            moveTo(12f, 2.5f); lineTo(14.9f, 8.7f); lineTo(21.5f, 9.4f); lineTo(16.6f, 13.9f)
            lineTo(18f, 20.4f); lineTo(12f, 17.1f); lineTo(6f, 20.4f); lineTo(7.4f, 13.9f)
            lineTo(2.5f, 9.4f); lineTo(9.1f, 8.7f); close()
        }
    }
}

/** Four squares for grid view. */
val Grid: ImageVector by lazy {
    filledIcon("Grid") {
        rect(3f, 3f, 10f, 10f)
        rect(14f, 3f, 21f, 10f)
        rect(3f, 14f, 10f, 21f)
        rect(14f, 14f, 21f, 21f)
    }
}

/** Three bars for list view. */
val List: ImageVector by lazy {
    filledIcon("List") {
        rect(4f, 5f, 20f, 7f)
        rect(4f, 11f, 20f, 13f)
        rect(4f, 17f, 20f, 19f)
    }
}

/** Lightning bolt for flash. */
val Flash: ImageVector by lazy {
    filledIcon("Flash") {
        path(fill = SolidColor(Color.Black)) {
            moveTo(13f, 2f); lineTo(5f, 14f); lineTo(11f, 14f); lineTo(9f, 22f)
            lineTo(19f, 9f); lineTo(13f, 9f); close()
        }
    }
}

/** Nine dots for alignment guides. */
val Guides: ImageVector by lazy {
    filledIcon("Guides") {
        for (r in 0..2) {
            for (c in 0..2) {
                val x = 5f + c * 7f
                val y = 5f + r * 7f
                rect(x, y, x + 2.5f, y + 2.5f)
            }
        }
    }
}

/** Tilted eraser bar for spot cleanup. */
val Eraser: ImageVector by lazy {
    filledIcon("Eraser") {
        path(fill = SolidColor(Color.Black)) {
            moveTo(14.83f, 5.93f); lineTo(19.07f, 10.17f); lineTo(9.17f, 20.07f); lineTo(4.93f, 15.83f); close()
        }
    }
}

/** Opposing arrows for flipping front/back camera. */
val Flip: ImageVector by lazy {
    filledIcon("Flip") {
        rect(4f, 7f, 17f, 9f)
        path(fill = SolidColor(Color.Black)) {
            moveTo(17f, 4f); lineTo(23f, 8f); lineTo(17f, 12f); close()
        }
        rect(7f, 15f, 20f, 17f)
        path(fill = SolidColor(Color.Black)) {
            moveTo(7f, 12f); lineTo(1f, 16f); lineTo(7f, 20f); close()
        }
    }
}

/** Solid disc centered at (cx, cy) with radius r. */
private fun PathBuilder.disc(cx: Float, cy: Float, r: Float) {
    val k = 0.5523f * r
    moveTo(cx - r, cy)
    curveTo(cx - r, cy - k, cx - k, cy - r, cx, cy - r)
    curveTo(cx + k, cy - r, cx + r, cy - k, cx + r, cy)
    curveTo(cx + r, cy + k, cx + k, cy + r, cx, cy + r)
    curveTo(cx - k, cy + r, cx - r, cy + k, cx - r, cy)
    close()
}

/** Tabler cloud-filled for remote backup; tinted by backup status. */
val Cloud: ImageVector by lazy {
    filledIcon("Cloud") {
        path(fill = SolidColor(Color.Black)) {
            moveTo(10.04f, 4.305f);
            curveTo(12.235f, 3.638f, 14.655f, 4.081f, 16.4f, 5.481f);
            curveTo(17.786f, 6.589f, 18.588f, 8.167f, 18.652f, 9.821f);
            lineTo(18.655f, 10.033f);
            lineTo(18.746f, 10.036f);
            curveTo(21.046f, 10.143f, 22.889f, 11.997f, 22.996f, 14.306f);
            lineTo(23f, 14.517f);
            curveTo(23f, 16.924f, 21.115f, 18.889f, 18.745f, 18.999f);
            lineTo(18.535f, 19.004f);
            lineTo(6.657f, 19.004f);
            lineTo(6.435f, 18.996f);
            curveTo(3.495f, 18.886f, 1.118f, 16.597f, 1.005f, 13.733f);
            lineTo(1f, 13.517f);
            curveTo(1f, 10.77f, 3.08f, 8.507f, 5.784f, 8.1f);
            lineTo(5.898f, 8.084f);
            lineTo(5.968f, 7.903f);
            curveTo(6.631f, 6.283f, 8.024f, 4.997f, 9.797f, 4.385f);
            lineTo(10.041f, 4.305f);
            close();
        }
    }
}

/** Gear for settings: slotted ring plus eight teeth. */
val Settings: ImageVector by lazy {
    filledIcon("Settings") {
        path(fill = SolidColor(Color.Black), pathFillType = PathFillType.EvenOdd) {
            disc(12f, 12f, 6.2f)
            disc(12f, 12f, 2.6f)
        }
        for (k in 0 until 8) {
            val a = k * PI / 4
            val c = cos(a).toFloat()
            val s = sin(a).toFloat()
            val px = -s
            val py = c
            val r1 = 5.4f
            val r2 = 8.9f
            val w = 1.7f
            path(fill = SolidColor(Color.Black)) {
                moveTo(12f + c * r1 + px * w, 12f + s * r1 + py * w)
                lineTo(12f + c * r2 + px * w, 12f + s * r2 + py * w)
                lineTo(12f + c * r2 - px * w, 12f + s * r2 - py * w)
                lineTo(12f + c * r1 - px * w, 12f + s * r1 - py * w)
                close()
            }
        }
    }
}
