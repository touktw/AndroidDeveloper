package com.touktw.devtool.feature.deviceinfo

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
class InstalledAppsViewModelTest {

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
    fun `loads apps sorted by name from the provider`() = runTest(dispatcher) {
        val appB = InstalledAppSummary("com.b", "Bravo", null, false, null)
        val appA = InstalledAppSummary("com.a", "alpha", null, false, null)
        val provider = mockk<InstalledAppsProvider> {
            every { listInstalledApps() } returns listOf(appB, appA)
        }

        val viewModel = InstalledAppsViewModel(provider, dispatcher)
        dispatcher.scheduler.advanceUntilIdle()

        val state = viewModel.state.value
        assertFalse(state.isLoading)
        assertEquals(listOf(appA, appB), state.apps)
    }

    @Test
    fun `sends an error event instead of crashing when the provider throws`() = runTest(dispatcher) {
        val provider = mockk<InstalledAppsProvider> {
            every { listInstalledApps() } throws RuntimeException("boom")
        }

        val viewModel = InstalledAppsViewModel(provider, dispatcher)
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
    fun `does not send an error event on success`() = runTest(dispatcher) {
        val provider = mockk<InstalledAppsProvider> {
            every { listInstalledApps() } returns emptyList()
        }

        val viewModel = InstalledAppsViewModel(provider, dispatcher)
        val events = mutableListOf<Event>()
        val collectJob = launch { viewModel.event.toList(events) }
        dispatcher.scheduler.advanceUntilIdle()
        collectJob.cancel()

        assertTrue(events.isEmpty())
    }
}
