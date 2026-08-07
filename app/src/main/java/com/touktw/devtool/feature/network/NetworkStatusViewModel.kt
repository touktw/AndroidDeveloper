package com.touktw.devtool.feature.network

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class NetworkStatusUiState(
    val isLoading: Boolean = true,
    val status: NetworkStatusInfo? = null,
)

class NetworkStatusViewModel(private val provider: NetworkStatusProvider) : ViewModel() {

    private val _state = MutableStateFlow(NetworkStatusUiState())
    val state: StateFlow<NetworkStatusUiState> = _state.asStateFlow()

    init {
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            val status = withContext(Dispatchers.IO) { provider.getStatus() }
            _state.value = NetworkStatusUiState(isLoading = false, status = status)
        }
    }
}
