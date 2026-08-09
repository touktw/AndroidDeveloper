package com.touktw.devtool.feature.devoptions

import android.content.ContentResolver
import android.provider.Settings
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkStatic
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

class AdbSettingsRepositoryTest {

    private val contentResolver = mockk<ContentResolver>()

    @BeforeEach
    fun setUp() {
        mockkStatic(Settings.Global::class)
    }

    @AfterEach
    fun tearDown() {
        unmockkStatic(Settings.Global::class)
    }

    @Test
    fun `reports usb debugging enabled when ADB_ENABLED is 1`() {
        every { Settings.Global.getInt(contentResolver, Settings.Global.ADB_ENABLED, 0) } returns 1
        every { Settings.Global.getInt(contentResolver, "adb_wifi_enabled", 0) } returns 0
        every { Settings.Global.getInt(contentResolver, Settings.Global.STAY_ON_WHILE_PLUGGED_IN, 0) } returns 0

        assertTrue(AndroidAdbSettingsRepository(contentResolver).getDevOptions().usbDebugging)
    }

    @Test
    fun `setUsbDebuggingEnabled writes through Settings Global`() {
        every { Settings.Global.putInt(contentResolver, Settings.Global.ADB_ENABLED, 1) } returns true

        assertTrue(AndroidAdbSettingsRepository(contentResolver).setUsbDebuggingEnabled(true))
    }

    @Test
    fun `setUsbDebuggingEnabled returns false when the write throws`() {
        every { Settings.Global.putInt(contentResolver, Settings.Global.ADB_ENABLED, 1) } throws SecurityException()

        assertTrue(!AndroidAdbSettingsRepository(contentResolver).setUsbDebuggingEnabled(true))
    }
}
