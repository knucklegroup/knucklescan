package com.knucklescan.app.ui.components

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.input.pointer.pointerInput
import kotlinx.coroutines.withTimeoutOrNull

// Double-tap to capture on the viewfinder. The overlay Box never consumes
// any pointer event, so single taps still reach PreviewView for tap-to-focus
// and the shutter ring keeps its own click handling.
fun Modifier.doubleTapToCapture(
    onDoubleTap: () -> Unit,
    enabled: Boolean = true,
): Modifier = composed {
    val latestTap by rememberUpdatedState(onDoubleTap)
    val latestEnabled by rememberUpdatedState(enabled)
    pointerInput(Unit) {
        awaitEachGesture {
            val firstDown = awaitFirstDown(requireUnconsumed = false)
            val firstUp = waitForUpOrCancellation() ?: return@awaitEachGesture
            val slop = viewConfiguration.touchSlop
            val secondDown = withTimeoutOrNull(viewConfiguration.doubleTapTimeoutMillis) {
                var down = firstDown
                while (down.uptimeMillis == firstDown.uptimeMillis && down.id == firstDown.id) {
                    val event = awaitPointerEvent()
                    val candidate = event.changes.firstOrNull { it.pressed }
                    if (candidate != null && candidate.id != firstUp.id) {
                        val dx = candidate.position.x - firstUp.position.x
                        val dy = candidate.position.y - firstUp.position.y
                        if (dx * dx + dy * dy > slop * slop) return@withTimeoutOrNull null
                        down = candidate
                    }
                }
                down
            } ?: return@awaitEachGesture
            if (secondDown.id == firstDown.id) return@awaitEachGesture
            waitForUpOrCancellation() ?: return@awaitEachGesture
            if (latestEnabled) latestTap()
        }
    }
}
