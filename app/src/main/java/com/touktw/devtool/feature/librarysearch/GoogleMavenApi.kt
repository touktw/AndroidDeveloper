package com.touktw.devtool.feature.librarysearch

import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import org.w3c.dom.Element
import org.xml.sax.ErrorHandler
import org.xml.sax.SAXParseException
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

// XXE(XML External Entity) 방어용 feature 목록. 이름 -> 설정값.
private val XML_HARDENING_FEATURES = listOf(
    "http://apache.org/xml/features/disallow-doctype-decl" to true,
    "http://xml.org/sax/features/external-general-entities" to false,
    "http://xml.org/sax/features/external-parameter-entities" to false,
)

// 데스크톱 JVM(Xerces)은 위 feature를 모두 인식하지만, 안드로이드 기본
// DocumentBuilderFactory 구현은 namespaces/validation 외의 feature에 대해
// ParserConfigurationException을 던진다. 하나라도 실패했다고 파싱 자체를 포기하면
// 실제 기기에서 모든 인덱스 파싱이 깨지므로, feature별로 개별적으로 시도하고
// 지원되지 않는 것은 무시한다(지원되는 환경에서는 실제로 방어가 걸린다).
private fun newHardenedDocumentBuilderFactory(): DocumentBuilderFactory =
    DocumentBuilderFactory.newInstance().apply {
        XML_HARDENING_FEATURES.forEach { (name, value) -> runCatching { setFeature(name, value) } }
        isExpandEntityReferences = false
    }

// javax.xml.parsers는 JDK 표준 API라 데스크톱 JVM 유닛 테스트와 안드로이드 런타임에서
// 동일하게 동작한다 (android.util.Xml은 이 프로젝트의 JVM 유닛 테스트 설정에서
// 실제로 동작하지 않으므로 쓰지 않는다).
private fun parseXmlRoot(xml: String): Element? = runCatching {
    val builder = newHardenedDocumentBuilderFactory().newDocumentBuilder().apply {
        // 기본 ErrorHandler는 파싱 오류를 System.err로 직접 찍는다. 여기서는 예외를
        // 그대로 올려 호출부가 null로 처리하므로, 표준 에러 출력만 막는다.
        setErrorHandler(SilentXmlErrorHandler)
    }
    val document = builder.parse(ByteArrayInputStream(xml.toByteArray(Charsets.UTF_8)))
    document.documentElement
}.getOrNull()

private object SilentXmlErrorHandler : ErrorHandler {
    override fun warning(exception: SAXParseException) = Unit
    override fun error(exception: SAXParseException) = Unit
    override fun fatalError(exception: SAXParseException): Nothing = throw exception
}

private fun Element.directChildElements(): List<Element> {
    val children = childNodes
    return (0 until children.length)
        .map { children.item(it) }
        .filterIsInstance<Element>()
}
