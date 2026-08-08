package com.touktw.devtool.core.theme

import android.content.Context
import androidx.core.content.edit
import com.touktw.devtool.core.util.logOnFailure

private const val PREFS_NAME = "theme_prefs"
private const val KEY_THEME_MODE = "theme_mode"

class ThemePreferenceStore(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun load(): ThemeMode {
        val raw = prefs.getString(KEY_THEME_MODE, null) ?: return ThemeMode.SYSTEM
        return runCatching { ThemeMode.valueOf(raw) }
            .logOnFailure("Invalid stored theme mode: $raw")
            .getOrDefault(ThemeMode.SYSTEM)
    }

    fun save(mode: ThemeMode) {
        prefs.edit { putString(KEY_THEME_MODE, mode.name) }
    }
}
