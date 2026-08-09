package com.touktw.devtool.feature.devoptions

import android.content.ContentResolver
import android.provider.Settings

private const val WIRELESS_DEBUGGING_KEY = "adb_wifi_enabled"

data class DevOptions(
    val usbDebugging: Boolean = false,
    val wirelessDebugging: Boolean = false,
    val stayOnWhileCharging: Boolean = false,
)

val ContentResolver.usbDebuggingEnabled: Boolean
    get() = Settings.Global.getInt(this, Settings.Global.ADB_ENABLED, 0) == 1

val ContentResolver.wirelessDebuggingEnabled: Boolean
    get() = Settings.Global.getInt(this, WIRELESS_DEBUGGING_KEY, 0) == 1

val ContentResolver.stayOnWhileCharging: Boolean
    get() = Settings.Global.getInt(this, Settings.Global.STAY_ON_WHILE_PLUGGED_IN, 0) == 1