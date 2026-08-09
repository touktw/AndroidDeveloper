package com.touktw.devtool.support

import android.app.StatusBarManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.drawable.Icon
import android.net.Uri
import android.os.Build
import androidx.annotation.RequiresApi
import com.touktw.devtool.core.util.logOnFailure
import com.touktw.devtool.feature.devoptions.tile.AdbTileSpec
import com.touktw.devtool.feature.devoptions.tile.BaseAdbTileService
import timber.log.Timber
import java.util.concurrent.Executors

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

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
fun <T : BaseAdbTileService> Context.requestAddTile(
    service: Class<T>,
    spec: AdbTileSpec,
) {
    val statusBarManager = getSystemService(StatusBarManager::class.java)
    statusBarManager.requestAddTileService(
        ComponentName(this, service),
        spec.label,
        Icon.createWithResource(this, spec.icon),
        Executors.newSingleThreadExecutor(),
    ) { result ->
        Timber.d("result:$result")
    }
}