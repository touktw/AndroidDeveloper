package com.touktw.devtool.feature.devoptions

import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class UsbDebuggingViewModelTest {

    @Test
    fun `reflects disabled toggle and no permission when permission is not granted`() {
        val repository = mockk<AdbSettingsRepository>(relaxed = true)

        val viewModel = UsbDebuggingViewModel(repository, hasPermission = { false })

        assertFalse(viewModel.state.value.hasPermission)
        assertFalse(viewModel.state.value.isEnabled)
    }

    @Test
    fun `loads current enabled state when permission is granted`() {
        val repository = mockk<AdbSettingsRepository> {
            every { isUsbDebuggingEnabled() } returns true
        }

        val viewModel = UsbDebuggingViewModel(repository, hasPermission = { true })

        assertTrue(viewModel.state.value.hasPermission)
        assertTrue(viewModel.state.value.isEnabled)
    }

    @Test
    fun `toggle is a no-op without permission`() {
        val repository = mockk<AdbSettingsRepository>(relaxed = true)
        val viewModel = UsbDebuggingViewModel(repository, hasPermission = { false })

        viewModel.toggle(true)

        verify(exactly = 0) { repository.setUsbDebuggingEnabled(any()) }
    }

    @Test
    fun `toggle writes through repository and updates state when permission is granted`() {
        val repository = mockk<AdbSettingsRepository> {
            every { isUsbDebuggingEnabled() } returns false
            every { setUsbDebuggingEnabled(true) } returns true
        }
        val viewModel = UsbDebuggingViewModel(repository, hasPermission = { true })

        viewModel.toggle(true)

        assertTrue(viewModel.state.value.isEnabled)
        verify { repository.setUsbDebuggingEnabled(true) }
    }
}
