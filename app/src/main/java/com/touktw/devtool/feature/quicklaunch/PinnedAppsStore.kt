package com.touktw.devtool.feature.quicklaunch

import android.content.Context
import androidx.core.content.edit

private const val PREFS_NAME = "pinned_apps"

class PinnedAppsStore(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun loadPinned(): Set<String> = prefs.all.keys

    /** Toggles the pin state for [packageName] and returns the new state. */
    fun togglePin(packageName: String): Boolean {
        val isPinned = prefs.contains(packageName)
        prefs.edit {
            if (isPinned) remove(packageName) else putBoolean(packageName, true)
        }
        return !isPinned
    }
}
