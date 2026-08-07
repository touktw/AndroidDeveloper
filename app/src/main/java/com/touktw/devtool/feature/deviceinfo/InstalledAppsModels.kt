package com.touktw.devtool.feature.deviceinfo

data class InstalledAppSummary(
    val packageName: String,
    val appName: String,
    val versionName: String?,
    val isSystemApp: Boolean,
)

data class AppDetail(
    val packageName: String,
    val appName: String,
    val versionName: String?,
    val versionCode: Long,
    val permissions: List<String>,
    val signatureSha256: String?,
)
