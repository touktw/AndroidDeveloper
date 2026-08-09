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

/**
 * 사용자 입력을 Solr 구문이 아니라 하나의 리터럴 문구로 검색하도록 큰따옴표로 감싼다.
 *
 * Solr의 `q`는 쿼리 언어라 `:`(필드 지정), `+`/`-`, `AND`/`OR`, 괄호 등이 특수 문자다.
 * 예를 들어 사용자가 `a:b`를 입력하면 "a 필드에서 b 검색"으로 해석돼 존재하지 않는
 * 필드 때문에 400이 떨어진다. 구문 문자(`"`와 `\`)만 백슬래시로 이스케이프한 뒤
 * 전체를 phrase query로 감싸면 나머지 특수 문자는 모두 리터럴로 취급된다.
 */
internal fun quoteSolrQuery(query: String): String {
    val escaped = query.replace("\\", "\\\\").replace("\"", "\\\"")
    return "\"$escaped\""
}

class MavenCentralApi(private val client: HttpClient) {
    suspend fun search(query: String): List<SolrDoc> =
        client.get(MAVEN_CENTRAL_SEARCH_URL) {
            parameter("q", quoteSolrQuery(query))
            parameter("rows", SEARCH_ROWS)
            parameter("wt", "json")
        }.body<SolrResponse>().response.docs
}
