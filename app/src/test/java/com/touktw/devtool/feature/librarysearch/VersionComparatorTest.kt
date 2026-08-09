package com.touktw.devtool.feature.librarysearch

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows

class VersionComparatorTest {

    @Test
    fun `compares numeric segments by value, not lexically`() {
        assertTrue(VersionComparator.compare("1.2.3", "1.10.0") < 0)
        assertTrue(VersionComparator.compare("1.10.0", "1.2.3") > 0)
    }

    @Test
    fun `a release version ranks above its pre-release`() {
        assertTrue(VersionComparator.compare("1.0.0-alpha01", "1.0.0") < 0)
        assertTrue(VersionComparator.compare("1.0.0", "1.0.0-alpha01") > 0)
    }

    @Test
    fun `pre-release suffixes compare lexically when core versions match`() {
        assertTrue(VersionComparator.compare("1.0.0-alpha01", "1.0.0-beta01") < 0)
    }

    @Test
    fun `equal versions compare to zero`() {
        assertEquals(0, VersionComparator.compare("1.2.3", "1.2.3"))
    }

    @Test
    fun `latestOf returns the highest version in the list`() {
        assertEquals("1.2.0", latestOf(listOf("1.0.0", "1.2.0", "1.1.0")))
        assertEquals("2.11.0", latestOf(listOf("2.9.0", "2.10.0", "2.11.0", "2.2.0")))
    }

    @Test
    fun `latestOf rejects an empty list with an explanatory message`() {
        val error = assertThrows<IllegalArgumentException> { latestOf(emptyList()) }
        assertEquals("latestOf에 빈 버전 목록이 전달됨", error.message)
    }
}
