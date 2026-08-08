package com.touktw.devtool.feature.devoptions

import android.util.Log
import androidx.lifecycle.viewModelScope
import com.touktw.devtool.architecture.BaseViewModel
import com.touktw.devtool.support.Event
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val TAG = "DevOptionsDebug"

data class DevOptionsUiState(
    val hasPermission: Boolean = false,
    val usbDebuggingEnabled: Boolean = false,
    val wirelessDebuggingEnabled: Boolean = false,
    val wirelessDebuggingSupport: Boolean = false,
)

class DevOptionsViewModel(
    private val repository: AdbSettingsRepository,
    private val hasPermission: () -> Boolean,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : BaseViewModel<Event>() {
    private val _state = MutableStateFlow(DevOptionsUiState())
    val state: StateFlow<DevOptionsUiState> = _state.asStateFlow()

    init {
        refresh()
    }

    fun refresh() {
        val granted = hasPermission()
        Log.d(TAG, "refresh(): hasPermission=$granted")
        viewModelScope.launch {
            val (usbEnabled, wirelessEnabled, wirelessSupported) = withContext(ioDispatcher) {
                Triple(
                    if (granted) repository.isUsbDebuggingEnabled() else false,
                    if (granted) repository.isWirelessDebuggingEnabled() else false,
                    repository.isWirelessDebuggingSupported(),
                )
            }
            _state.update {
                it.copy(
                    hasPermission = granted,
                    usbDebuggingEnabled = usbEnabled,
                    wirelessDebuggingEnabled = wirelessEnabled,
                    wirelessDebuggingSupport = wirelessSupported,
                )
            }
            Log.d(TAG, "refresh(): new state=${_state.value}")
        }
    }

    fun toggleUsbDebugging(enable: Boolean) {
        Log.d(TAG, "toggleUsbDebugging($enable) called, current hasPermission=${_state.value.hasPermission}, current state=${_state.value}")
        if (!_state.value.hasPermission) {
            Log.d(TAG, "toggleUsbDebugging: no-op, hasPermission is false")
            return
        }
        viewModelScope.launch {
            // Re-read the actual system value instead of trusting setUsbDebuggingEnabled's
            // return value — Settings.Global.putInt can return false on some devices even
            // when the write actually succeeded, which left the switch stuck at the old
            // position until the screen was re-entered (and refresh() re-read ground truth).
            val reread = withContext(ioDispatcher) {
                repository.setUsbDebuggingEnabled(enable)
                repository.isUsbDebuggingEnabled()
            }
            Log.d(TAG, "toggleUsbDebugging: re-read isUsbDebuggingEnabled()=$reread, about to update state")
            _state.update { it.copy(usbDebuggingEnabled = reread) }
            Log.d(TAG, "toggleUsbDebugging: state after update=${_state.value}")
        }
    }

    fun toggleWirelessDebugging(enable: Boolean) {
        Log.d(TAG, "toggleWirelessDebugging($enable) called, current hasPermission=${_state.value.hasPermission}, current state=${_state.value}")
        if (!_state.value.hasPermission) {
            Log.d(TAG, "toggleWirelessDebugging: no-op, hasPermission is false")
            return
        }
        viewModelScope.launch {
            val reread = withContext(ioDispatcher) {
                repository.setWirelessDebuggingEnabled(enable)
                repository.isWirelessDebuggingEnabled()
            }
            Log.d(TAG, "toggleWirelessDebugging: re-read isWirelessDebuggingEnabled()=$reread, about to update state")
            _state.update { it.copy(wirelessDebuggingEnabled = reread) }
            Log.d(TAG, "toggleWirelessDebugging: state after update=${_state.value}")
        }
    }
}