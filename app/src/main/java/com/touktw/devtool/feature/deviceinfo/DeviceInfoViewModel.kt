package com.touktw.devtool.feature.deviceinfo

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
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
) : ViewModel() {

    private val _state = MutableStateFlow(DeviceInfoUiState())
    val state: StateFlow<DeviceInfoUiState> = _state.asStateFlow()

    init {
        load()
    }

    fun load() {
        viewModelScope.launch {
            val (spec, screen) = withContext(ioDispatcher) {
                provider.getDeviceSpec() to provider.getScreenInfo()
            }
            _state.value = DeviceInfoUiState(
                isLoading = false,
                deviceSpec = spec,
                screenInfo = screen,
            )
        }
    }
}
