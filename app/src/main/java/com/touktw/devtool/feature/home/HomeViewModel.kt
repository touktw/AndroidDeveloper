package com.touktw.devtool.feature.home

import androidx.lifecycle.viewModelScope
import com.touktw.devtool.architecture.BaseViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class HomeUiState(
    val hasNewVersion: Boolean = false
)

class HomeViewModel(
    private val updateRepository: UpdateRepository,
) : BaseViewModel() {
    private val _state = MutableStateFlow(HomeUiState())
    val state = _state.asStateFlow()

    fun checkUpdate() {
        TODO("새 버전이 있는지 확인")
        viewModelScope.launch {
            updateRepository.getLatestVersion()
        }
    }
}