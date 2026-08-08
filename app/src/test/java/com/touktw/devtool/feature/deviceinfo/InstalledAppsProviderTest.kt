package com.touktw.devtool.feature.deviceinfo

import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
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

    // Regression coverage for the versionCode crash on API 26/27 (#7): pre-P devices
    // don't have PackageInfo.getLongVersionCode(), so getAppDetail() must branch on
    // SDK level and never call it below API P. sdkInt is an injected constructor
    // param specifically so these branches are exercisable without Robolectric.
    @Test
    fun `getAppDetail on API 28+ reads longVersionCode and requests signing certificates`() {
        val appInfo = ApplicationInfo().apply { packageName = "com.example.app" }
        val packageInfo = PackageInfo().apply {
            applicationInfo = appInfo
            versionName = "1.0"
            versionCode = 99 // must be ignored on this branch - longVersionCode is authoritative
            requestedPermissions = arrayOf("android.permission.CAMERA")
        }
        val expectedFlags = PackageManager.GET_PERMISSIONS or PackageManager.GET_SIGNING_CERTIFICATES
        val packageManager = mockk<PackageManager> {
            every { getPackageInfo("com.example.app", expectedFlags) } returns packageInfo
            every { getApplicationLabel(appInfo) } returns "App"
        }

        val provider = AndroidInstalledAppsProvider(packageManager, sdkInt = Build.VERSION_CODES.P)
        val detail = provider.getAppDetail("com.example.app")

        // longVersionCode is a stubbed framework getter in JVM unit tests and
        // always returns its default (0L); asserting 0L here proves the P branch
        // called it instead of falling through to versionCode.toLong() (which
        // would have returned 99L).
        assertEquals(0L, detail.versionCode)
        assertEquals(listOf("android.permission.CAMERA"), detail.permissions)
    }

    @Test
    fun `getAppDetail below API 28 reads versionCode and requests legacy signatures`() {
        val appInfo = ApplicationInfo().apply { packageName = "com.example.legacy" }
        val packageInfo = PackageInfo().apply {
            applicationInfo = appInfo
            versionName = "1.0"
            versionCode = 7
        }
        val expectedFlags = PackageManager.GET_PERMISSIONS or PackageManager.GET_SIGNATURES
        val packageManager = mockk<PackageManager> {
            every { getPackageInfo("com.example.legacy", expectedFlags) } returns packageInfo
            every { getApplicationLabel(appInfo) } returns "Legacy App"
        }

        val provider = AndroidInstalledAppsProvider(packageManager, sdkInt = Build.VERSION_CODES.P - 1)
        val detail = provider.getAppDetail("com.example.legacy")

        assertEquals(7L, detail.versionCode)
    }
}
