package com.touktw.devtool.feature.devoptions

import android.content.ContentResolver
import android.os.Build
import android.provider.Settings

private const val WIRELESS_DEBUGGING_KEY = "adb_wifi_enabled"

interface AdbSettingsRepository {
    fun isUsbDebuggingEnabled(): Boolean
    fun setUsbDebuggingEnabled(enabled: Boolean): Boolean
    fun isWirelessDebuggingSupported(): Boolean
    fun isWirelessDebuggingEnabled(): Boolean
    fun setWirelessDebuggingEnabled(enabled: Boolean): Boolean
}

class AndroidAdbSettingsRepository(private val contentResolver: ContentResolver) : AdbSettingsRepository {

    override fun isUsbDebuggingEnabled(): Boolean =
        Settings.Global.getInt(contentResolver, Settings.Global.ADB_ENABLED, 0) == 1

    override fun setUsbDebuggingEnabled(enabled: Boolean): Boolean = runCatching {
        Settings.Global.putInt(contentResolver, Settings.Global.ADB_ENABLED, if (enabled) 1 else 0)
    }.getOrDefault(false)

    override fun isWirelessDebuggingSupported(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R

    override fun isWirelessDebuggingEnabled(): Boolean =
        Settings.Global.getInt(contentResolver, WIRELESS_DEBUGGING_KEY, 0) == 1

    override fun setWirelessDebuggingEnabled(enabled: Boolean): Boolean = runCatching {
        Settings.Global.putInt(contentResolver, WIRELESS_DEBUGGING_KEY, if (enabled) 1 else 0)
    }.getOrDefault(false)
}
