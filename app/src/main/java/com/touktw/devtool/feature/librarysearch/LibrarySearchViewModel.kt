package com.touktw.devtool.feature.librarysearch

import androidx.lifecycle.viewModelScope
import com.touktw.devtool.architecture.BaseViewModel
import com.touktw.devtool.support.CommonEvent
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch

data class LibrarySearchUiState(
    val query: String = "",
    val results: List<LibraryEntity> = emptyList(),
    val networkError: Boolean = false,
)

@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
class LibrarySearchViewModel(
    private val repository: LibrarySearchRepository,
    private val debounceMs: Long = 400,
) : BaseViewModel() {

    private val _state = MutableStateFlow(LibrarySearchUiState())
    val state: StateFlow<LibrarySearchUiState> = _state.asStateFlow()

    private val query = MutableStateFlow("")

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
            if (!ok) {
                CommonEvent.Error("Google Maven 인덱스 새로고침에 실패했습니다").send()
            }
        }
    }
}
