package com.touktw.devtool.feature.network

enum class NetworkTransport { WIFI, CELLULAR, ETHERNET, OTHER, NONE }

data class NetworkStatusInfo(
    val isConnected: Boolean,
    val transport: NetworkTransport,
    val ipAddress: String?,
)
