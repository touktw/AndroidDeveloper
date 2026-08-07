package com.touktw.devtool.feature.devoptions

import androidx.lifecycle.ViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class UsbDebuggingUiState(
    val hasPermission: Boolean = false,
    val isEnabled: Boolean = false,
)

class UsbDebuggingViewModel(
    private val repository: AdbSettingsRepository,
    private val hasPermission: () -> Boolean,
) : ViewModel() {

    private val _state = MutableStateFlow(UsbDebuggingUiState())
    val state: StateFlow<UsbDebuggingUiState> = _state.asStateFlow()

    init {
        refresh()
    }

    fun refresh() {
        val granted = hasPermission()
        _state.value = UsbDebuggingUiState(
            hasPermission = granted,
            isEnabled = if (granted) repository.isUsbDebuggingEnabled() else false,
        )
    }

    fun toggle(enabled: Boolean) {
        if (!_state.value.hasPermission) return
        if (repository.setUsbDebuggingEnabled(enabled)) {
            _state.value = _state.value.copy(isEnabled = enabled)
        }
    }
}
