package com.touktw.devtool.feature.librarysearch

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class GoogleMavenApiTest {

    @Test
    fun `parses top-level group ids from master-index`() {
        val xml = """
            <?xml version='1.0' encoding='UTF-8'?>
            <metadata>
              <androidx.activity/>
              <androidx.compose.ui/>
              <com.google.android.material/>
            </metadata>
        """.trimIndent()

        assertEquals(
            listOf("androidx.activity", "androidx.compose.ui", "com.google.android.material"),
            parseMasterIndex(xml),
        )
    }

    @Test
    fun `returns empty list for a master-index with no groups`() {
        val xml = "<?xml version='1.0' encoding='UTF-8'?><metadata></metadata>"
        assertTrue(parseMasterIndex(xml).isEmpty())
    }

    @Test
    fun `parses artifact ids and comma-separated versions from group-index`() {
        val xml = """
            <?xml version='1.0' encoding='UTF-8'?>
            <androidx.activity>
              <activity versions="1.7.0,1.8.0,1.9.0"/>
              <activity-compose versions="1.7.0,1.8.0,1.9.0"/>
            </androidx.activity>
        """.trimIndent()

        assertEquals(
            mapOf(
                "activity" to listOf("1.7.0", "1.8.0", "1.9.0"),
                "activity-compose" to listOf("1.7.0", "1.8.0", "1.9.0"),
            ),
            parseGroupIndex(xml),
        )
    }

    @Test
    fun `skips artifacts with a missing or blank versions attribute`() {
        val xml = """
            <?xml version='1.0' encoding='UTF-8'?>
            <androidx.activity>
              <activity versions=""/>
              <activity-compose versions="1.9.0"/>
            </androidx.activity>
        """.trimIndent()

        assertEquals(mapOf("activity-compose" to listOf("1.9.0")), parseGroupIndex(xml))
    }

    // XXE 방어 확인. 이 단정은 feature("disallow-doctype-decl")를 지원하는 구현
    // (JVM Xerces = 이 유닛 테스트 환경)에서의 동작이다. 안드로이드 기본 파서는 해당
    // feature를 인식하지 못해 무시되지만(GoogleMavenApi 주석 참고), 실제 응답에는
    // DOCTYPE이 없으므로 정상 경로에는 영향이 없다.
    @Test
    fun `rejects xml containing a doctype declaration`() {
        val xml = """
            <?xml version='1.0' encoding='UTF-8'?>
            <!DOCTYPE metadata [<!ENTITY xxe SYSTEM "file:///etc/passwd">]>
            <metadata>
              <androidx.activity/>
            </metadata>
        """.trimIndent()

        assertTrue(parseMasterIndex(xml).isEmpty())
    }

    @Test
    fun `returns empty map for malformed xml`() {
        assertTrue(parseGroupIndex("not xml at all").isEmpty())
        assertTrue(parseMasterIndex("not xml at all").isEmpty())
    }
}
