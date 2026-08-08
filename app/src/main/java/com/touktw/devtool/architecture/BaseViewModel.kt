package com.touktw.devtool.architecture

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.touktw.devtool.support.Event
import com.touktw.devtool.support.MutableEventFlow
import com.touktw.devtool.support.asEventFlow
import kotlinx.coroutines.launch

abstract class BaseViewModel<E : Event> : ViewModel() {
    private val _event = MutableEventFlow<E>()
    val event = _event.asEventFlow()

    protected fun E.send() {
        viewModelScope.launch { _event.emit(this@send) }
    }
}