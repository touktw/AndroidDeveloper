package com.touktw.devtool.support

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.FlowCollector
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlin.concurrent.atomics.AtomicBoolean
import kotlin.concurrent.atomics.ExperimentalAtomicApi

interface Event
sealed interface CommonEvent : Event {
    data class Error(val message: String?) : CommonEvent
}

interface EventFlow<out T : Event> : Flow<T> {
    companion object {
        const val DEFAULT_REPLAY = 1
    }
}

interface MutableEventFlow<T : Event> : EventFlow<T>, FlowCollector<T>

fun <T : Event> MutableEventFlow(
    replay: Int = EventFlow.DEFAULT_REPLAY
): MutableEventFlow<T> = EventFlowImpl(replay)

fun <T : Event> MutableEventFlow<T>.asEventFlow(): EventFlow<T> = ReadOnlyEventFlow(this)

private class ReadOnlyEventFlow<T : Event>(flow: EventFlow<T>) : EventFlow<T> by flow

private class EventFlowImpl<T : Event>(
    replay: Int
) : MutableEventFlow<T> {
    private val flow: MutableSharedFlow<EventFlowSlot<T>> = MutableSharedFlow(replay = replay)

    override suspend fun collect(collector: FlowCollector<T>) {
        flow.collect { slot ->
            if (slot.markConsumed().not()) {
                collector.emit(slot.value)
            }
        }
    }

    override suspend fun emit(value: T) {
        flow.emit(EventFlowSlot(value))
    }
}

@OptIn(ExperimentalAtomicApi::class)
private class EventFlowSlot<T>(val value: T) {

    private val consumed: AtomicBoolean = AtomicBoolean(false)
    fun markConsumed(): Boolean = consumed.exchange(true)
}

@Composable
fun <E : Event> OnEvent(
    event: Flow<E>,
    lifecycleOwner: LifecycleOwner = LocalLifecycleOwner.current,
    minActiveState: Lifecycle.State = Lifecycle.State.STARTED,
    onEvent: suspend (E) -> Unit,
) {
    LaunchedEffect(Unit) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(minActiveState) {
            event.collect(onEvent)
        }
    }
}