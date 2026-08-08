package com.touktw.devtool.feature.logcat

enum class LogLevel { VERBOSE, DEBUG, INFO, WARN, ERROR, FATAL }

data class LogLine(
    val timestamp: String,
    val pid: Int,
    val tid: Int,
    val level: LogLevel,
    val tag: String,
    val message: String,
    val packageName: String? = null,
)
