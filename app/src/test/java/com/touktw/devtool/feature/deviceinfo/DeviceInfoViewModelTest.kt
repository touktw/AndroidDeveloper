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
        val networkInfo = NetworkInfo(isConnected = true, transport = NetworkTransport.WIFI, ip = "192.108.10.1")
        val provider = mockk<DeviceInfoProvider> {
            every { getDeviceSpec() } returns spec
            every { getScreenInfo() } returns screen
            every { getNetworkInfo() } returns networkInfo
        }

        val viewModel = DeviceInfoViewModel(provider, dispatcher)
        dispatcher.scheduler.advanceUntilIdle()

        val state = viewModel.state.value
        assertFalse(state.isLoading)
        assertEquals(spec, state.deviceSpec)
        assertEquals(screen, state.screenInfo)
        assertEquals(networkInfo, state.networkInfo)
    }

    @Test
    fun `sends an error event instead of crashing when the provider throws`() = runTest(dispatcher) {
        val provider = mockk<DeviceInfoProvider> {
            every { getDeviceSpec() } throws RuntimeException("boom")
        }

        val viewModel = DeviceInfoViewModel(provider, dispatcher)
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
    fun `falls back to the default message when the exception message is blank`() = runTest(dispatcher) {
        val provider = mockk<DeviceInfoProvider> {
            every { getDeviceSpec() } throws RuntimeException("")
        }

        val viewModel = DeviceInfoViewModel(provider, dispatcher)
        val events = mutableListOf<Event>()
        val collectJob = launch { viewModel.event.toList(events) }
        dispatcher.scheduler.advanceUntilIdle()
        collectJob.cancel()

        assertEquals("기기 정보를 불러오지 못했습니다", (events.single() as CommonEvent.Error).message)
    }

    @Test
    fun `does not send an error event on success`() = runTest(dispatcher) {
        val provider = mockk<DeviceInfoProvider> {
            every { getDeviceSpec() } returns DeviceSpec(
                model = "Pixel 8", manufacturer = "Google", osVersion = "15", apiLevel = 35,
                cpuAbi = "arm64-v8a", totalRamBytes = 8_000_000_000, availableRamBytes = 3_000_000_000,
                totalStorageBytes = 128_000_000_000, availableStorageBytes = 64_000_000_000,
            )
            every { getScreenInfo() } returns ScreenInfo(
                widthPx = 1080, heightPx = 2400, densityDpi = 420, density = 2.625f, refreshRateHz = 120f
            )
            every { getNetworkInfo() } returns NetworkInfo()
        }

        val viewModel = DeviceInfoViewModel(provider, dispatcher)
        val events = mutableListOf<Event>()
        val collectJob = launch { viewModel.event.toList(events) }
        dispatcher.scheduler.advanceUntilIdle()
        collectJob.cancel()

        assertTrue(events.isEmpty())
    }
}
