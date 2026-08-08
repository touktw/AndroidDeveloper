package com.touktw.devtool.core.theme

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * App-wide theme selection, held as a Koin singleton (not a ViewModel) so both the
 * top-level [com.touktw.devtool.core.ui.DevToolTheme] wrapper and the theme dropdown
 * observe the exact same instance — a per-NavEntry ViewModel would give each screen its
 * own isolated state and changing the theme on one screen wouldn't repaint the others.
 */
class ThemeController(private val store: ThemePreferenceStore) {
    private val _themeMode = MutableStateFlow(store.load())
    val themeMode: StateFlow<ThemeMode> = _themeMode.asStateFlow()

    fun setThemeMode(mode: ThemeMode) {
        _themeMode.value = mode
        store.save(mode)
    }
}
