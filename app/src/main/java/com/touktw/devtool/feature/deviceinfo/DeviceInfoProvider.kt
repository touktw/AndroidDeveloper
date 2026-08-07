package com.touktw.devtool.feature.deviceinfo

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import android.os.StatFs
import android.view.WindowManager

interface DeviceInfoProvider {
    fun getDeviceSpec(): DeviceSpec
    fun getScreenInfo(): ScreenInfo
}

class AndroidDeviceInfoProvider(private val context: Context) : DeviceInfoProvider {

    override fun getDeviceSpec(): DeviceSpec {
        val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val memoryInfo = ActivityManager.MemoryInfo().also { activityManager.getMemoryInfo(it) }
        val dataStat = StatFs(context.filesDir.path)

        return DeviceSpec(
            model = Build.MODEL,
            manufacturer = Build.MANUFACTURER,
            osVersion = Build.VERSION.RELEASE,
            apiLevel = Build.VERSION.SDK_INT,
            cpuAbi = Build.SUPPORTED_ABIS.firstOrNull() ?: "unknown",
            totalRamBytes = memoryInfo.totalMem,
            availableRamBytes = memoryInfo.availMem,
            totalStorageBytes = dataStat.totalBytes,
            availableStorageBytes = dataStat.availableBytes,
        )
    }

    override fun getScreenInfo(): ScreenInfo {
        val metrics = context.resources.displayMetrics
        val refreshRate = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            context.display.refreshRate
        } else {
            val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
            windowManager.defaultDisplay.refreshRate
        }

        return ScreenInfo(
            widthPx = metrics.widthPixels,
            heightPx = metrics.heightPixels,
            densityDpi = metrics.densityDpi,
            density = metrics.density,
            refreshRateHz = refreshRate,
        )
    }
}
