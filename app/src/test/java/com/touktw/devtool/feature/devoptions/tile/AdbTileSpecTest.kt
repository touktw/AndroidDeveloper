package com.touktw.devtool.feature.devoptions.tile

import com.touktw.devtool.feature.devoptions.AdbSettingsRepository
import com.touktw.devtool.feature.devoptions.DevOptions
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class AdbTileSpecTest {

    @Test
    fun `UsbDebuggingTileSpec isActive delegates to isUsbDebuggingEnabled`() {
        val repository = mockk<AdbSettingsRepository> {
            every { getDevOptions() } returns DevOptions(usbDebugging = true)
        }

        assertTrue(UsbDebuggingTileSpec.isActive(repository))
    }

    @Test
    fun `UsbDebuggingTileSpec setActive writes through setUsbDebuggingEnabled`() {
        val repository = mockk<AdbSettingsRepository>(relaxed = true)

        UsbDebuggingTileSpec.setActive(repository, true)

        verify { repository.setUsbDebuggingEnabled(true) }
    }

    @Test
    fun `UsbDebuggingTileSpec is always available`() {
        val repository = mockk<AdbSettingsRepository>(relaxed = true)

        assertTrue(UsbDebuggingTileSpec.isAvailable(repository))
    }

    @Test
    fun `WirelessDebuggingTileSpec isActive delegates to isWirelessDebuggingEnabled`() {
        val repository = mockk<AdbSettingsRepository> {
            every { getDevOptions() } returns DevOptions(wirelessDebugging = true)
        }

        assertTrue(WirelessDebuggingTileSpec.isActive(repository))
    }

    @Test
    fun `WirelessDebuggingTileSpec setActive writes through setWirelessDebuggingEnabled`() {
        val repository = mockk<AdbSettingsRepository>(relaxed = true)

        WirelessDebuggingTileSpec.setActive(repository, false)

        verify { repository.setWirelessDebuggingEnabled(false) }
    }

    @Test
    fun `WirelessDebuggingTileSpec isAvailable delegates to isWirelessDebuggingSupported`() {
        val repository = mockk<AdbSettingsRepository> {
            every { isWirelessDebuggingSupported() } returns false
        }

        assertFalse(WirelessDebuggingTileSpec.isAvailable(repository))
    }

    @Test
    fun `AllDebuggingTileSpec isActive is true only when both usb and wireless are enabled`() {
        val bothOn = mockk<AdbSettingsRepository> {
            every { getDevOptions() } returns DevOptions(usbDebugging = true, wirelessDebugging = true)
        }
        assertTrue(AllDebuggingTileSpec.isActive(bothOn))

        val usbOnly = mockk<AdbSettingsRepository> {
            every { getDevOptions() } returns DevOptions(usbDebugging = true, wirelessDebugging = false)
        }
        assertFalse(AllDebuggingTileSpec.isActive(usbOnly))

        val neitherOn = mockk<AdbSettingsRepository> {
            every { getDevOptions() } returns DevOptions(usbDebugging = false, wirelessDebugging = false)
        }
        assertFalse(AllDebuggingTileSpec.isActive(neitherOn))
    }

    @Test
    fun `AllDebuggingTileSpec setActive true turns both usb and wireless on`() {
        val repository = mockk<AdbSettingsRepository>(relaxed = true)

        AllDebuggingTileSpec.setActive(repository, true)

        verify { repository.setUsbDebuggingEnabled(true) }
        verify { repository.setWirelessDebuggingEnabled(true) }
    }

    @Test
    fun `AllDebuggingTileSpec setActive false turns both usb and wireless off`() {
        val repository = mockk<AdbSettingsRepository>(relaxed = true)

        AllDebuggingTileSpec.setActive(repository, false)

        verify { repository.setUsbDebuggingEnabled(false) }
        verify { repository.setWirelessDebuggingEnabled(false) }
    }

    @Test
    fun `AllDebuggingTileSpec isAvailable delegates to isWirelessDebuggingSupported`() {
        val repository = mockk<AdbSettingsRepository> {
            every { isWirelessDebuggingSupported() } returns true
        }

        assertTrue(AllDebuggingTileSpec.isAvailable(repository))
    }
}
