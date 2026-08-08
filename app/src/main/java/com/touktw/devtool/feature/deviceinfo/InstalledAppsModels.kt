package com.touktw.devtool.feature.deviceinfo

import android.graphics.drawable.Drawable

data class InstalledAppSummary(
    val packageName: String,
    val appName: String,
    val versionName: String?,
    val isSystemApp: Boolean,
    val icon: Drawable?,
)

data class AppDetail(
    val packageName: String,
    val appName: String,
    val versionName: String?,
    val versionCode: Long,
    val permissions: List<String>,
    val signatureSha256: String?,
)
