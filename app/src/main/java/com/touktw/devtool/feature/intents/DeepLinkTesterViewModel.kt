package com.touktw.devtool.feature.intents

import com.touktw.devtool.architecture.BaseViewModel
import com.touktw.devtool.support.CommonEvent
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class DeepLinkTesterUiState(
    val uriInput: String = "",
    val history: List<String> = emptyList(),
)

class DeepLinkTesterViewModel(
    private val historyStore: IntentHistoryStore,
) : BaseViewModel() {

    private val _state = MutableStateFlow(DeepLinkTesterUiState(history = historyStore.load()))
    val state: StateFlow<DeepLinkTesterUiState> = _state.asStateFlow()

    fun onUriInputChange(value: String) {
        _state.update { copy(uriInput = value) }
    }

    /**
     * 공백이면 아무 것도 하지 않고 null을 반환한다. 그 외에는 trim한 URI를 히스토리에 기록하고
     * 입력 필드도 그 값으로 맞춘 뒤, Screen이 실제 startActivity에 사용할 URI 문자열을 반환한다.
     */
    fun prepareLaunch(uri: String): String? {
        val trimmed = uri.trim()
        if (trimmed.isEmpty()) return null
        historyStore.record(trimmed)
        _state.update { copy(uriInput = trimmed, history = historyStore.load()) }
        return trimmed
    }

    fun reportLaunchFailed() {
        CommonEvent.Error("실행할 수 있는 앱이 없습니다.").send()
    }

    fun deleteHistoryItem(uri: String) {
        historyStore.remove(uri)
        _state.update { copy(history = historyStore.load()) }
    }
}
