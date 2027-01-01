package com.simhasage.shape

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.simhasage.shape.ui.Root
import com.simhasage.shape.ui.ShapeTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val bars = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        enableEdgeToEdge(bars, bars)
        setContent { ShapeTheme { Root(application as ShapeApp) } }
    }

    /** Focus, not onResume: behind a locked screen the app can be resumed while nobody sees it. */
    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        Notifications.appInFront = hasFocus
        if (hasFocus) Notifications.cancelDone(this)
    }

    override fun onPause() {
        Notifications.appInFront = false
        super.onPause()
    }
}
