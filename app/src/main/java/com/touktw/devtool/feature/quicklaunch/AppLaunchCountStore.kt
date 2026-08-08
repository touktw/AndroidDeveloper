package com.touktw.devtool.feature.quicklaunch

import android.content.Context
import androidx.core.content.edit

private const val PREFS_NAME = "app_launch_counts"

class AppLaunchCountStore(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun loadCounts(): Map<String, Int> =
        prefs.all.mapNotNull { (key, value) -> (value as? Int)?.let { key to it } }.toMap()

    fun recordLaunch(packageName: String) {
        val current = prefs.getInt(packageName, 0)
        prefs.edit { putInt(packageName, current + 1) }
    }
}
