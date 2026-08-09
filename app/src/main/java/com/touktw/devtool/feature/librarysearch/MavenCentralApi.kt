package com.touktw.devtool.feature.librarysearch

import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import kotlinx.serialization.Serializable

private const val MAVEN_CENTRAL_SEARCH_URL = "https://search.maven.org/solrsearch/select"
private const val SEARCH_ROWS = 20

@Serializable
data class SolrDoc(
    val g: String,
    val a: String,
    val latestVersion: String,
)

@Serializable
data class SolrResponseBody(val docs: List<SolrDoc>)

@Serializable
data class SolrResponse(val response: SolrResponseBody)

class MavenCentralApi(private val client: HttpClient) {
    suspend fun search(query: String): List<SolrDoc> =
        client.get(MAVEN_CENTRAL_SEARCH_URL) {
            parameter("q", query)
            parameter("rows", SEARCH_ROWS)
            parameter("wt", "json")
        }.body<SolrResponse>().response.docs
}
