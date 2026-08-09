package com.touktw.devtool.support

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import com.touktw.devtool.core.util.logOnFailure
import timber.log.Timber

fun Context.launchApp(packageName: String) {
    val packageManager = packageManager
    runCatching {
        packageManager.getLaunchIntentForPackage(packageName)?.let(::startActivity)
    }.logOnFailure("Failed to launch app: $packageName")
}

/** [uri]로 ACTION_VIEW Intent를 실행한다. 매칭되는 앱이 없으면(ActivityNotFoundException 등) false를 반환한다. */
fun Context.launchUri(uri: String): Boolean =
    runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(uri))) }
        .logOnFailure("Failed to launch URI: $uri")
        .isSuccess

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