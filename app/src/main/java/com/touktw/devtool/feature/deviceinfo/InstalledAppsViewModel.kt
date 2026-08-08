package com.touktw.devtool.feature.deviceinfo

import androidx.lifecycle.viewModelScope
import com.touktw.devtool.architecture.BaseViewModel
import com.touktw.devtool.core.util.logOnFailure
import com.touktw.devtool.support.CommonEvent
import kotlinx.coroutines.CoroutineDispatcher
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

class InstalledAppsViewModel(
    private val provider: InstalledAppsProvider,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : BaseViewModel() {

    private val _state = MutableStateFlow(InstalledAppsUiState())
    val state: StateFlow<InstalledAppsUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            val result = withContext(ioDispatcher) {
                runCatching { provider.listInstalledApps().sortedBy { it.appName.lowercase() } }
                    .logOnFailure("Failed to load installed apps")
            }
            result.fold(
                onSuccess = { apps ->
                    _state.update { copy(isLoading = false, apps = apps) }
                },
                onFailure = { e ->
                    _state.update { copy(isLoading = false) }
                    CommonEvent.Error(e.message?.takeIf { it.isNotBlank() } ?: "설치된 앱 목록을 불러오지 못했습니다").send()
                },
            )
        }
    }
}
