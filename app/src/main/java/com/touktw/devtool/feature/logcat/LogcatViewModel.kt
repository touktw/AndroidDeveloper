package com.touktw.devtool.feature.logcat

import androidx.lifecycle.viewModelScope
import com.touktw.devtool.architecture.BaseViewModel
import com.touktw.devtool.support.CommonEvent
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.ReceiveChannel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.produceIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

data class LogcatUiState(
    val hasPermission: Boolean = false,
    val isStreaming: Boolean = false,
    val lines: List<LogLine> = emptyList(),
    val searchQuery: String = "",
    val minLevel: LogLevel = LogLevel.VERBOSE,
) {
    val displayedLines: List<LogLine>
        get() = lines
            .filter { it.level.ordinal >= minLevel.ordinal }
            .filter {
                searchQuery.isBlank() ||
                    it.tag.contains(searchQuery, ignoreCase = true) ||
                    it.message.contains(searchQuery, ignoreCase = true) ||
                    it.packageName?.contains(searchQuery, ignoreCase = true) == true
            }
}

@OptIn(ExperimentalCoroutinesApi::class)
class LogcatViewModel(
    private val reader: LogcatReader,
    private val packageNameResolver: PackageNameResolver,
    private val hasPermission: () -> Boolean,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val batchWindowMs: Long = 100,
) : BaseViewModel() {

    private val _state = MutableStateFlow(LogcatUiState())
    val state: StateFlow<LogcatUiState> = _state.asStateFlow()

    init {
        refreshPermission()
    }

    fun refreshPermission() {
        val granted = hasPermission()
        _state.update { copy(hasPermission = granted) }
        if (granted && !_state.value.isStreaming) {
            startStreaming()
        }
    }

    fun updateSearchQuery(query: String) {
        _state.update { copy(searchQuery = query) }
    }

    fun updateMinLevel(level: LogLevel) {
        _state.update { copy(minLevel = level) }
    }

    fun clear() {
        _state.update { copy(lines = emptyList()) }
    }

    private fun startStreaming() {
        _state.update { copy(isStreaming = true) }
        viewModelScope.launch {
            val channel: ReceiveChannel<LogLine> = reader.start()
                .map { line -> line.copy(packageName = packageNameResolver.resolve(line.pid)) }
                .flowOn(ioDispatcher)
                .catch { e ->
                    CommonEvent.Error(
                        e.message?.takeIf { it.isNotBlank() } ?: "logcat 스트림을 시작하지 못했습니다"
                    ).send()
                }
                .produceIn(this)

            while (isActive) {
                val first = channel.receiveCatching().getOrNull() ?: break
                val batch = mutableListOf(first)
                withTimeoutOrNull(batchWindowMs) {
                    while (true) {
                        val next = channel.receiveCatching().getOrNull() ?: return@withTimeoutOrNull
                        batch.add(next)
                    }
                }
                _state.update { copy(lines = lines + batch) }
            }
            _state.update { copy(isStreaming = false) }
        }
    }
}
