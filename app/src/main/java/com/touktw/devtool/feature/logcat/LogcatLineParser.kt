package com.touktw.devtool.feature.logcat

// logcat -v threadtime 포맷: "MM-DD HH:MM:SS.mmm  PID  TID LEVEL TAG: message"
// 예: "08-08 15:30:12.345  1234  5678 I ActivityManager: Displayed com.example/.MainActivity"
private val THREADTIME_REGEX = Regex(
    """^(\d{2}-\d{2}\s+\d{2}:\d{2}:\d{2}\.\d{3})\s+(\d+)\s+(\d+)\s+([VDIWEF])\s+([^:]*):\s?(.*)$"""
)

fun parseLogcatLine(raw: String): LogLine? {
    val match = THREADTIME_REGEX.matchEntire(raw) ?: return null
    val (timestamp, pidStr, tidStr, levelChar, tag, message) = match.destructured

    val level = when (levelChar) {
        "V" -> LogLevel.VERBOSE
        "D" -> LogLevel.DEBUG
        "I" -> LogLevel.INFO
        "W" -> LogLevel.WARN
        "E" -> LogLevel.ERROR
        "F" -> LogLevel.FATAL
        else -> return null
    }
    val pid = pidStr.toIntOrNull() ?: return null
    val tid = tidStr.toIntOrNull() ?: return null

    return LogLine(
        timestamp = timestamp,
        pid = pid,
        tid = tid,
        level = level,
        tag = tag.trim(),
        message = message,
    )
}
