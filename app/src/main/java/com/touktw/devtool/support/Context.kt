package com.touktw.devtool.support

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import com.touktw.devtool.core.util.logOnFailure
import timber.log.Timber

/**
 * Puts [text] on the system clipboard under [label].
 *
 * [label] is the user-visible description Android shows for the clip (e.g. in the paste
 * preview on Android 13+), not the copied content itself.
 */
fun Context.copyToClipboard(label: String, text: String) {
    val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    clipboard.setPrimaryClip(ClipData.newPlainText(label, text))
}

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