package com.touktw.devtool.feature.deviceinfo

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class InstalledAppsUiState(
    val isLoading: Boolean = true,
    val apps: List<InstalledAppSummary> = emptyList(),
)

class InstalledAppsViewModel(private val provider: InstalledAppsProvider) : ViewModel() {

    private val _state = MutableStateFlow(InstalledAppsUiState())
    val state: StateFlow<InstalledAppsUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            val apps = withContext(Dispatchers.IO) {
                provider.listInstalledApps().sortedBy { it.appName.lowercase() }
            }
            _state.value = InstalledAppsUiState(isLoading = false, apps = apps)
        }
    }
}
