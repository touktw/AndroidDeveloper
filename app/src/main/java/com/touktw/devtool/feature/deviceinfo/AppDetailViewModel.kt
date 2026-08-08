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

data class AppDetailUiState(
    val isLoading: Boolean = true,
    val detail: AppDetail? = null,
)

class AppDetailViewModel(
    private val packageName: String,
    private val provider: InstalledAppsProvider,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : BaseViewModel() {

    private val _state = MutableStateFlow(AppDetailUiState())
    val state: StateFlow<AppDetailUiState> = _state.asStateFlow()

    init {
        load()
    }

    fun load() {
        viewModelScope.launch {
            val result = withContext(ioDispatcher) {
                runCatching { provider.getAppDetail(packageName) }
                    .logOnFailure("Failed to load app detail for $packageName")
            }
            result.fold(
                onSuccess = { detail -> _state.update { copy(isLoading = false, detail = detail) } },
                onFailure = { e ->
                    _state.update { copy(isLoading = false) }
                    CommonEvent.Error(e.message?.takeIf { it.isNotBlank() } ?: "앱 정보를 불러오지 못했습니다").send()
                },
            )
        }
    }
}
