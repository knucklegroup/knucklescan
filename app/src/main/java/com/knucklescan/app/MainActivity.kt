package com.knucklescan.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import com.knucklescan.app.ui.navigation.ScanNav
import com.knucklescan.app.ui.theme.KnuckleDarkColors
import com.knucklescan.app.ui.theme.KnuckleLightColors
import org.opencv.android.OpenCVLoader

class MainActivity : ComponentActivity() {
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
