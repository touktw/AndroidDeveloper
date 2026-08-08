package com.touktw.devtool.feature.network

import androidx.lifecycle.viewModelScope
import com.touktw.devtool.architecture.BaseViewModel
import com.touktw.devtool.core.util.logOnFailure
import com.touktw.devtool.support.CommonEvent
import kotlinx.coroutines.CoroutineDispatcher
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
            val result = withContext(ioDispatcher) {
                runCatching { provider.getStatus() }.logOnFailure("Failed to load network status")
            }
            result.fold(
                onSuccess = { status ->
                    _state.update {
                        copy(
                            isLoading = false,
                            status = status,
                        )
                    }
                },
                onFailure = { e ->
                    // Keep the previously loaded status on a failed refresh instead of wiping it out.
                    _state.update { copy(isLoading = false) }
                    CommonEvent.Error(e.message?.takeIf { it.isNotBlank() } ?: "네트워크 상태를 불러오지 못했습니다").send()
                },
            )
        }
    }
}
