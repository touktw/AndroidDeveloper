package com.touktw.devtool.feature.devoptions

import android.content.ContentResolver
import android.os.Build
import android.provider.Settings
import com.touktw.devtool.core.util.logOnFailure

private const val WIRELESS_DEBUGGING_KEY = "adb_wifi_enabled"

interface AdbSettingsRepository {
    fun setUsbDebuggingEnabled(enabled: Boolean): Boolean
    fun isWirelessDebuggingSupported(): Boolean
    fun setWirelessDebuggingEnabled(enabled: Boolean): Boolean
    fun setStayOnWhileCharging(enabled: Boolean): Boolean
    fun getDevOptions(): DevOptions
}

class AndroidAdbSettingsRepository(private val contentResolver: ContentResolver) :
    AdbSettingsRepository {
    override fun setUsbDebuggingEnabled(enabled: Boolean): Boolean {
        val result = runCatching {
            Settings.Global.putInt(
                contentResolver,
                Settings.Global.ADB_ENABLED,
                if (enabled) 1 else 0
            )
        }.logOnFailure("Failed to set USB debugging enabled=$enabled")
        return result.getOrDefault(false)
    }

    override fun isWirelessDebuggingSupported(): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.R

    override fun setWirelessDebuggingEnabled(enabled: Boolean): Boolean {
        val result = runCatching {
            Settings.Global.putInt(contentResolver, WIRELESS_DEBUGGING_KEY, if (enabled) 1 else 0)
        }.logOnFailure("Failed to set wireless debugging enabled=$enabled")
        return result.getOrDefault(false)
    }

    override fun setStayOnWhileCharging(enabled: Boolean): Boolean {
        val result = runCatching {
            Settings.Global.putInt(
                contentResolver,
                Settings.Global.STAY_ON_WHILE_PLUGGED_IN,
                if (enabled) 1 else 0
            )
        }.logOnFailure("Failed to set stay on while plugged in enabled:$enabled")
        return result.getOrDefault(false)
    }

    override fun getDevOptions(): DevOptions {
        return DevOptions(
            usbDebugging = contentResolver.usbDebuggingEnabled,
            wirelessDebugging = contentResolver.wirelessDebuggingEnabled,
            stayOnWhileCharging = contentResolver.stayOnWhileCharging,
        )
    }
}
