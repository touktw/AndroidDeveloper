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

    // Named `update` to match kotlinx.coroutines.flow.MutableStateFlow.update, but a
    // member extension declared here always wins overload resolution over that
    // top-level one - so delegating via `update(update)` recurses into this same
    // function instead of the stdlib one and StackOverflowErrors. Implemented as its
    // own compare-and-set loop instead, so nothing here calls back into `update`.
    protected fun <T> MutableStateFlow<T>.update(update: T.() -> T) {
        while (true) {
            val prevValue = value
            val nextValue = prevValue.update()
            if (compareAndSet(prevValue, nextValue)) return
        }
    }
}