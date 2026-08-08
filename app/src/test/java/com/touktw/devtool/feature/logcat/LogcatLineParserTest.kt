package com.touktw.devtool.feature.logcat

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class LogcatLineParserTest {

    @Test
    fun `parses a standard threadtime line`() {
        val raw = "08-08 15:30:12.345  1234  5678 I ActivityManager: Displayed com.example.app/.MainActivity"

        val line = parseLogcatLine(raw)

        assertEquals(
            LogLine(
                timestamp = "08-08 15:30:12.345",
                pid = 1234,
                tid = 5678,
                level = LogLevel.INFO,
                tag = "ActivityManager",
                message = "Displayed com.example.app/.MainActivity",
            ),
            line,
        )
    }

    @Test
    fun `preserves colons inside the message`() {
        val raw = "08-08 15:30:12.345  1234  5678 D MyTag: key: value: more"

        val line = parseLogcatLine(raw)

        assertEquals("key: value: more", line?.message)
    }

    @Test
    fun `maps every threadtime level character to the matching LogLevel`() {
        val cases = mapOf(
            "V" to LogLevel.VERBOSE,
            "D" to LogLevel.DEBUG,
            "I" to LogLevel.INFO,
            "W" to LogLevel.WARN,
            "E" to LogLevel.ERROR,
            "F" to LogLevel.FATAL,
        )

        cases.forEach { (char, expected) ->
            val raw = "08-08 15:30:12.345  1234  5678 $char Tag: message"
            assertEquals(expected, parseLogcatLine(raw)?.level, "level char $char")
        }
    }

    @Test
    fun `returns null for lines that do not match the threadtime format`() {
        assertNull(parseLogcatLine("--------- beginning of main"))
        assertNull(parseLogcatLine(""))
        assertNull(parseLogcatLine("not a logcat line at all"))
    }
}
