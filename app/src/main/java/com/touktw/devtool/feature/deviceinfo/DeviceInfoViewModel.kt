package com.touktw.devtool.feature.deviceinfo

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class DeviceInfoUiState(
    val isLoading: Boolean = true,
    val deviceSpec: DeviceSpec? = null,
    val screenInfo: ScreenInfo? = null,
)

class DeviceInfoViewModel(private val provider: DeviceInfoProvider) : ViewModel() {

    private val _state = MutableStateFlow(DeviceInfoUiState())
    val state: StateFlow<DeviceInfoUiState> = _state.asStateFlow()

    init {
        load()
    }

    fun load() {
        viewModelScope.launch {
            _state.value = DeviceInfoUiState(
                isLoading = false,
                deviceSpec = provider.getDeviceSpec(),
                screenInfo = provider.getScreenInfo(),
            )
        }
    }
}
