package com.touktw.devtool.feature.deviceinfo

import androidx.lifecycle.viewModelScope
import com.touktw.devtool.architecture.BaseViewModel
import com.touktw.devtool.core.util.logOnFailure
import com.touktw.devtool.support.CommonEvent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class DeviceInfoUiState(
    val isLoading: Boolean = true,
    val deviceSpec: DeviceSpec? = null,
    val screenInfo: ScreenInfo? = null,
)

class DeviceInfoViewModel(
    private val provider: DeviceInfoProvider,
    private val ioDispatcher: kotlinx.coroutines.CoroutineDispatcher = Dispatchers.IO,
) : BaseViewModel() {

    private val _state = MutableStateFlow(DeviceInfoUiState())
    val state: StateFlow<DeviceInfoUiState> = _state.asStateFlow()

    init {
        load()
    }

    fun load() {
        viewModelScope.launch {
            val result = withContext(ioDispatcher) {
                runCatching { provider.getDeviceSpec() to provider.getScreenInfo() }
                    .logOnFailure("Failed to load device info")
            }
            result.fold(
                onSuccess = { (spec, screen) ->
                    _state.update { copy(isLoading = false, deviceSpec = spec, screenInfo = screen) }
                },
                onFailure = { e ->
                    _state.update { copy(isLoading = false) }
                    CommonEvent.Error(e.message?.takeIf { it.isNotBlank() } ?: "기기 정보를 불러오지 못했습니다").send()
                },
            )
        }
    }
}
