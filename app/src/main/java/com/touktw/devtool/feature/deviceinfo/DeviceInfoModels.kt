package com.touktw.devtool.feature.deviceinfo

data class DeviceSpec(
    val model: String,
    val manufacturer: String,
    val osVersion: String,
    val apiLevel: Int,
    val cpuAbi: String,
    val totalRamBytes: Long,
    val availableRamBytes: Long,
    val totalStorageBytes: Long,
    val availableStorageBytes: Long,
)

data class ScreenInfo(
    val widthPx: Int,
    val heightPx: Int,
    val densityDpi: Int,
    val density: Float,
    val refreshRateHz: Float,
)

enum class NetworkTransport { WIFI, CELLULAR, ETHERNET, OTHER, NONE }

data class NetworkInfo(
    val isConnected: Boolean = false,
    val transport: NetworkTransport = NetworkTransport.NONE,
    val ip: String? = null,
)