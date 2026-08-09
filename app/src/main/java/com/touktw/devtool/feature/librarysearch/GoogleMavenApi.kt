package com.touktw.devtool.feature.librarysearch

import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import org.w3c.dom.Element
import java.io.ByteArrayInputStream
import javax.xml.parsers.DocumentBuilderFactory

private const val GOOGLE_MAVEN_BASE_URL = "https://dl.google.com/dl/android/maven2"

class GoogleMavenApi(private val client: HttpClient) {
    suspend fun fetchMasterIndex(): List<String> {
        val xml = client.get("$GOOGLE_MAVEN_BASE_URL/master-index.xml").bodyAsText()
        return parseMasterIndex(xml)
    }

    suspend fun fetchGroupIndex(groupId: String): Map<String, List<String>> {
        val path = groupId.replace('.', '/')
        val xml = client.get("$GOOGLE_MAVEN_BASE_URL/$path/group-index.xml").bodyAsText()
        return parseGroupIndex(xml)
    }
}

// master-index.xml: <metadata><androidx.activity/><androidx.compose.ui/>...</metadata>
// 최상위 태그 바로 아래 자식 엘리먼트의 태그 이름이 곧 groupId다.
fun parseMasterIndex(xml: String): List<String> {
    val root = parseXmlRoot(xml) ?: return emptyList()
    return root.directChildElements().map { it.tagName }
}

// group-index.xml: <androidx.activity><activity versions="1.7.0,1.8.0"/>...</androidx.activity>
// 자식 엘리먼트의 태그 이름 = artifactId, "versions" 속성 = 콤마로 구분된 버전 목록.
fun parseGroupIndex(xml: String): Map<String, List<String>> {
    val root = parseXmlRoot(xml) ?: return emptyMap()
    return root.directChildElements()
        .associate { element ->
            val versions = element.getAttribute("versions")
                .split(",")
                .map { it.trim() }
                .filter { it.isNotEmpty() }
            element.tagName to versions
        }
        .filterValues { it.isNotEmpty() }
}

// javax.xml.parsers는 JDK 표준 API라 데스크톱 JVM 유닛 테스트와 안드로이드 런타임에서
// 동일하게 동작한다 (android.util.Xml은 이 프로젝트의 JVM 유닛 테스트 설정에서
// 실제로 동작하지 않으므로 쓰지 않는다).
private fun parseXmlRoot(xml: String): Element? = runCatching {
    val factory = DocumentBuilderFactory.newInstance()
    val builder = factory.newDocumentBuilder()
    val document = builder.parse(ByteArrayInputStream(xml.toByteArray(Charsets.UTF_8)))
    document.documentElement
}.getOrNull()

private fun Element.directChildElements(): List<Element> {
    val children = childNodes
    return (0 until children.length)
        .map { children.item(it) }
        .filterIsInstance<Element>()
}
