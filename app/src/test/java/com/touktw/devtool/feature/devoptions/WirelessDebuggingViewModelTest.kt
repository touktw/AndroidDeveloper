package com.touktw.devtool.feature.devoptions

import io.mockk.every
import io.mockk.mockk
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class WirelessDebuggingViewModelTest {

    @Test
    fun `hides toggle when OS does not support wireless debugging`() {
        val repository = mockk<AdbSettingsRepository> {
            every { isWirelessDebuggingSupported() } returns false
        }

        val viewModel = WirelessDebuggingViewModel(repository, hasPermission = { true })

        assertFalse(viewModel.state.value.isSupported)
    }

    @Test
    fun `loads current enabled state when supported and permission granted`() {
        val repository = mockk<AdbSettingsRepository> {
            every { isWirelessDebuggingSupported() } returns true
            every { isWirelessDebuggingEnabled() } returns true
        }

        val viewModel = WirelessDebuggingViewModel(repository, hasPermission = { true })

        assertTrue(viewModel.state.value.isSupported)
        assertTrue(viewModel.state.value.hasPermission)
        assertTrue(viewModel.state.value.isEnabled)
    }

    @Test
    fun `toggle is a no-op without permission`() {
        val repository = mockk<AdbSettingsRepository>(relaxed = true) {
            every { isWirelessDebuggingSupported() } returns true
        }
        val viewModel = WirelessDebuggingViewModel(repository, hasPermission = { false })

        viewModel.toggle(true)

        assertFalse(viewModel.state.value.isEnabled)
    }
}
