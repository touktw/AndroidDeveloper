package com.touktw.devtool.feature.deviceinfo

import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import io.mockk.every
import io.mockk.mockk
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class InstalledAppsProviderTest {

    @Test
    fun `flags system apps based on FLAG_SYSTEM`() {
        val userAppInfo = ApplicationInfo().apply {
            packageName = "com.example.user"
            flags = 0
        }
        val systemAppInfo = ApplicationInfo().apply {
            packageName = "com.example.system"
            flags = ApplicationInfo.FLAG_SYSTEM
        }
        val packageManager = mockk<PackageManager> {
            every { getInstalledApplications(any<Int>()) } returns listOf(userAppInfo, systemAppInfo)
            every { getApplicationLabel(userAppInfo) } returns "User App"
            every { getApplicationLabel(systemAppInfo) } returns "System App"
            every { getPackageInfo("com.example.user", 0) } returns android.content.pm.PackageInfo().apply { versionName = "1.0" }
            every { getPackageInfo("com.example.system", 0) } returns android.content.pm.PackageInfo().apply { versionName = "2.0" }
        }

        val provider = AndroidInstalledAppsProvider(packageManager)
        val apps = provider.listInstalledApps()

        val userApp = apps.first { it.packageName == "com.example.user" }
        val systemApp = apps.first { it.packageName == "com.example.system" }
        assertEquals("User App", userApp.appName)
        assertFalse(userApp.isSystemApp)
        assertEquals("1.0", userApp.versionName)
        assertTrue(systemApp.isSystemApp)
    }
}
