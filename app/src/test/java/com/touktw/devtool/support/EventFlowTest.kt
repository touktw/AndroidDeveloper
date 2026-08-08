package com.touktw.devtool.support

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

@ExperimentalCoroutinesApi
class EventFlowTest {

    // Regression coverage for #23: the old error-handling design carried errors on a
    // StateFlow<UiState>.error field, so two consecutive equal error messages
    // conflated into a single emission and the second failure was silently dropped.
    // EventFlow is backed by MutableSharedFlow (no equality-based conflation) and
    // wraps every emission in a fresh EventFlowSlot, so this must not reproduce here.
    @Test
    fun `emitting the same error message twice delivers both events`() = runTest {
        val eventFlow = MutableEventFlow<Event>()
        val collected = mutableListOf<Event>()
        val job = launch { eventFlow.collect { collected.add(it) } }
        runCurrent()

        eventFlow.emit(CommonEvent.Error("boom"))
        runCurrent()
        eventFlow.emit(CommonEvent.Error("boom"))
        runCurrent()

        job.cancel()
        assertEquals(2, collected.size)
    }

    // Regression coverage for #20: the old design called consumeError() only after
    // showSnackbar() finished, so cancelling mid-snackbar (navigation, rotation) left
    // the error state un-consumed and it re-fired on the next collection. EventFlow
    // marks a slot consumed synchronously, before the downstream (suspending) handler
    // runs - so a collector cancelled mid-handling must not cause the event to be
    // redelivered to a later collector.
    @Test
    fun `an event is not redelivered to a later collector after the first collector is cancelled mid-handling`() = runTest {
        val eventFlow = MutableEventFlow<Event>()
        eventFlow.emit(CommonEvent.Error("boom"))

        val startedHandling = CompletableDeferred<Unit>()
        val firstCollector = launch {
            eventFlow.collect {
                startedHandling.complete(Unit)
                awaitCancellation() // simulate showSnackbar() suspended when the screen is left
            }
        }
        startedHandling.await()
        firstCollector.cancel()
        firstCollector.join()

        val secondCollected = mutableListOf<Event>()
        val secondCollector = launch { eventFlow.collect { secondCollected.add(it) } }
        runCurrent()
        secondCollector.cancel()

        assertTrue(secondCollected.isEmpty())
    }
}
