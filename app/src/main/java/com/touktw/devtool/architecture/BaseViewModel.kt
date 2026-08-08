package com.touktw.devtool.architecture

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.touktw.devtool.support.Event
import com.touktw.devtool.support.MutableEventFlow
import com.touktw.devtool.support.asEventFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

abstract class BaseViewModel : ViewModel() {
    private val _event = MutableEventFlow<Event>()
    val event = _event.asEventFlow()

    protected fun Event.send() {
        val event = this
        viewModelScope.launch {
            _event.emit(event)
        }
    }

    protected fun <T> MutableStateFlow<T>.update(update: T.() -> T) {
        update(update)
    }
}