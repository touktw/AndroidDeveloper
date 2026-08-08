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
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

@ExperimentalCoroutinesApi
class DeviceInfoViewModelTest {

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
    fun `loads device spec and screen info from provider`() = runTest(dispatcher) {
        val spec = DeviceSpec(
            model = "Pixel 8", manufacturer = "Google", osVersion = "15", apiLevel = 35,
            cpuAbi = "arm64-v8a", totalRamBytes = 8_000_000_000, availableRamBytes = 3_000_000_000,
            totalStorageBytes = 128_000_000_000, availableStorageBytes = 64_000_000_000,
        )
        val screen = ScreenInfo(widthPx = 1080, heightPx = 2400, densityDpi = 420, density = 2.625f, refreshRateHz = 120f)
        val provider = mockk<DeviceInfoProvider> {
            every { getDeviceSpec() } returns spec
            every { getScreenInfo() } returns screen
        }

        val viewModel = DeviceInfoViewModel(provider, dispatcher)
        dispatcher.scheduler.advanceUntilIdle()

        val state = viewModel.state.value
        assertFalse(state.isLoading)
        assertEquals(spec, state.deviceSpec)
        assertEquals(screen, state.screenInfo)
    }

    @Test
    fun `exposes an error instead of crashing when the provider throws`() = runTest(dispatcher) {
        val provider = mockk<DeviceInfoProvider> {
            every { getDeviceSpec() } throws RuntimeException("boom")
        }

        val viewModel = DeviceInfoViewModel(provider, dispatcher)
        dispatcher.scheduler.advanceUntilIdle()

        val state = viewModel.state.value
        assertFalse(state.isLoading)
        assertEquals("boom", state.error)
    }

    @Test
    fun `consumeError clears the error after it has been shown`() = runTest(dispatcher) {
        val provider = mockk<DeviceInfoProvider> {
            every { getDeviceSpec() } throws RuntimeException("boom")
        }
        val viewModel = DeviceInfoViewModel(provider, dispatcher)
        dispatcher.scheduler.advanceUntilIdle()

        viewModel.consumeError()

        assertEquals(null, viewModel.state.value.error)
    }
}
