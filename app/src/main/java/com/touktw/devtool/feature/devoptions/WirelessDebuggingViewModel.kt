package com.touktw.devtool.feature.devoptions

import androidx.lifecycle.ViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class WirelessDebuggingUiState(
    val isSupported: Boolean = false,
    val hasPermission: Boolean = false,
    val isEnabled: Boolean = false,
)

class WirelessDebuggingViewModel(
    private val repository: AdbSettingsRepository,
    private val hasPermission: () -> Boolean,
) : ViewModel() {

    private val _state = MutableStateFlow(WirelessDebuggingUiState())
    val state: StateFlow<WirelessDebuggingUiState> = _state.asStateFlow()

    init {
        refresh()
    }

    fun refresh() {
        val supported = repository.isWirelessDebuggingSupported()
        val granted = supported && hasPermission()
        _state.value = WirelessDebuggingUiState(
            isSupported = supported,
            hasPermission = granted,
            isEnabled = if (granted) repository.isWirelessDebuggingEnabled() else false,
        )
    }

    fun toggle(enabled: Boolean) {
        if (!_state.value.hasPermission) return
        if (repository.setWirelessDebuggingEnabled(enabled)) {
            _state.value = _state.value.copy(isEnabled = enabled)
        }
    }
}
