package com.touktw.devtool.feature.deviceinfo

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class InstalledAppsUiState(
    val isLoading: Boolean = true,
    val apps: List<InstalledAppSummary> = emptyList(),
    val error: String? = null,
)

class InstalledAppsViewModel(
    private val provider: InstalledAppsProvider,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : ViewModel() {

    private val _state = MutableStateFlow(InstalledAppsUiState())
    val state: StateFlow<InstalledAppsUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            val result = withContext(ioDispatcher) {
                runCatching { provider.listInstalledApps().sortedBy { it.appName.lowercase() } }
            }
            result.fold(
                onSuccess = { apps -> _state.value = InstalledAppsUiState(isLoading = false, apps = apps) },
                onFailure = { e ->
                    _state.update { it.copy(isLoading = false, error = e.message ?: "설치된 앱 목록을 불러오지 못했습니다") }
                },
            )
        }
    }

    fun consumeError() {
        _state.update { it.copy(error = null) }
    }
}
