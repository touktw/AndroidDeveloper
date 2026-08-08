package com.touktw.devtool.feature.network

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

data class NetworkStatusUiState(
    val isLoading: Boolean = true,
    val status: NetworkStatusInfo? = null,
)

class NetworkStatusViewModel(
    private val provider: NetworkStatusProvider,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : BaseViewModel() {

    private val _state = MutableStateFlow(NetworkStatusUiState())
    val state: StateFlow<NetworkStatusUiState> = _state.asStateFlow()

    init {
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            val result = withContext(ioDispatcher) { runCatching { provider.getStatus() } }
            result.fold(
                onSuccess = { status ->
                    _state.update {
                        it.copy(
                            isLoading = false,
                            status = status,
                        )
                    }
                },
                onFailure = { e ->
                    // Keep the previously loaded status on a failed refresh instead of wiping it out.
                    _state.update { it.copy(isLoading = false) }
                    CommonEvent.Error(e.message ?: "네트워크 상태를 불러오지 못했습니다").send()
                },
            )
        }
    }
}
