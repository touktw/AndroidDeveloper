package com.touktw.devtool.feature.devoptions

import androidx.lifecycle.ViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class DevOptionsUiState(
    val hasPermission: Boolean = false,
    val usbDebuggingEnabled: Boolean = false,
    val wirelessDebuggingEnabled: Boolean = false,
    val wirelessDebuggingSupport: Boolean = false,
)

class DevOptionsViewModel(
    private val repository: AdbSettingsRepository,
    private val hasPermission: () -> Boolean,
) : ViewModel() {
    private val _state = MutableStateFlow(DevOptionsUiState())
    val state: StateFlow<DevOptionsUiState> = _state.asStateFlow()

    init {
        refresh()
    }

    fun refresh() {
        val granted = hasPermission()
        _state.update {
            it.copy(
                hasPermission = granted,
                usbDebuggingEnabled = if (granted) repository.isUsbDebuggingEnabled() else false,
                wirelessDebuggingEnabled = if (granted) repository.isWirelessDebuggingEnabled() else false,
                wirelessDebuggingSupport = repository.isWirelessDebuggingSupported()
            )
        }
    }

    fun toggleUsbDebugging(enable: Boolean) {
        if (!_state.value.hasPermission) return
        if (repository.setUsbDebuggingEnabled(enable)) {
            _state.update { it.copy(usbDebuggingEnabled = enable) }
        }
    }

    fun toggleWirelessDebugging(enable: Boolean) {
        if (!_state.value.hasPermission) return
        if (repository.setWirelessDebuggingEnabled(enable)) {
            _state.update { it.copy(wirelessDebuggingEnabled = enable) }
        }
    }

}