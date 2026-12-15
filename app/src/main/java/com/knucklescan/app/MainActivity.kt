package com.knucklescan.app

import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import com.knucklescan.app.ui.navigation.ScanNav
import com.knucklescan.app.ui.theme.KnuckleDarkColors
import com.knucklescan.app.ui.theme.KnuckleLightColors
import org.opencv.android.OpenCVLoader

class MainActivity : ComponentActivity() {
    /** Set by the scanner UI; returns true when the key was used to capture. */
    var onVolumeCapture: (() -> Boolean)? = null

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (keyCode == KeyEvent.KEYCODE_VOLUME_UP || keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) {
            if (onVolumeCapture?.invoke() == true) return true
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Thread({ OpenCVLoader.initDebug() }, "opencv-init").start()
        setContent {
            MaterialTheme(colorScheme = if (isSystemInDarkTheme()) KnuckleDarkColors else KnuckleLightColors) {
                ScanNav()
            }
        }
    }
}
