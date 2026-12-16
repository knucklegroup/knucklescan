package com.knucklescan.app.ui.components

import android.view.OrientationEventListener
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import android.content.res.Configuration

/**
 * Physical-device rotation bucket for a portrait-locked activity: buttons
 * keep their positions while icons counter-rotate to stay upright.
 * Unknown sensor readings hold the previous bucket.
 */
fun rotationForSensorAngle(angle: Int, previous: Float = 0f): Float {
    // Counter-rotation is the negation of the sensor bucket (90 <-> 270):
    // the device turned one way means locked content appears tilted the other.
    if (angle < 0) return previous
    return when (angle) {
        in 0..44 -> 0f
        in 45..134 -> 270f
        in 135..224 -> 180f
        in 225..314 -> 90f
        else -> 0f
    }
}

/** Animated device rotation in degrees; drives icon counter-rotation. */
@Composable
fun rememberPhysicalRotation(): Float {
    val context = LocalContext.current
    // Only portrait-locked screens counter-rotate; natively landscape screens
    // (Book mode) already lay out in the physical orientation.
    val portrait = LocalConfiguration.current.orientation == Configuration.ORIENTATION_PORTRAIT
    var bucket by remember { mutableStateOf(0f) }
    DisposableEffect(context) {
        val listener = object : OrientationEventListener(context) {
            override fun onOrientationChanged(angle: Int) {
                bucket = rotationForSensorAngle(angle, bucket)
            }
        }
        listener.enable()
        onDispose { listener.disable() }
    }
    val animated by animateFloatAsState(bucket, label = "physicalRotation")
    return if (portrait) animated else 0f
}


