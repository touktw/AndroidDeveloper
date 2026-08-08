package com.touktw.devtool.feature.quicklaunch

import android.content.Context
import androidx.core.content.edit

private const val PREFS_NAME = "debug_off_on_launch_apps"

/** Package names that should have USB/wireless debugging turned off right before launch. */
class DebugOffOnLaunchStore(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun loadEnabled(): Set<String> = prefs.all.keys

    /** Toggles the flag for [packageName] and returns the new state. */
    fun toggle(packageName: String): Boolean {
        val isEnabled = prefs.contains(packageName)
        prefs.edit {
            if (isEnabled) remove(packageName) else putBoolean(packageName, true)
        }
        return !isEnabled
    }
}
