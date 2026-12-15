package com.knucklescan.app.data

/** One freehand point in page-bitmap pixels. */
data class InkPoint(val x: Float, val y: Float)

/**
 * One freehand stroke in page-bitmap pixels. Highlight strokes draw wide
 * and translucent; pen strokes draw thin and solid.
 */
data class InkStroke(
    val points: List<InkPoint>,
    val highlight: Boolean,
    val color: Int = 0xFF000000.toInt(),
) {
    val isValid: Boolean get() = points.size >= 2
}

enum class InkTool { PEN, HIGHLIGHT }
