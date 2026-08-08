package com.touktw.devtool.support

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build

fun Context.launchApp(packageName: String) {
    val packageManager = packageManager
    runCatching {
        packageManager.getLaunchIntentForPackage(packageName)?.let(::startActivity)
    }
}

fun PackageManager.getApplicationInfo(packageName: String): ApplicationInfo? {
    return try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            getApplicationInfo(
                packageName,
                PackageManager.ApplicationInfoFlags.of(0)
            )
        } else {
            getApplicationInfo(packageName, 0)
        }

    } catch (_: Exception) {
        null
    }
}