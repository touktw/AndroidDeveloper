package com.touktw.devtool.feature.deviceinfo

import android.app.ActivityManager
import android.content.Context
import android.hardware.display.DisplayManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.os.StatFs
import android.view.Display
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.SocketException

interface DeviceInfoProvider {
    fun getDeviceSpec(): DeviceSpec
    fun getScreenInfo(): ScreenInfo
    fun getNetworkInfo(): NetworkInfo
}

class AndroidDeviceInfoProvider(
    private val context: Context,
    private val connectivityManager: ConnectivityManager
) : DeviceInfoProvider {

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
        // Context#display (and WindowManager#defaultDisplay) require a UI-associated
        // context (Activity, or one created via createWindowContext/createDisplayContext)
        // and throw UnsupportedOperationException otherwise. This provider is a Koin
        // singleton constructed with the Application context, which is never
        // UI-associated, so DisplayManager — which works with any Context — is required.
        val displayManager = context.getSystemService(Context.DISPLAY_SERVICE) as DisplayManager
        val refreshRate = displayManager.getDisplay(Display.DEFAULT_DISPLAY)?.refreshRate ?: 0f

        return ScreenInfo(
            widthPx = metrics.widthPixels,
            heightPx = metrics.heightPixels,
            densityDpi = metrics.densityDpi,
            density = metrics.density,
            refreshRateHz = refreshRate,
        )
    }

    override fun getNetworkInfo(): NetworkInfo {
        val network = connectivityManager.activeNetwork
            ?: return NetworkInfo(isConnected = false, transport = NetworkTransport.NONE, ip = null)
        val capabilities = connectivityManager.getNetworkCapabilities(network)
            ?: return NetworkInfo(isConnected = false, transport = NetworkTransport.NONE, ip = null)

        val transport = when {
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> NetworkTransport.WIFI
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> NetworkTransport.CELLULAR
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> NetworkTransport.ETHERNET
            else -> NetworkTransport.OTHER
        }

        return NetworkInfo(
            isConnected = true,
            transport = transport,
            ip = findDeviceIpAddress()
        )
    }

    private fun findDeviceIpAddress(): String? = try {
        NetworkInterface.getNetworkInterfaces().asSequence()
            .flatMap { it.inetAddresses.asSequence() }
            .firstOrNull { !it.isLoopbackAddress && it is Inet4Address }
            ?.hostAddress
    } catch (e: SocketException) {
        null
    }
}
