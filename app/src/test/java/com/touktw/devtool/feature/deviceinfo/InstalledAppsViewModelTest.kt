package com.touktw.devtool.feature.deviceinfo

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
        assertNull(state.error)
    }

    @Test
    fun `exposes an error instead of crashing when the provider throws`() = runTest(dispatcher) {
        val provider = mockk<InstalledAppsProvider> {
            every { listInstalledApps() } throws RuntimeException("boom")
        }

        val viewModel = InstalledAppsViewModel(provider, dispatcher)
        dispatcher.scheduler.advanceUntilIdle()

        val state = viewModel.state.value
        assertFalse(state.isLoading)
        assertEquals("boom", state.error)
    }
}
