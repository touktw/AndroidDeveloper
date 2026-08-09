package com.touktw.devtool.feature.logcat

import android.content.Context
import android.content.pm.PackageManager

object LogcatPermission {
    private const val PERMISSION = "android.permission.READ_LOGS"

    fun isGranted(context: Context): Boolean =
        context.checkSelfPermission(PERMISSION) == PackageManager.PERMISSION_GRANTED

    fun grantCommand(context: Context): String =
        "adb shell pm grant ${context.packageName} $PERMISSION"
}
