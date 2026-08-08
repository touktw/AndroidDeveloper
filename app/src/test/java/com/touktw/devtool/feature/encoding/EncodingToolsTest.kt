package com.touktw.devtool.feature.encoding

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.ZoneOffset

class EncodingToolsTest {

    @Test
    fun `base64 encode then decode round-trips`() {
        val encoded = EncodingTools.base64Encode("hello world")
        assertEquals("aGVsbG8gd29ybGQ=", encoded)
        assertEquals("hello world", EncodingTools.base64Decode(encoded).getOrThrow())
    }

    @Test
    fun `base64 decode invalid input fails`() {
        assertTrue(EncodingTools.base64Decode("not valid base64!!").isFailure)
    }

    @Test
    fun `url encode then decode round-trips`() {
        val encoded = EncodingTools.urlEncode("a b&c=d")
        assertEquals("a+b%26c%3Dd", encoded)
        assertEquals("a b&c=d", EncodingTools.urlDecode(encoded).getOrThrow())
    }

    @Test
    fun `hex encode then decode round-trips`() {
        val encoded = EncodingTools.hexEncode("AB")
        assertEquals("4142", encoded)
        assertEquals("AB", EncodingTools.hexDecode(encoded).getOrThrow())
    }

    @Test
    fun `hex decode odd length fails`() {
        assertTrue(EncodingTools.hexDecode("abc").isFailure)
    }

    @Test
    fun `hex decode rejects non-hex characters instead of silently corrupting output`() {
        // Character.digit() returns -1 for invalid characters rather than throwing;
        // hexDecode must check for that instead of feeding -1 into the byte math.
        assertTrue(EncodingTools.hexDecode("zz").isFailure)
    }

    @Test
    fun `hex decode error message reports the actual invalid character position`() {
        // Regression test: the position must point at whichever nibble is actually
        // invalid, not always the high nibble of the pair.
        val highNibbleInvalid = EncodingTools.hexDecode("z0").exceptionOrNull()
        assertEquals("Invalid hex character at position 0", highNibbleInvalid?.message)

        val lowNibbleInvalid = EncodingTools.hexDecode("Az").exceptionOrNull()
        assertEquals("Invalid hex character at position 1", lowNibbleInvalid?.message)
    }

    @Test
    fun `json pretty print formats compact object`() {
        val result = EncodingTools.jsonPrettyPrint("""{"a":1,"b":[1,2]}""").getOrThrow()
        assertTrue(result.contains("\n"))
        assertEquals(
            EncodingTools.jsonMinify(result).getOrThrow(),
            EncodingTools.jsonMinify("""{"a":1,"b":[1,2]}""").getOrThrow()
        )
    }

    @Test
    fun `json pretty print rejects invalid json`() {
        assertTrue(EncodingTools.jsonPrettyPrint("not json").isFailure)
    }

    @Test
    fun `epoch seconds to iso and back round-trips`() {
        val iso = EncodingTools.epochSecondsToIso(0L, ZoneOffset.UTC)
        assertEquals("1970-01-01T00:00:00", iso)
        assertEquals(0L, EncodingTools.isoToEpochSeconds(iso, ZoneOffset.UTC).getOrThrow())
    }

    @Test
    fun `generateUuid produces unique valid uuids`() {
        val first = EncodingTools.generateUuid()
        val second = EncodingTools.generateUuid()
        assertTrue(first != second)
        assertTrue(Regex("[0-9a-f-]{36}").matches(first))
    }
}
