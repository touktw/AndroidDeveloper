package com.touktw.devtool.feature.devoptions

import android.content.Context
import android.content.pm.PackageManager

object SecureSettingsPermission {
    private const val PERMISSION = "android.permission.WRITE_SECURE_SETTINGS"

    fun isGranted(context: Context): Boolean =
        context.checkSelfPermission(PERMISSION) == PackageManager.PERMISSION_GRANTED

    fun grantCommand(context: Context): String =
        "adb shell pm grant ${context.packageName} $PERMISSION"
}
