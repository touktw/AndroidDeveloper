package com.touktw.devtool.feature.deviceinfo

import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import com.touktw.devtool.core.util.logOnFailure
import com.touktw.devtool.support.getApplicationInfo
import java.security.MessageDigest

interface InstalledAppsProvider {
    fun listInstalledApps(): List<InstalledAppSummary>
    fun getAppDetail(packageName: String): AppDetail
    fun listInstalledApps(packageNames: Set<String>): List<InstalledAppSummary>
}

class AndroidInstalledAppsProvider(
    private val packageManager: PackageManager,
    private val sdkInt: Int = Build.VERSION.SDK_INT,
) : InstalledAppsProvider {

    @Suppress("DEPRECATION")
    override fun listInstalledApps(): List<InstalledAppSummary> {
        return packageManager.getInstalledApplications(0).map { appInfo ->
            InstalledAppSummary(
                packageName = appInfo.packageName,
                appName = packageManager.getApplicationLabel(appInfo).toString(),
                versionName = runCatching { packageManager.getPackageInfo(appInfo.packageName, 0).versionName }
                    .logOnFailure("Failed to read versionName for ${appInfo.packageName}")
                    .getOrNull(),
                isSystemApp = (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0,
                icon = appInfo.loadIcon(packageManager)
            )
        }
    }

    override fun listInstalledApps(packageNames: Set<String>): List<InstalledAppSummary> {
        return packageNames.mapNotNull(packageManager::getApplicationInfo).map { appInfo ->
            InstalledAppSummary(
                packageName = appInfo.packageName,
                appName = packageManager.getApplicationLabel(appInfo).toString(),
                versionName = runCatching { packageManager.getPackageInfo(appInfo.packageName, 0).versionName }
                    .logOnFailure("Failed to read versionName for ${appInfo.packageName}")
                    .getOrNull(),
                isSystemApp = (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0,
                icon = appInfo.loadIcon(packageManager)
            )
        }
    }

    @Suppress("DEPRECATION")
    override fun getAppDetail(packageName: String): AppDetail {
        val permissionsFlags = PackageManager.GET_PERMISSIONS
        val signatureFlags = if (sdkInt >= Build.VERSION_CODES.P) {
            PackageManager.GET_SIGNING_CERTIFICATES
        } else {
            PackageManager.GET_SIGNATURES
        }
        val packageInfo = packageManager.getPackageInfo(packageName, permissionsFlags or signatureFlags)
        val appInfo = packageInfo.applicationInfo!!

        val signatureBytes = if (sdkInt >= Build.VERSION_CODES.P) {
            packageInfo.signingInfo?.apkContentsSigners?.firstOrNull()?.toByteArray()
        } else {
            packageInfo.signatures?.firstOrNull()?.toByteArray()
        }
        val signatureSha256 = signatureBytes?.let {
            MessageDigest.getInstance("SHA-256").digest(it).joinToString(":") { b -> "%02X".format(b) }
        }

        val versionCode = if (sdkInt >= Build.VERSION_CODES.P) {
            packageInfo.longVersionCode
        } else {
            packageInfo.versionCode.toLong()
        }

        return AppDetail(
            packageName = packageName,
            appName = packageManager.getApplicationLabel(appInfo).toString(),
            versionName = packageInfo.versionName,
            versionCode = versionCode,
            permissions = packageInfo.requestedPermissions?.toList() ?: emptyList(),
            signatureSha256 = signatureSha256,
        )
    }
}
