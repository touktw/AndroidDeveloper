package com.touktw.devtool.feature.devoptions

import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

@ExperimentalCoroutinesApi
class DevOptionsViewModelTest {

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
    fun `reflects no permission and both toggles disabled when permission is not granted`() = runTest(dispatcher) {
        val repository = mockk<AdbSettingsRepository> {
            every { isWirelessDebuggingSupported() } returns true
        }

        val viewModel = DevOptionsViewModel(repository, hasPermission = { false }, ioDispatcher = dispatcher)
        dispatcher.scheduler.advanceUntilIdle()

        assertFalse(viewModel.state.value.hasPermission)
        assertFalse(viewModel.state.value.devOptions.usbDebugging)
        assertFalse(viewModel.state.value.devOptions.wirelessDebugging)
        assertFalse(viewModel.state.value.devOptions.stayOnWhileCharging)
    }

    @Test
    fun `loads both usb and wireless enabled state when permission is granted`() = runTest(dispatcher) {
        val repository = mockk<AdbSettingsRepository> {
            every { getDevOptions() } returns DevOptions(usbDebugging = true, wirelessDebugging = true, stayOnWhileCharging = true)
            every { isWirelessDebuggingSupported() } returns true
        }

        val viewModel = DevOptionsViewModel(repository, hasPermission = { true }, ioDispatcher = dispatcher)
        dispatcher.scheduler.advanceUntilIdle()

        assertTrue(viewModel.state.value.hasPermission)
        assertTrue(viewModel.state.value.devOptions.usbDebugging)
        assertTrue(viewModel.state.value.devOptions.wirelessDebugging)
        assertTrue(viewModel.state.value.devOptions.stayOnWhileCharging)
    }

    @Test
    fun `wirelessDebuggingSupport reflects the repository regardless of permission`() = runTest(dispatcher) {
        val repository = mockk<AdbSettingsRepository>(relaxed = true) {
            every { isWirelessDebuggingSupported() } returns false
        }

        val viewModel = DevOptionsViewModel(repository, hasPermission = { true }, ioDispatcher = dispatcher)
        dispatcher.scheduler.advanceUntilIdle()

        assertFalse(viewModel.state.value.wirelessDebuggingSupport)
    }

    @Test
    fun `refresh updates usb and wireless state together, not independently`() = runTest(dispatcher) {
        val repository = mockk<AdbSettingsRepository>()
        every { repository.isWirelessDebuggingSupported() } returns true
        every { repository.getDevOptions() } returns DevOptions()

        val viewModel = DevOptionsViewModel(repository, hasPermission = { true }, ioDispatcher = dispatcher)
        dispatcher.scheduler.advanceUntilIdle()
        assertFalse(viewModel.state.value.devOptions.usbDebugging)
        assertFalse(viewModel.state.value.devOptions.wirelessDebugging)
        assertFalse(viewModel.state.value.devOptions.stayOnWhileCharging)

        every { repository.getDevOptions() } returns DevOptions(usbDebugging = true, wirelessDebugging = true, stayOnWhileCharging = true)
        viewModel.refresh()
        dispatcher.scheduler.advanceUntilIdle()

        // A single refresh() call must pick up both USB and wireless state together —
        // this is the fix for the bug where separate ViewModels desynced after
        // granting adb permission and refreshing only one of them.
        assertTrue(viewModel.state.value.devOptions.usbDebugging)
        assertTrue(viewModel.state.value.devOptions.wirelessDebugging)
        assertTrue(viewModel.state.value.devOptions.stayOnWhileCharging)
    }

    @Test
    fun `toggleUsbDebugging is a no-op without permission`() = runTest(dispatcher) {
        val repository = mockk<AdbSettingsRepository>(relaxed = true)
        val viewModel = DevOptionsViewModel(repository, hasPermission = { false }, ioDispatcher = dispatcher)
        dispatcher.scheduler.advanceUntilIdle()

        viewModel.toggleUsbDebugging(true)
        dispatcher.scheduler.advanceUntilIdle()

        verify(exactly = 0) { repository.setUsbDebuggingEnabled(any()) }
    }

    @Test
    fun `toggleUsbDebugging writes through repository and updates state when permission is granted`() = runTest(dispatcher) {
        val repository = mockk<AdbSettingsRepository> {
            every { getDevOptions() } returns DevOptions()
            every { isWirelessDebuggingSupported() } returns true
            every { setUsbDebuggingEnabled(true) } returns true
        }
        val viewModel = DevOptionsViewModel(repository, hasPermission = { true }, ioDispatcher = dispatcher)
        dispatcher.scheduler.advanceUntilIdle()

        every { repository.getDevOptions() } returns DevOptions(usbDebugging = true)
        viewModel.toggleUsbDebugging(true)
        dispatcher.scheduler.advanceUntilIdle()

        assertTrue(viewModel.state.value.devOptions.usbDebugging)
        verify { repository.setUsbDebuggingEnabled(true) }
    }

    @Test
    fun `toggleUsbDebugging still reflects the real system state when the write reports failure`() = runTest(dispatcher) {
        // Settings.Global.putInt can return false on some devices even when the
        // write actually succeeded — the switch must not trust that return value,
        // it must re-read the real state. Regression test for the bug where the
        // switch appeared stuck until the screen was re-entered.
        val repository = mockk<AdbSettingsRepository> {
            every { getDevOptions() } returns DevOptions()
            every { isWirelessDebuggingSupported() } returns true
            every { setUsbDebuggingEnabled(true) } returns false
        }
        val viewModel = DevOptionsViewModel(repository, hasPermission = { true }, ioDispatcher = dispatcher)
        dispatcher.scheduler.advanceUntilIdle()

        every { repository.getDevOptions() } returns DevOptions(usbDebugging = true)
        viewModel.toggleUsbDebugging(true)
        dispatcher.scheduler.advanceUntilIdle()

        assertTrue(viewModel.state.value.devOptions.usbDebugging)
    }

    @Test
    fun `toggleWirelessDebugging is a no-op without permission`() = runTest(dispatcher) {
        val repository = mockk<AdbSettingsRepository>(relaxed = true)
        val viewModel = DevOptionsViewModel(repository, hasPermission = { false }, ioDispatcher = dispatcher)
        dispatcher.scheduler.advanceUntilIdle()

        viewModel.toggleWirelessDebugging(true)
        dispatcher.scheduler.advanceUntilIdle()

        verify(exactly = 0) { repository.setWirelessDebuggingEnabled(any()) }
    }

    @Test
    fun `toggleWirelessDebugging writes through repository and updates state when permission is granted`() = runTest(dispatcher) {
        val repository = mockk<AdbSettingsRepository> {
            every { getDevOptions() } returns DevOptions()
            every { isWirelessDebuggingSupported() } returns true
            every { setWirelessDebuggingEnabled(true) } returns true
        }
        val viewModel = DevOptionsViewModel(repository, hasPermission = { true }, ioDispatcher = dispatcher)
        dispatcher.scheduler.advanceUntilIdle()

        every { repository.getDevOptions() } returns DevOptions(wirelessDebugging = true)
        viewModel.toggleWirelessDebugging(true)
        dispatcher.scheduler.advanceUntilIdle()

        assertTrue(viewModel.state.value.devOptions.wirelessDebugging)
        verify { repository.setWirelessDebuggingEnabled(true) }
    }
}
