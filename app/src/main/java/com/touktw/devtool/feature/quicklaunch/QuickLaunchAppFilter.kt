package com.touktw.devtool.feature.quicklaunch

import android.content.pm.PackageManager

interface QuickLaunchAppFilter {
    fun isLaunchable(packageName: String): Boolean
}

class AndroidQuickLaunchAppFilter(private val packageManager: PackageManager) : QuickLaunchAppFilter {
    override fun isLaunchable(packageName: String): Boolean =
        packageManager.getLaunchIntentForPackage(packageName) != null
}
