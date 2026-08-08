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
class AppDetailViewModelTest {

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
    fun `loads app detail from the provider`() = runTest(dispatcher) {
        val detail = AppDetail(
            packageName = "com.example.app",
            appName = "Example",
            versionName = "1.0",
            versionCode = 1L,
            permissions = listOf("android.permission.CAMERA"),
            signatureSha256 = null,
        )
        val provider = mockk<InstalledAppsProvider> {
            every { getAppDetail("com.example.app") } returns detail
        }

        val viewModel = AppDetailViewModel("com.example.app", provider, dispatcher)
        dispatcher.scheduler.advanceUntilIdle()

        val state = viewModel.state.value
        assertFalse(state.isLoading)
        assertEquals(detail, state.detail)
    }

    @Test
    fun `sends an error event instead of crashing when the app was uninstalled`() = runTest(dispatcher) {
        val provider = mockk<InstalledAppsProvider> {
            every { getAppDetail("com.example.gone") } throws RuntimeException("boom")
        }

        val viewModel = AppDetailViewModel("com.example.gone", provider, dispatcher)
        val events = mutableListOf<Event>()
        val collectJob = launch { viewModel.event.toList(events) }
        dispatcher.scheduler.advanceUntilIdle()
        collectJob.cancel()

        val state = viewModel.state.value
        assertFalse(state.isLoading)
        assertEquals(null, state.detail)
        assertEquals(1, events.size)
        assertEquals("boom", (events.single() as CommonEvent.Error).message)
    }

    @Test
    fun `does not send an error event on success`() = runTest(dispatcher) {
        val detail = AppDetail(
            packageName = "com.example.app",
            appName = "Example",
            versionName = "1.0",
            versionCode = 1L,
            permissions = emptyList(),
            signatureSha256 = null,
        )
        val provider = mockk<InstalledAppsProvider> {
            every { getAppDetail("com.example.app") } returns detail
        }

        val viewModel = AppDetailViewModel("com.example.app", provider, dispatcher)
        val events = mutableListOf<Event>()
        val collectJob = launch { viewModel.event.toList(events) }
        dispatcher.scheduler.advanceUntilIdle()
        collectJob.cancel()

        assertTrue(events.isEmpty())
    }
}
