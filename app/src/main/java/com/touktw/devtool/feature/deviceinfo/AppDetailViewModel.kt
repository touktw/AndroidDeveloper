package com.touktw.devtool.feature.deviceinfo

import androidx.lifecycle.viewModelScope
import com.touktw.devtool.architecture.BaseViewModel
import com.touktw.devtool.support.CommonEvent
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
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
            val result = withContext(ioDispatcher) { runCatching { provider.getAppDetail(packageName) } }
            result.fold(
                onSuccess = { detail -> _state.value = AppDetailUiState(isLoading = false, detail = detail) },
                onFailure = { e ->
                    _state.update { it.copy(isLoading = false) }
                    CommonEvent.Error(e.message ?: "앱 정보를 불러오지 못했습니다").send()
                },
            )
        }
    }
}
