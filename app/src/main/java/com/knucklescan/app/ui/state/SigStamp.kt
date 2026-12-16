package com.knucklescan.app.ui.state

/**
 * Signature stamp placement as fractions of the page: center plus width.
 * The stamp card is 3:1, so height follows from width and page aspect.
 */
data class SigStamp(val cx: Float, val cy: Float, val w: Float)

/**
 * Legacy bottom-right stamp: a third of the page width with a 1/24 margin,
 * so saving without dragging reproduces the old fixed position exactly.
 */
fun defaultSigStamp(imgW: Float, imgH: Float): SigStamp {
    val w = 1f / 3f
    val hPx = w * imgW / 3f
    val marginPx = imgW / 24f
    return SigStamp(
        cx = 1f - (marginPx + w * imgW / 2f) / imgW,
        cy = 1f - (marginPx + hPx / 2f) / imgH,
        w = w,
    )
}

/** Stamp rect in bitmap pixels: [left, top, right, bottom], clamped inside. */
fun sigRectPx(imgW: Float, imgH: Float, stamp: SigStamp): FloatArray {
    val wPx = (stamp.w * imgW).coerceIn(1f, imgW)
    val hPx = (wPx / 3f).coerceIn(1f, imgH)
    val cxPx = (stamp.cx * imgW).coerceIn(wPx / 2f, imgW - wPx / 2f)
    val cyPx = (stamp.cy * imgH).coerceIn(hPx / 2f, imgH - hPx / 2f)
    return floatArrayOf(cxPx - wPx / 2f, cyPx - hPx / 2f, cxPx + wPx / 2f, cyPx + hPx / 2f)
}
