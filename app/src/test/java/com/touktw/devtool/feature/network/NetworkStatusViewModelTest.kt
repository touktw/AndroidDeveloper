package com.touktw.devtool.feature.network

import com.touktw.devtool.support.CommonEvent
import com.touktw.devtool.support.Event
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

@ExperimentalCoroutinesApi
class NetworkStatusViewModelTest {

    private val dispatcher = StandardTestDispatcher()

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @AfterEach
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `loads status from the provider`() = runTest(dispatcher) {
        val status = NetworkStatusInfo(isConnected = true, transport = NetworkTransport.WIFI, ipAddress = "192.168.0.2")
        val provider = mockk<NetworkStatusProvider> {
            every { getStatus() } returns status
        }

        val viewModel = NetworkStatusViewModel(provider, dispatcher)
        dispatcher.scheduler.advanceUntilIdle()

        val state = viewModel.state.value
        assertFalse(state.isLoading)
        assertEquals(status, state.status)
    }

    @Test
    fun `sends an error event instead of crashing when the provider throws`() = runTest(dispatcher) {
        val provider = mockk<NetworkStatusProvider> {
            every { getStatus() } throws RuntimeException("boom")
        }

        val viewModel = NetworkStatusViewModel(provider, dispatcher)
        val events = mutableListOf<Event>()
        val collectJob = launch { viewModel.event.toList(events) }
        dispatcher.scheduler.advanceUntilIdle()
        collectJob.cancel()

        val state = viewModel.state.value
        assertFalse(state.isLoading)
        assertEquals(1, events.size)
        assertEquals("boom", (events.single() as CommonEvent.Error).message)
    }

    @Test
    fun `a failed refresh keeps the previously loaded status and sends an error event`() = runTest(dispatcher) {
        val status = NetworkStatusInfo(isConnected = true, transport = NetworkTransport.WIFI, ipAddress = "192.168.0.2")
        val provider = mockk<NetworkStatusProvider> {
            every { getStatus() } returns status
        }
        val viewModel = NetworkStatusViewModel(provider, dispatcher)
        dispatcher.scheduler.advanceUntilIdle()

        every { provider.getStatus() } throws RuntimeException("boom")
        val events = mutableListOf<Event>()
        val collectJob = launch { viewModel.event.toList(events) }
        viewModel.refresh()
        dispatcher.scheduler.advanceUntilIdle()
        collectJob.cancel()

        val state = viewModel.state.value
        assertEquals(status, state.status)
        assertEquals(1, events.size)
        assertEquals("boom", (events.single() as CommonEvent.Error).message)
    }

    @Test
    fun `does not send an error event on success`() = runTest(dispatcher) {
        val status = NetworkStatusInfo(isConnected = true, transport = NetworkTransport.WIFI, ipAddress = "192.168.0.2")
        val provider = mockk<NetworkStatusProvider> {
            every { getStatus() } returns status
        }

        val viewModel = NetworkStatusViewModel(provider, dispatcher)
        val events = mutableListOf<Event>()
        val collectJob = launch { viewModel.event.toList(events) }
        dispatcher.scheduler.advanceUntilIdle()
        collectJob.cancel()

        assertTrue(events.isEmpty())
    }
}
