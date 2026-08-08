package com.touktw.devtool.feature.encoding

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import java.net.URLDecoder
import java.net.URLEncoder
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Base64
import java.util.UUID

@OptIn(ExperimentalSerializationApi::class)
object EncodingTools {

    private val prettyJson = Json { prettyPrint = true; prettyPrintIndent = "  " }
    private val compactJson = Json { prettyPrint = false }

    fun base64Encode(input: String): String =
        Base64.getEncoder().encodeToString(input.toByteArray(Charsets.UTF_8))

    fun base64Decode(input: String): Result<String> = runCatching {
        String(Base64.getDecoder().decode(input), Charsets.UTF_8)
    }

    fun urlEncode(input: String): String = URLEncoder.encode(input, "UTF-8")

    fun urlDecode(input: String): Result<String> = runCatching {
        URLDecoder.decode(input, "UTF-8")
    }

    fun hexEncode(input: String): String =
        input.toByteArray(Charsets.UTF_8).joinToString("") { "%02x".format(it) }

    fun hexDecode(input: String): Result<String> = runCatching {
        require(input.length % 2 == 0) { "Hex string must have an even length" }
        val bytes = ByteArray(input.length / 2) { i ->
            val hi = Character.digit(input[i * 2], 16)
            val lo = Character.digit(input[i * 2 + 1], 16)
            // Character.digit returns -1 for non-hex characters instead of throwing.
            require(hi != -1 && lo != -1) { "Invalid hex character at position ${if (hi == -1) i * 2 else i * 2 + 1}" }
            ((hi shl 4) + lo).toByte()
        }
        String(bytes, Charsets.UTF_8)
    }

    fun jsonPrettyPrint(input: String): Result<String> = runCatching {
        prettyJson.encodeToString(JsonElement.serializer(), Json.parseToJsonElement(input.trim()))
    }

    fun jsonMinify(input: String): Result<String> = runCatching {
        compactJson.encodeToString(JsonElement.serializer(), Json.parseToJsonElement(input.trim()))
    }

    fun epochSecondsToIso(epochSeconds: Long, zoneId: ZoneId = ZoneId.systemDefault()): String =
        Instant.ofEpochSecond(epochSeconds).atZone(zoneId).format(DateTimeFormatter.ISO_LOCAL_DATE_TIME)

    fun isoToEpochSeconds(isoDateTime: String, zoneId: ZoneId = ZoneId.systemDefault()): Result<Long> = runCatching {
        LocalDateTime.parse(isoDateTime).atZone(zoneId).toEpochSecond()
    }

    fun generateUuid(): String = UUID.randomUUID().toString()
}
