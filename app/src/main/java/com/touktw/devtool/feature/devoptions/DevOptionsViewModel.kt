package com.touktw.devtool.feature.devoptions

import androidx.lifecycle.viewModelScope
import com.touktw.devtool.architecture.BaseViewModel
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class DevOptionsUiState(
    val hasPermission: Boolean = false,
    val devOptions: DevOptions = DevOptions(),
    val wirelessDebuggingSupport: Boolean = false,
)

class DevOptionsViewModel(
    private val repository: AdbSettingsRepository,
    private val hasPermission: () -> Boolean,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : BaseViewModel() {
    private val _state = MutableStateFlow(DevOptionsUiState())
    val state: StateFlow<DevOptionsUiState> = _state.asStateFlow()

    init {
        refresh()
    }

    fun refresh() {
        val granted = hasPermission()
        viewModelScope.launch {
            val (devOptions, wirelessSupported) = withContext(ioDispatcher) {
                Pair(
                    if (granted) repository.getDevOptions() else DevOptions(),
                    repository.isWirelessDebuggingSupported(),
                )
            }
            _state.update {
                copy(
                    hasPermission = granted,
                    devOptions = devOptions,
                    wirelessDebuggingSupport = wirelessSupported,
                )
            }
        }
    }

    fun toggleUsbDebugging(enable: Boolean) {
        if (!_state.value.hasPermission) {
            return
        }
        viewModelScope.launch {
            // Re-read the actual system value instead of trusting setUsbDebuggingEnabled's
            // return value — Settings.Global.putInt can return false on some devices even
            // when the write actually succeeded, which left the switch stuck at the old
            // position until the screen was re-entered (and refresh() re-read ground truth).
            val reread = withContext(ioDispatcher) {
                repository.setUsbDebuggingEnabled(enable)
                repository.getDevOptions()
            }
            _state.update { copy(devOptions = reread) }
        }
    }

    fun toggleWirelessDebugging(enable: Boolean) {
        if (!_state.value.hasPermission) {
            return
        }
        viewModelScope.launch {
            val reread = withContext(ioDispatcher) {
                repository.setWirelessDebuggingEnabled(enable)
                repository.getDevOptions()
            }
            _state.update { copy(devOptions = reread) }
        }
    }

    fun toggleStayOnWhileCharging(enable: Boolean) {
        if (!_state.value.hasPermission) {
            return
        }
        viewModelScope.launch {
            val reread = withContext(ioDispatcher) {
                repository.setStayOnWhileCharging(enable)
                repository.getDevOptions()
            }
            _state.update { copy(devOptions = reread) }
        }
    }
}