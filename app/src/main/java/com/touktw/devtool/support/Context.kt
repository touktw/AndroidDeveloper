package com.touktw.devtool.support

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import com.touktw.devtool.core.util.logOnFailure
import timber.log.Timber

fun Context.launchApp(packageName: String) {
    val packageManager = packageManager
    runCatching {
        packageManager.getLaunchIntentForPackage(packageName)?.let(::startActivity)
    }.logOnFailure("Failed to launch app: $packageName")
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

    } catch (e: Exception) {
        Timber.e(e, "Failed to get ApplicationInfo: $packageName")
        null
    }
}