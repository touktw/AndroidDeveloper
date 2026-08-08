package com.touktw.devtool

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.touktw.devtool.core.ui.DevOptionsKey
import com.touktw.devtool.core.ui.DevToolNavDisplay
import com.touktw.devtool.core.ui.DevToolTheme
import com.touktw.devtool.core.ui.HomeKey

class MainActivity : ComponentActivity() {

    companion object {
        const val EXTRA_OPEN_DEV_OPTIONS = "open_dev_options"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val startDestination = startDestinationFor(intent)
        setContent {
            DevToolTheme {
                DevToolNavDisplay(startDestination = startDestination)
            }
        }
    }

    private fun startDestinationFor(intent: Intent?) =
        if (intent?.getBooleanExtra(EXTRA_OPEN_DEV_OPTIONS, false) == true) DevOptionsKey else HomeKey
}
