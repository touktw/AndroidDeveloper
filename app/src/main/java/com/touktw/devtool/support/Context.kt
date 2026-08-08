package com.touktw.devtool.support

import android.content.Context

fun Context.launchApp(packageName: String) {
    val packageManager = packageManager
    runCatching {
        packageManager.getLaunchIntentForPackage(packageName)?.let(::startActivity)
    }
}