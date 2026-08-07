package com.touktw.devtool

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.touktw.devtool.core.ui.DevToolNavDisplay
import com.touktw.devtool.core.ui.DevToolTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            DevToolTheme {
                DevToolNavDisplay()
            }
        }
    }
}
