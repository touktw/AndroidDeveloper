package com.touktw.devtool.feature.librarysearch

import kotlinx.serialization.json.Json
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class MavenCentralApiTest {

    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun `decodes docs from a solr search response, ignoring extra fields`() {
        val body = """
            {
              "responseHeader": {"status": 0, "QTime": 3},
              "response": {
                "numFound": 1,
                "start": 0,
                "docs": [
                  {
                    "id": "com.squareup.retrofit2:retrofit",
                    "g": "com.squareup.retrofit2",
                    "a": "retrofit",
                    "latestVersion": "2.11.0",
                    "repositoryId": "central",
                    "p": "jar",
                    "timestamp": 1700000000000,
                    "versionCount": 42,
                    "text": ["com.squareup.retrofit2", "retrofit"],
                    "ec": [".jar", "-sources.jar", ".pom"]
                  }
                ]
              }
            }
        """.trimIndent()

        val decoded = json.decodeFromString<SolrResponse>(body)

        assertEquals(
            listOf(SolrDoc(g = "com.squareup.retrofit2", a = "retrofit", latestVersion = "2.11.0")),
            decoded.response.docs,
        )
    }

    @Test
    fun `decodes an empty docs list`() {
        val body = """{"response": {"numFound": 0, "start": 0, "docs": []}}"""

        val decoded = json.decodeFromString<SolrResponse>(body)

        assertEquals(emptyList<SolrDoc>(), decoded.response.docs)
    }

    @Test
    fun `wraps the user query in a solr phrase so field syntax is not interpreted`() {
        assertEquals("\"retrofit\"", quoteSolrQuery("retrofit"))
        // ':'가 필드 지정자로 해석되지 않고 리터럴로 검색된다
        assertEquals("\"a:b\"", quoteSolrQuery("a:b"))
        assertEquals("\"okhttp AND logging\"", quoteSolrQuery("okhttp AND logging"))
    }

    @Test
    fun `escapes quotes and backslashes inside the user query`() {
        assertEquals("\"a\\\"b\"", quoteSolrQuery("a\"b"))
        assertEquals("\"a\\\\b\"", quoteSolrQuery("a\\b"))
    }
}
