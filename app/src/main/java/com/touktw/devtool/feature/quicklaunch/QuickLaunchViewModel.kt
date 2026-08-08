package com.touktw.devtool.feature.quicklaunch

import android.graphics.drawable.Drawable
import androidx.lifecycle.viewModelScope
import com.touktw.devtool.architecture.BaseViewModel
import com.touktw.devtool.feature.deviceinfo.InstalledAppsProvider
import com.touktw.devtool.feature.devoptions.AdbSettingsRepository
import com.touktw.devtool.support.Event
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class QuickLaunchApp(
    val packageName: String,
    val appName: String,
    val isSystemApp: Boolean,
    val icon: Drawable?,
    val launchCount: Int,
    val isPinned: Boolean,
    val disableDebugOnLaunch: Boolean,
)

data class QuickLaunchUiState(
    val isLoading: Boolean = true,
    val apps: List<QuickLaunchApp> = emptyList(),
    val searchQuery: String = "",
    val excludeSystemApps: Boolean = true,
) {
    val displayedApps: List<QuickLaunchApp>
        get() = apps
            .filter { !excludeSystemApps || !it.isSystemApp }
            .filter { searchQuery.isBlank() || it.appName.contains(searchQuery, ignoreCase = true) }
}

class QuickLaunchViewModel(
    private val installedAppsProvider: InstalledAppsProvider,
    private val appFilter: QuickLaunchAppFilter,
    private val launchCountStore: AppLaunchCountStore,
    private val pinnedAppsStore: PinnedAppsStore,
    private val debugOffOnLaunchStore: DebugOffOnLaunchStore,
    private val adbSettingsRepository: AdbSettingsRepository,
    private val hasAdbPermission: () -> Boolean,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : BaseViewModel<Event>() {

    private val _state = MutableStateFlow(QuickLaunchUiState())
    val state: StateFlow<QuickLaunchUiState> = _state.asStateFlow()

    init {
        load()
    }

    fun load() {
        viewModelScope.launch {
            val apps = withContext(ioDispatcher) {
                val counts = launchCountStore.loadCounts()
                val pinned = pinnedAppsStore.loadPinned()
                val debugOff = debugOffOnLaunchStore.loadEnabled()
                installedAppsProvider.listInstalledApps()
                    .filter { appFilter.isLaunchable(it.packageName) }
                    .map { summary ->
                        QuickLaunchApp(
                            packageName = summary.packageName,
                            appName = summary.appName,
                            isSystemApp = summary.isSystemApp,
                            icon = summary.icon,
                            launchCount = counts[summary.packageName] ?: 0,
                            isPinned = summary.packageName in pinned,
                            disableDebugOnLaunch = summary.packageName in debugOff,
                        )
                    }
                    .sortedForDisplay()
            }
            _state.update { it.copy(isLoading = false, apps = apps) }
        }
    }

    fun onSearchQueryChange(query: String) {
        _state.update { it.copy(searchQuery = query) }
    }

    fun onToggleExcludeSystemApps(exclude: Boolean) {
        _state.update { it.copy(excludeSystemApps = exclude) }
    }

    /** Called by the screen right after it has actually launched the app. */
    fun recordLaunch(packageName: String) {
        launchCountStore.recordLaunch(packageName)
        _state.update { current ->
            current.copy(
                apps = current.apps.map {
                    if (it.packageName == packageName) it.copy(launchCount = it.launchCount + 1) else it
                }.sortedForDisplay()
            )
        }
    }

    fun togglePin(packageName: String) {
        val nowPinned = pinnedAppsStore.togglePin(packageName)
        _state.update { current ->
            current.copy(
                apps = current.apps.map {
                    if (it.packageName == packageName) it.copy(isPinned = nowPinned) else it
                }.sortedForDisplay()
            )
        }
    }

    fun toggleDisableDebugOnLaunch(packageName: String) {
        val nowEnabled = debugOffOnLaunchStore.toggle(packageName)
        _state.update { current ->
            current.copy(
                apps = current.apps.map {
                    if (it.packageName == packageName) it.copy(disableDebugOnLaunch = nowEnabled) else it
                }
            )
        }
    }

    /**
     * If [packageName] is flagged to have debugging disabled before launch (and the app has
     * WRITE_SECURE_SETTINGS), turns USB/wireless debugging off first. Always calls [onReady]
     * afterward — the caller performs the actual `startActivity` there, since launching needs a
     * Context this ViewModel doesn't hold.
     */
    fun prepareLaunch(packageName: String, onReady: () -> Unit) {
        val app = _state.value.apps.firstOrNull { it.packageName == packageName }
        if (app?.disableDebugOnLaunch != true || !hasAdbPermission()) {
            onReady()
            return
        }
        viewModelScope.launch {
            withContext(ioDispatcher) {
                adbSettingsRepository.setUsbDebuggingEnabled(false)
                adbSettingsRepository.setWirelessDebuggingEnabled(false)
            }
            onReady()
        }
    }

    private fun List<QuickLaunchApp>.sortedForDisplay(): List<QuickLaunchApp> =
        sortedWith(
            compareByDescending<QuickLaunchApp> { it.isPinned }
                .thenByDescending { it.launchCount }
                .thenBy { it.appName.lowercase() }
        )
}
