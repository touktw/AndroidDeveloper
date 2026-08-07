package com.touktw.devtool.feature.devoptions

import android.content.ContentResolver
import android.os.Build
import android.provider.Settings
import android.util.Log

private const val WIRELESS_DEBUGGING_KEY = "adb_wifi_enabled"
private const val TAG = "DevOptionsDebug"

interface AdbSettingsRepository {
    fun isUsbDebuggingEnabled(): Boolean
    fun setUsbDebuggingEnabled(enabled: Boolean): Boolean
    fun isWirelessDebuggingSupported(): Boolean
    fun isWirelessDebuggingEnabled(): Boolean
    fun setWirelessDebuggingEnabled(enabled: Boolean): Boolean
}

class AndroidAdbSettingsRepository(private val contentResolver: ContentResolver) : AdbSettingsRepository {

    override fun isUsbDebuggingEnabled(): Boolean {
        val raw = Settings.Global.getInt(contentResolver, Settings.Global.ADB_ENABLED, 0)
        Log.d(TAG, "isUsbDebuggingEnabled(): Settings.Global.getInt(ADB_ENABLED) = $raw")
        return raw == 1
    }

    override fun setUsbDebuggingEnabled(enabled: Boolean): Boolean {
        val result = runCatching {
            Settings.Global.putInt(contentResolver, Settings.Global.ADB_ENABLED, if (enabled) 1 else 0)
        }
        Log.d(TAG, "setUsbDebuggingEnabled($enabled): putInt result=${result.getOrNull()} exception=${result.exceptionOrNull()}")
        return result.getOrDefault(false)
    }

    override fun isWirelessDebuggingSupported(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R

    override fun isWirelessDebuggingEnabled(): Boolean {
        val raw = Settings.Global.getInt(contentResolver, WIRELESS_DEBUGGING_KEY, 0)
        Log.d(TAG, "isWirelessDebuggingEnabled(): Settings.Global.getInt($WIRELESS_DEBUGGING_KEY) = $raw")
        return raw == 1
    }

    override fun setWirelessDebuggingEnabled(enabled: Boolean): Boolean {
        val result = runCatching {
            Settings.Global.putInt(contentResolver, WIRELESS_DEBUGGING_KEY, if (enabled) 1 else 0)
        }
        Log.d(TAG, "setWirelessDebuggingEnabled($enabled): putInt result=${result.getOrNull()} exception=${result.exceptionOrNull()}")
        return result.getOrDefault(false)
    }
}
