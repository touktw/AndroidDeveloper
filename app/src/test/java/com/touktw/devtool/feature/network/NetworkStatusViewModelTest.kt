package com.touktw.devtool.feature.network

import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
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
        assertNull(state.error)
    }

    @Test
    fun `exposes an error instead of crashing when the provider throws`() = runTest(dispatcher) {
        val provider = mockk<NetworkStatusProvider> {
            every { getStatus() } throws RuntimeException("boom")
        }

        val viewModel = NetworkStatusViewModel(provider, dispatcher)
        dispatcher.scheduler.advanceUntilIdle()

        val state = viewModel.state.value
        assertFalse(state.isLoading)
        assertEquals("boom", state.error)
    }

    @Test
    fun `a failed refresh keeps the previously loaded status`() = runTest(dispatcher) {
        val status = NetworkStatusInfo(isConnected = true, transport = NetworkTransport.WIFI, ipAddress = "192.168.0.2")
        val provider = mockk<NetworkStatusProvider> {
            every { getStatus() } returns status
        }
        val viewModel = NetworkStatusViewModel(provider, dispatcher)
        dispatcher.scheduler.advanceUntilIdle()

        every { provider.getStatus() } throws RuntimeException("boom")
        viewModel.refresh()
        dispatcher.scheduler.advanceUntilIdle()

        val state = viewModel.state.value
        assertEquals(status, state.status)
        assertEquals("boom", state.error)
    }
}
