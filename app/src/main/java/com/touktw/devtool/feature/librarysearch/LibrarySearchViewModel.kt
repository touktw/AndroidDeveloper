package com.touktw.devtool.feature.librarysearch

import androidx.lifecycle.viewModelScope
import com.touktw.devtool.architecture.BaseViewModel
import com.touktw.devtool.support.CommonEvent
import com.touktw.devtool.support.Event
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch

data class LibrarySearchUiState(
    val query: String = "",
    val results: List<LibraryEntity> = emptyList(),
    val networkError: Boolean = false,
)

sealed interface LibrarySearchEvent : Event {
    /** 수동 새로고침이 성공했을 때. 화면에서 스낵바로 알린다. */
    data object RefreshSucceeded : LibrarySearchEvent
}

@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
class LibrarySearchViewModel(
    private val repository: LibrarySearchRepository,
    private val debounceMs: Long = 400,
) : BaseViewModel() {

    private val _state = MutableStateFlow(LibrarySearchUiState())
    val state: StateFlow<LibrarySearchUiState> = _state.asStateFlow()

    private val query = MutableStateFlow("")

    // 수동 새로고침이 성공하면 값이 증가한다. query는 StateFlow라 같은 값을 다시 넣어도
    // 재방출되지 않으므로, 갱신된 인덱스를 현재 쿼리에 반영하려면 별도 트리거가 필요하다.
    private val searchTrigger = MutableStateFlow(0)

    init {
        // Collected independently of the debounced search pipeline below so that a
        // pre-existing repository.networkError value (e.g. from a background refresh
        // that failed before this screen opened) is reflected immediately, instead of
        // being stuck at the default `false` until the first debounce window elapses.
        viewModelScope.launch {
            repository.networkError.collect { hasError ->
                _state.update { copy(networkError = hasError) }
            }
        }

        viewModelScope.launch {
            query
                .debounce(debounceMs)
                .combine(searchTrigger) { q, _ -> q }
                .flatMapLatest { q ->
                    if (q.isBlank()) flowOf(emptyList()) else repository.search(q)
                }
                .collect { list ->
                    _state.update { copy(results = list) }
                }
        }
    }

    fun updateQuery(newQuery: String) {
        _state.update { copy(query = newQuery) }
        query.value = newQuery
    }

    fun manualRefresh() {
        viewModelScope.launch {
            val ok = repository.refreshGoogleMavenIndex()
            if (ok) {
                // 새로 받은 master-index가 결과에 반영되도록 현재 쿼리로 다시 검색한다.
                searchTrigger.value += 1
                LibrarySearchEvent.RefreshSucceeded.send()
            } else {
                CommonEvent.Error("Google Maven 인덱스 새로고침에 실패했습니다").send()
            }
        }
    }
}
