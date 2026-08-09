# Gradle 의존성 검색 도구 Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 이슈 #12 — Maven Central과 Google Maven에서 라이브러리를 검색해 최신 버전과 Kotlin DSL Gradle 좌표를 보고 클립보드로 복사할 수 있는 새 도구를 추가한다.

**Architecture:** 새 `feature/librarysearch` 패키지. Room을 single source of truth로 두고, 검색어 입력(디바운스)마다 Ktor로 Maven Central을 실시간 호출하고 Google Maven은 캐시된 group 목록 중 매칭되는 상위 5개 group의 `group-index.xml`만 lazy fetch한다. 두 소스 결과 모두 Room에 upsert되고, 화면은 Room `Flow` 하나만 관찰한다. Google Maven의 전체 group 목록(`master-index.xml`)은 24시간 TTL + 수동 새로고침으로만 갱신한다.

**Tech Stack:** Kotlin Coroutines(Flow), Ktor Client(OkHttp 엔진) + kotlinx.serialization, Room(KSP), Jetpack Compose Material3, Koin, JUnit 5 + MockK.

## Global Constraints

- 신규 코드는 기존 feature 패턴(모델/DAO/API/Repository/ViewModel/Screen 파일 분리, `BaseViewModel` 상속)을 따른다.
- ViewModel은 `com.touktw.devtool.architecture.BaseViewModel`을 상속하고, 상태 갱신은 `_state.update { copy(...) }`로 통일한다.
- 실패를 사용자에게 알릴 때는 `com.touktw.devtool.support.CommonEvent.Error(...).send()`를 쓴다 — `CommonContainer(viewModel = viewModel)`가 자동으로 스낵바를 띄운다.
- `Result`를 삼키는 지점에는 `com.touktw.devtool.core.util.logOnFailure("...")`를 체이닝한다(`AndroidAdbSettingsRepository` 참고 패턴).
- 테스트는 JUnit 5 + MockK. Robolectric/계측 테스트는 쓰지 않는다 — Room DAO의 실제 SQL 동작이나 Ktor의 실제 네트워크 호출처럼 플랫폼 I/O인 코드는 다른 Provider들과 동일하게 유닛 테스트 범위 밖으로 두고, DAO/API는 인터페이스/클래스로 만들어 MockK로 대체한다.
- XML 파싱은 `android.util.Xml`을 쓰지 않는다 — 이 프로젝트의 JVM 유닛 테스트는 `isReturnDefaultValues = true`라 안드로이드 프레임워크 클래스가 실제로 동작하지 않는다. 대신 데스크톱 JVM과 안드로이드 런타임 양쪽에서 동일하게 동작하는 `javax.xml.parsers.DocumentBuilderFactory`(JDK 표준 API)를 쓴다.
- Kotlin DSL 좌표(`implementation("group:artifact:version")`)만 지원한다. Groovy DSL 토글은 범위 밖.
- 버전 이력(과거 버전 목록) 화면은 만들지 않는다 — 최신 버전만 표시.
- Google Maven group 후보는 검색어 하나당 최대 5개까지만 lazy fetch(`GROUP_FETCH_LIMIT = 5`)한다.
- 캐시 TTL: master index 24시간, group의 artifact 인덱스 24시간(둘 다 `24 * 60 * 60 * 1000L`ms).
- 신규 Gradle 의존성 버전: Room `2.8.4`(room-runtime만 사용 — room-ktx는 2.7+부터 room-runtime에 통합되어 빈 아티팩트가 됐으므로 추가하지 않는다), KSP 플러그인 `2.3.10`, Ktor `3.5.1`. 만약 Task 1의 `./gradlew` 동기화에서 이 버전이 resolve되지 않으면(저장소에서 내려간 경우) 해당 라이브러리의 공식 Maven 저장소에서 가장 가까운 최신 안정 버전으로 교체하고 이 사실을 커밋 메시지에 남긴다.
- `AndroidManifest.xml`에 `INTERNET` 권한 추가 필요 — 이 앱의 첫 네트워크 기능.

---

## 파일 구조

**생성:**
- `app/src/main/java/com/touktw/devtool/feature/librarysearch/LibraryModels.kt` — `LibrarySource`, `LibraryEntity`, `GoogleMavenGroupEntity`, `SyncMetaEntity`
- `app/src/main/java/com/touktw/devtool/feature/librarysearch/VersionComparator.kt` — 버전 비교/최신 버전 계산 순수 함수
- `app/src/main/java/com/touktw/devtool/feature/librarysearch/GoogleMavenApi.kt` — XML fetch + 순수 파서 함수
- `app/src/main/java/com/touktw/devtool/feature/librarysearch/MavenCentralApi.kt` — JSON 모델 + API 클래스
- `app/src/main/java/com/touktw/devtool/feature/librarysearch/LibraryDao.kt`
- `app/src/main/java/com/touktw/devtool/feature/librarysearch/GoogleMavenGroupDao.kt`
- `app/src/main/java/com/touktw/devtool/feature/librarysearch/SyncMetaDao.kt`
- `app/src/main/java/com/touktw/devtool/feature/librarysearch/LibrarySearchDatabase.kt`
- `app/src/main/java/com/touktw/devtool/feature/librarysearch/LibrarySearchRepository.kt`
- `app/src/main/java/com/touktw/devtool/feature/librarysearch/LibrarySearchViewModel.kt`
- `app/src/main/java/com/touktw/devtool/feature/librarysearch/LibrarySearchScreen.kt`
- `app/src/test/java/com/touktw/devtool/feature/librarysearch/VersionComparatorTest.kt`
- `app/src/test/java/com/touktw/devtool/feature/librarysearch/GoogleMavenApiTest.kt`
- `app/src/test/java/com/touktw/devtool/feature/librarysearch/MavenCentralApiTest.kt`
- `app/src/test/java/com/touktw/devtool/feature/librarysearch/LibrarySearchRepositoryTest.kt`
- `app/src/test/java/com/touktw/devtool/feature/librarysearch/LibrarySearchViewModelTest.kt`

**수정:**
- `gradle/libs.versions.toml` — Room/KSP/Ktor 버전·라이브러리·플러그인 항목 추가
- `build.gradle.kts` — `ksp` 플러그인 `apply false` 등록
- `app/build.gradle.kts` — `ksp` 플러그인 적용, Room/Ktor 의존성 추가
- `app/src/main/AndroidManifest.xml` — `INTERNET` 권한 추가
- `app/src/main/java/com/touktw/devtool/core/di/AppModule.kt` — `HttpClient`/`LibrarySearchDatabase`/DAO/API/Repository/ViewModel 바인딩 추가
- `app/src/main/java/com/touktw/devtool/core/ui/Navigation.kt` — `LibrarySearchKey` + `entry<LibrarySearchKey>` 추가
- `app/src/main/java/com/touktw/devtool/feature/home/HomeScreen.kt` — 홈 타일 추가

---

### Task 1: Gradle 의존성(Room/KSP/Ktor) + INTERNET 권한

**Files:**
- Modify: `gradle/libs.versions.toml`
- Modify: `build.gradle.kts`
- Modify: `app/build.gradle.kts`
- Modify: `app/src/main/AndroidManifest.xml`

**Interfaces:**
- Produces: 이후 모든 태스크가 사용할 `libs.room.runtime`, `libs.room.compiler`, `libs.ktor.client.core`, `libs.ktor.client.okhttp`, `libs.ktor.client.content.negotiation`, `libs.ktor.serialization.kotlinx.json` 버전 카탈로그 별칭과 `libs.plugins.ksp` 플러그인 별칭.

이 태스크는 순수 설정 변경이라 별도 유닛 테스트가 없다. "테스트"는 빌드 동기화 성공 여부다.

- [ ] **Step 1: 버전 카탈로그에 항목 추가**

`gradle/libs.versions.toml`의 `[versions]` 블록에 기존 항목들 사이(`timber = "5.0.1"` 다음 줄)에 추가:

```toml
room = "2.8.4"
ksp = "2.3.10"
ktor = "3.5.1"
```

`[libraries]` 블록 끝(`timber = ...` 다음 줄)에 추가:

```toml
room-runtime = { group = "androidx.room", name = "room-runtime", version.ref = "room" }
room-compiler = { group = "androidx.room", name = "room-compiler", version.ref = "room" }
ktor-client-core = { group = "io.ktor", name = "ktor-client-core", version.ref = "ktor" }
ktor-client-okhttp = { group = "io.ktor", name = "ktor-client-okhttp", version.ref = "ktor" }
ktor-client-content-negotiation = { group = "io.ktor", name = "ktor-client-content-negotiation", version.ref = "ktor" }
ktor-serialization-kotlinx-json = { group = "io.ktor", name = "ktor-serialization-kotlinx-json", version.ref = "ktor" }
```

`[plugins]` 블록 끝(`idea = ...` 다음 줄)에 추가:

```toml
ksp = { id = "com.google.devtools.ksp", version.ref = "ksp" }
```

- [ ] **Step 2: 루트 `build.gradle.kts`에 KSP 플러그인 등록**

`build.gradle.kts`의 `plugins { }` 블록에 한 줄 추가:

```kotlin
plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.android.junit5) apply false
    alias(libs.plugins.ksp) apply false
    alias(libs.plugins.idea)
}
```

- [ ] **Step 3: `app/build.gradle.kts`에 플러그인·의존성 추가**

`plugins { }` 블록에 추가:

```kotlin
plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.android.junit5)
    alias(libs.plugins.ksp)
}
```

`dependencies { }` 블록의 `implementation(libs.timber)` 다음 줄에 추가:

```kotlin
    implementation(libs.room.runtime)
    ksp(libs.room.compiler)

    implementation(libs.ktor.client.core)
    implementation(libs.ktor.client.okhttp)
    implementation(libs.ktor.client.content.negotiation)
    implementation(libs.ktor.serialization.kotlinx.json)
```

- [ ] **Step 4: `INTERNET` 권한 추가**

`app/src/main/AndroidManifest.xml`의 기존 `<uses-permission android:name="android.permission.ACCESS_NETWORK_STATE" />` 바로 위에 추가:

```xml
    <uses-permission android:name="android.permission.INTERNET" />
```

- [ ] **Step 5: 빌드 동기화 확인**

Run: `./gradlew :app:compileDebugKotlin`
Expected: BUILD SUCCESSFUL (새 의존성이 정상적으로 resolve됨). 실패하면 Global Constraints에 적힌 대로 버전을 교체한다.

- [ ] **Step 6: 커밋**

```bash
git add gradle/libs.versions.toml build.gradle.kts app/build.gradle.kts app/src/main/AndroidManifest.xml
git commit -m "Room/Ktor 의존성과 INTERNET 권한 추가"
```

---

### Task 2: 버전 비교기 (VersionComparator)

**Files:**
- Create: `app/src/main/java/com/touktw/devtool/feature/librarysearch/VersionComparator.kt`
- Test: `app/src/test/java/com/touktw/devtool/feature/librarysearch/VersionComparatorTest.kt`

**Interfaces:**
- Produces: `object VersionComparator : Comparator<String>`, `fun latestOf(versions: List<String>): String`

- [ ] **Step 1: 실패하는 테스트 작성**

`app/src/test/java/com/touktw/devtool/feature/librarysearch/VersionComparatorTest.kt`:

```kotlin
package com.touktw.devtool.feature.librarysearch

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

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
}
```

- [ ] **Step 2: 테스트가 실패하는지 확인**

Run: `./gradlew testDebugUnitTest --tests "com.touktw.devtool.feature.librarysearch.VersionComparatorTest"`
Expected: FAIL — `VersionComparator`/`latestOf`가 존재하지 않아 컴파일 실패.

- [ ] **Step 3: 구현 작성**

`app/src/main/java/com/touktw/devtool/feature/librarysearch/VersionComparator.kt`:

```kotlin
package com.touktw.devtool.feature.librarysearch

// Maven 버전은 semver가 아니라 자유 문자열이라("1.2.3", "1.0.0-alpha01", "8.1") 자릿수를
// 숫자로 비교하고, "-"/"+" 뒤 프리릴리즈 접미사는 접미사가 없는(정식 릴리스) 쪽을 항상
// 더 높은 버전으로 취급한다. 접미사가 둘 다 있으면 문자열 사전순으로 비교한다
// (alpha < beta 정도의 대소 관계만 필요, 완전한 semver pre-release 규칙까지는 다루지 않음).
object VersionComparator : Comparator<String> {
    override fun compare(a: String, b: String): Int {
        val (coreA, suffixA) = splitCoreAndSuffix(a)
        val (coreB, suffixB) = splitCoreAndSuffix(b)

        val coreCmp = compareCore(coreA, coreB)
        if (coreCmp != 0) return coreCmp

        return when {
            suffixA == null && suffixB == null -> 0
            suffixA == null -> 1
            suffixB == null -> -1
            else -> suffixA.compareTo(suffixB)
        }
    }

    private fun splitCoreAndSuffix(version: String): Pair<List<String>, String?> {
        val separatorIndex = version.indexOfFirst { it == '-' || it == '+' }
        if (separatorIndex == -1) {
            return version.split('.').filter { it.isNotEmpty() } to null
        }
        val core = version.substring(0, separatorIndex).split('.').filter { it.isNotEmpty() }
        val suffix = version.substring(separatorIndex + 1)
        return core to suffix
    }

    private fun compareCore(a: List<String>, b: List<String>): Int {
        val size = maxOf(a.size, b.size)
        for (i in 0 until size) {
            val segA = a.getOrNull(i)?.toLongOrNull() ?: 0L
            val segB = b.getOrNull(i)?.toLongOrNull() ?: 0L
            val cmp = segA.compareTo(segB)
            if (cmp != 0) return cmp
        }
        return 0
    }
}

fun latestOf(versions: List<String>): String = versions.maxWith(VersionComparator)
```

- [ ] **Step 4: 테스트 통과 확인**

Run: `./gradlew testDebugUnitTest --tests "com.touktw.devtool.feature.librarysearch.VersionComparatorTest"`
Expected: PASS (5개 테스트 모두)

- [ ] **Step 5: 커밋**

```bash
git add app/src/main/java/com/touktw/devtool/feature/librarysearch/VersionComparator.kt \
        app/src/test/java/com/touktw/devtool/feature/librarysearch/VersionComparatorTest.kt
git commit -m "Gradle 의존성 검색: 버전 비교기 추가"
```

---

### Task 3: Google Maven XML 파서 + API

**Files:**
- Create: `app/src/main/java/com/touktw/devtool/feature/librarysearch/GoogleMavenApi.kt`
- Test: `app/src/test/java/com/touktw/devtool/feature/librarysearch/GoogleMavenApiTest.kt`

**Interfaces:**
- Consumes: 없음 (순수 함수 + `io.ktor.client.HttpClient`만 의존)
- Produces: `fun parseMasterIndex(xml: String): List<String>`, `fun parseGroupIndex(xml: String): Map<String, List<String>>`, `class GoogleMavenApi(client: HttpClient) { suspend fun fetchMasterIndex(): List<String>; suspend fun fetchGroupIndex(groupId: String): Map<String, List<String>> }`

- [ ] **Step 1: 실패하는 테스트 작성**

`app/src/test/java/com/touktw/devtool/feature/librarysearch/GoogleMavenApiTest.kt`:

```kotlin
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

    @Test
    fun `returns empty map for malformed xml`() {
        assertTrue(parseGroupIndex("not xml at all").isEmpty())
        assertTrue(parseMasterIndex("not xml at all").isEmpty())
    }
}
```

- [ ] **Step 2: 테스트가 실패하는지 확인**

Run: `./gradlew testDebugUnitTest --tests "com.touktw.devtool.feature.librarysearch.GoogleMavenApiTest"`
Expected: FAIL — `parseMasterIndex`/`parseGroupIndex`가 존재하지 않아 컴파일 실패.

- [ ] **Step 3: 구현 작성**

`app/src/main/java/com/touktw/devtool/feature/librarysearch/GoogleMavenApi.kt`:

```kotlin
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
```

- [ ] **Step 4: 테스트 통과 확인**

Run: `./gradlew testDebugUnitTest --tests "com.touktw.devtool.feature.librarysearch.GoogleMavenApiTest"`
Expected: PASS (5개 테스트 모두)

- [ ] **Step 5: 커밋**

```bash
git add app/src/main/java/com/touktw/devtool/feature/librarysearch/GoogleMavenApi.kt \
        app/src/test/java/com/touktw/devtool/feature/librarysearch/GoogleMavenApiTest.kt
git commit -m "Gradle 의존성 검색: Google Maven XML 파서/API 추가"
```

---

### Task 4: Maven Central JSON 모델 + API

**Files:**
- Create: `app/src/main/java/com/touktw/devtool/feature/librarysearch/MavenCentralApi.kt`
- Test: `app/src/test/java/com/touktw/devtool/feature/librarysearch/MavenCentralApiTest.kt`

**Interfaces:**
- Produces: `@Serializable data class SolrDoc(val g: String, val a: String, val latestVersion: String)`, `@Serializable data class SolrResponseBody(val docs: List<SolrDoc>)`, `@Serializable data class SolrResponse(val response: SolrResponseBody)`, `class MavenCentralApi(client: HttpClient) { suspend fun search(query: String): List<SolrDoc> }`

- [ ] **Step 1: 실패하는 테스트 작성**

`app/src/test/java/com/touktw/devtool/feature/librarysearch/MavenCentralApiTest.kt`:

```kotlin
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
}
```

- [ ] **Step 2: 테스트가 실패하는지 확인**

Run: `./gradlew testDebugUnitTest --tests "com.touktw.devtool.feature.librarysearch.MavenCentralApiTest"`
Expected: FAIL — `SolrResponse`/`SolrDoc`가 존재하지 않아 컴파일 실패.

- [ ] **Step 3: 구현 작성**

`app/src/main/java/com/touktw/devtool/feature/librarysearch/MavenCentralApi.kt`:

```kotlin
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
```

- [ ] **Step 4: 테스트 통과 확인**

Run: `./gradlew testDebugUnitTest --tests "com.touktw.devtool.feature.librarysearch.MavenCentralApiTest"`
Expected: PASS (2개 테스트 모두)

- [ ] **Step 5: 커밋**

```bash
git add app/src/main/java/com/touktw/devtool/feature/librarysearch/MavenCentralApi.kt \
        app/src/test/java/com/touktw/devtool/feature/librarysearch/MavenCentralApiTest.kt
git commit -m "Gradle 의존성 검색: Maven Central API 추가"
```

---

### Task 5: Room 엔티티/DAO/Database

**Files:**
- Create: `app/src/main/java/com/touktw/devtool/feature/librarysearch/LibraryModels.kt`
- Create: `app/src/main/java/com/touktw/devtool/feature/librarysearch/LibraryDao.kt`
- Create: `app/src/main/java/com/touktw/devtool/feature/librarysearch/GoogleMavenGroupDao.kt`
- Create: `app/src/main/java/com/touktw/devtool/feature/librarysearch/SyncMetaDao.kt`
- Create: `app/src/main/java/com/touktw/devtool/feature/librarysearch/LibrarySearchDatabase.kt`

**Interfaces:**
- Consumes: 없음
- Produces:
  - `enum class LibrarySource { MAVEN_CENTRAL, GOOGLE_MAVEN }`
  - `data class LibraryEntity(source: LibrarySource, groupId: String, artifactId: String, latestVersion: String, cachedAt: Long)`
  - `data class GoogleMavenGroupEntity(groupId: String, artifactsIndexedAt: Long?)`
  - `data class SyncMetaEntity(metaKey: String, syncedAt: Long)`
  - `interface LibraryDao { fun search(query: String): Flow<List<LibraryEntity>>; suspend fun upsertAll(items: List<LibraryEntity>) }`
  - `interface GoogleMavenGroupDao { suspend fun insertNew(groups: List<GoogleMavenGroupEntity>); suspend fun findGroupsNeedingIndex(query: String, staleBefore: Long, limit: Int): List<GoogleMavenGroupEntity>; suspend fun markIndexed(groupId: String, now: Long) }`
  - `interface SyncMetaDao { suspend fun syncedAt(metaKey: String): Long?; suspend fun upsert(meta: SyncMetaEntity) }`
  - `abstract class LibrarySearchDatabase : RoomDatabase() { abstract fun libraryDao(): LibraryDao; abstract fun googleMavenGroupDao(): GoogleMavenGroupDao; abstract fun syncMetaDao(): SyncMetaDao }`

Room 어노테이션 프로세싱(KSP)이 컴파일 타임에 DAO 구현체를 생성하므로, 이 태스크는 실제 SQL 유닛 테스트 대신 "컴파일이 성공하면 Room이 스키마를 올바르게 이해했다"로 검증한다(Global Constraints 참고 — Robolectric/계측 테스트는 쓰지 않음).

- [ ] **Step 1: 엔티티 작성**

`app/src/main/java/com/touktw/devtool/feature/librarysearch/LibraryModels.kt`:

```kotlin
package com.touktw.devtool.feature.librarysearch

import androidx.room.Entity
import androidx.room.PrimaryKey

enum class LibrarySource { MAVEN_CENTRAL, GOOGLE_MAVEN }

@Entity(tableName = "library", primaryKeys = ["source", "groupId", "artifactId"])
data class LibraryEntity(
    val source: LibrarySource,
    val groupId: String,
    val artifactId: String,
    val latestVersion: String,
    val cachedAt: Long,
)

@Entity(tableName = "google_maven_group")
data class GoogleMavenGroupEntity(
    @PrimaryKey val groupId: String,
    val artifactsIndexedAt: Long?,
)

@Entity(tableName = "sync_meta")
data class SyncMetaEntity(
    // 컬럼명을 "key"로 두면 SQLite 예약어와 충돌해 원시 @Query 문에서 매번 백틱으로
    // 감싸야 하므로, 처음부터 충돌 없는 이름을 쓴다.
    @PrimaryKey val metaKey: String,
    val syncedAt: Long,
)
```

- [ ] **Step 2: DAO 작성**

`app/src/main/java/com/touktw/devtool/feature/librarysearch/LibraryDao.kt`:

```kotlin
package com.touktw.devtool.feature.librarysearch

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface LibraryDao {
    @Query(
        "SELECT * FROM library WHERE groupId LIKE '%' || :query || '%' " +
            "OR artifactId LIKE '%' || :query || '%' ORDER BY artifactId LIMIT 50"
    )
    fun search(query: String): Flow<List<LibraryEntity>>

    @Upsert
    suspend fun upsertAll(items: List<LibraryEntity>)
}
```

`app/src/main/java/com/touktw/devtool/feature/librarysearch/GoogleMavenGroupDao.kt`:

```kotlin
package com.touktw.devtool.feature.librarysearch

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

@Dao
interface GoogleMavenGroupDao {
    // master-index 재수집 시 이미 존재하는 group의 artifactsIndexedAt을 덮어쓰지
    // 않도록 IGNORE를 쓴다(Upsert를 쓰면 이미 인덱싱된 group의 캐시 상태가
    // 초기화되어 다음 검색 때 불필요하게 group-index.xml을 다시 받아온다).
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertNew(groups: List<GoogleMavenGroupEntity>)

    @Query(
        "SELECT * FROM google_maven_group WHERE groupId LIKE '%' || :query || '%' " +
            "AND (artifactsIndexedAt IS NULL OR artifactsIndexedAt < :staleBefore) LIMIT :limit"
    )
    suspend fun findGroupsNeedingIndex(query: String, staleBefore: Long, limit: Int): List<GoogleMavenGroupEntity>

    @Query("UPDATE google_maven_group SET artifactsIndexedAt = :now WHERE groupId = :groupId")
    suspend fun markIndexed(groupId: String, now: Long)
}
```

`app/src/main/java/com/touktw/devtool/feature/librarysearch/SyncMetaDao.kt`:

```kotlin
package com.touktw.devtool.feature.librarysearch

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert

@Dao
interface SyncMetaDao {
    @Query("SELECT syncedAt FROM sync_meta WHERE metaKey = :metaKey")
    suspend fun syncedAt(metaKey: String): Long?

    @Upsert
    suspend fun upsert(meta: SyncMetaEntity)
}
```

- [ ] **Step 3: Database 작성**

`app/src/main/java/com/touktw/devtool/feature/librarysearch/LibrarySearchDatabase.kt`:

```kotlin
package com.touktw.devtool.feature.librarysearch

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(
    entities = [LibraryEntity::class, GoogleMavenGroupEntity::class, SyncMetaEntity::class],
    version = 1,
    exportSchema = false,
)
abstract class LibrarySearchDatabase : RoomDatabase() {
    abstract fun libraryDao(): LibraryDao
    abstract fun googleMavenGroupDao(): GoogleMavenGroupDao
    abstract fun syncMetaDao(): SyncMetaDao
}
```

- [ ] **Step 4: KSP 코드 생성 및 컴파일 확인**

Run: `./gradlew :app:kspDebugKotlin :app:compileDebugKotlin`
Expected: BUILD SUCCESSFUL. 실패하면 에러 메시지를 읽고 엔티티/DAO 어노테이션을 고친다.

- [ ] **Step 5: 커밋**

```bash
git add app/src/main/java/com/touktw/devtool/feature/librarysearch/LibraryModels.kt \
        app/src/main/java/com/touktw/devtool/feature/librarysearch/LibraryDao.kt \
        app/src/main/java/com/touktw/devtool/feature/librarysearch/GoogleMavenGroupDao.kt \
        app/src/main/java/com/touktw/devtool/feature/librarysearch/SyncMetaDao.kt \
        app/src/main/java/com/touktw/devtool/feature/librarysearch/LibrarySearchDatabase.kt
git commit -m "Gradle 의존성 검색: Room 엔티티/DAO/Database 추가"
```

---

### Task 6: LibrarySearchRepository

**Files:**
- Create: `app/src/main/java/com/touktw/devtool/feature/librarysearch/LibrarySearchRepository.kt`
- Test: `app/src/test/java/com/touktw/devtool/feature/librarysearch/LibrarySearchRepositoryTest.kt`

**Interfaces:**
- Consumes: `MavenCentralApi.search(query): List<SolrDoc>`(Task 4), `GoogleMavenApi.fetchMasterIndex(): List<String>` / `fetchGroupIndex(groupId): Map<String, List<String>>`(Task 3), `latestOf(versions): String`(Task 2), `LibraryDao`/`GoogleMavenGroupDao`/`SyncMetaDao`(Task 5)
- Produces: `class LibrarySearchRepository(mavenCentralApi, googleMavenApi, libraryDao, groupDao, syncMetaDao, clock: () -> Long = System::currentTimeMillis) { fun search(query: String): Flow<List<LibraryEntity>>; val networkError: StateFlow<Boolean>; suspend fun refreshGoogleMavenIndex(): Boolean }`

- [ ] **Step 1: 실패하는 테스트 작성**

`app/src/test/java/com/touktw/devtool/feature/librarysearch/LibrarySearchRepositoryTest.kt`:

```kotlin
package com.touktw.devtool.feature.librarysearch

import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

@ExperimentalCoroutinesApi
class LibrarySearchRepositoryTest {

    private val mavenCentralApi = mockk<MavenCentralApi>()
    private val googleMavenApi = mockk<GoogleMavenApi>()
    private val libraryDao = mockk<LibraryDao>(relaxUnitFun = true)
    private val groupDao = mockk<GoogleMavenGroupDao>(relaxUnitFun = true)
    private val syncMetaDao = mockk<SyncMetaDao>(relaxUnitFun = true)

    private fun repository(now: Long = 1_000_000L) = LibrarySearchRepository(
        mavenCentralApi = mavenCentralApi,
        googleMavenApi = googleMavenApi,
        libraryDao = libraryDao,
        groupDao = groupDao,
        syncMetaDao = syncMetaDao,
        clock = { now },
    )

    @Test
    fun `search upserts maven central results and returns the dao flow`() = runTest {
        coEvery { syncMetaDao.syncedAt(any()) } returns 1_000_000L // 캐시가 신선해 master-index 재수집 스킵
        coEvery { mavenCentralApi.search("retrofit") } returns listOf(SolrDoc("com.squareup.retrofit2", "retrofit", "2.11.0"))
        coEvery { groupDao.findGroupsNeedingIndex(any(), any(), any()) } returns emptyList()
        coEvery { libraryDao.search("retrofit") } returns flowOf(
            listOf(LibraryEntity(LibrarySource.MAVEN_CENTRAL, "com.squareup.retrofit2", "retrofit", "2.11.0", 1_000_000L))
        )

        val results = repository().search("retrofit")
        val first = kotlinx.coroutines.flow.first(results)

        assertEquals(1, first.size)
        coVerify {
            libraryDao.upsertAll(
                listOf(LibraryEntity(LibrarySource.MAVEN_CENTRAL, "com.squareup.retrofit2", "retrofit", "2.11.0", 1_000_000L))
            )
        }
    }

    @Test
    fun `search refreshes the master index when the cached copy is stale`() = runTest {
        val now = 1_000_000L
        coEvery { syncMetaDao.syncedAt(any()) } returns null // 캐시 없음 -> 항상 stale
        coEvery { googleMavenApi.fetchMasterIndex() } returns listOf("androidx.activity")
        coEvery { mavenCentralApi.search(any()) } returns emptyList()
        coEvery { groupDao.findGroupsNeedingIndex(any(), any(), any()) } returns emptyList()
        coEvery { libraryDao.search(any()) } returns flowOf(emptyList())

        kotlinx.coroutines.flow.first(repository(now).search("androidx"))

        coVerify { groupDao.insertNew(listOf(GoogleMavenGroupEntity("androidx.activity", null))) }
        coVerify { syncMetaDao.upsert(SyncMetaEntity("google_maven_master_index", now)) }
    }

    @Test
    fun `search does not refetch the master index within the ttl`() = runTest {
        val now = 1_000_000L
        coEvery { syncMetaDao.syncedAt(any()) } returns now - 1_000L // 1초 전 동기화 -> TTL(24h) 이내
        coEvery { mavenCentralApi.search(any()) } returns emptyList()
        coEvery { groupDao.findGroupsNeedingIndex(any(), any(), any()) } returns emptyList()
        coEvery { libraryDao.search(any()) } returns flowOf(emptyList())

        kotlinx.coroutines.flow.first(repository(now).search("androidx"))

        coVerify(exactly = 0) { googleMavenApi.fetchMasterIndex() }
    }

    @Test
    fun `search fetches at most the given limit of stale google maven groups and upserts their latest versions`() = runTest {
        val now = 1_000_000L
        coEvery { syncMetaDao.syncedAt(any()) } returns now
        coEvery { mavenCentralApi.search(any()) } returns emptyList()
        coEvery { groupDao.findGroupsNeedingIndex("activity", now - GROUP_INDEX_TTL_MS, GROUP_FETCH_LIMIT) } returns
            listOf(GoogleMavenGroupEntity("androidx.activity", null))
        coEvery { googleMavenApi.fetchGroupIndex("androidx.activity") } returns
            mapOf("activity" to listOf("1.7.0", "1.9.0", "1.8.0"))
        coEvery { libraryDao.search(any()) } returns flowOf(emptyList())

        kotlinx.coroutines.flow.first(repository(now).search("activity"))

        coVerify {
            libraryDao.upsertAll(
                listOf(LibraryEntity(LibrarySource.GOOGLE_MAVEN, "androidx.activity", "activity", "1.9.0", now))
            )
        }
        coVerify { groupDao.markIndexed("androidx.activity", now) }
    }

    @Test
    fun `network failure is absorbed and reported via networkError, cached results still returned`() = runTest {
        coEvery { syncMetaDao.syncedAt(any()) } returns 1_000_000L
        coEvery { mavenCentralApi.search(any()) } throws RuntimeException("no network")
        coEvery { groupDao.findGroupsNeedingIndex(any(), any(), any()) } returns emptyList()
        coEvery { libraryDao.search(any()) } returns flowOf(
            listOf(LibraryEntity(LibrarySource.MAVEN_CENTRAL, "g", "a", "1.0.0", 0L))
        )

        val repo = repository()
        val first = kotlinx.coroutines.flow.first(repo.search("retrofit"))

        assertEquals(1, first.size) // 캐시된 결과는 그대로 노출됨
        assertTrue(repo.networkError.value)
    }

    @Test
    fun `networkError is false after a fully successful search`() = runTest {
        coEvery { syncMetaDao.syncedAt(any()) } returns 1_000_000L
        coEvery { mavenCentralApi.search(any()) } returns emptyList()
        coEvery { groupDao.findGroupsNeedingIndex(any(), any(), any()) } returns emptyList()
        coEvery { libraryDao.search(any()) } returns flowOf(emptyList())

        val repo = repository()
        kotlinx.coroutines.flow.first(repo.search("retrofit"))

        assertFalse(repo.networkError.value)
    }

    @Test
    fun `refreshGoogleMavenIndex forces a master index refetch regardless of ttl`() = runTest {
        val now = 1_000_000L
        coEvery { syncMetaDao.syncedAt(any()) } returns now - 1_000L // TTL 이내라도
        coEvery { googleMavenApi.fetchMasterIndex() } returns listOf("androidx.activity")

        val ok = repository(now).refreshGoogleMavenIndex()

        assertTrue(ok)
        coVerify { googleMavenApi.fetchMasterIndex() }
    }
}
```

- [ ] **Step 2: 테스트가 실패하는지 확인**

Run: `./gradlew testDebugUnitTest --tests "com.touktw.devtool.feature.librarysearch.LibrarySearchRepositoryTest"`
Expected: FAIL — `LibrarySearchRepository`, `GROUP_INDEX_TTL_MS`, `GROUP_FETCH_LIMIT`이 존재하지 않아 컴파일 실패.

- [ ] **Step 3: 구현 작성**

`app/src/main/java/com/touktw/devtool/feature/librarysearch/LibrarySearchRepository.kt`:

```kotlin
package com.touktw.devtool.feature.librarysearch

import com.touktw.devtool.core.util.logOnFailure
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.onStart

private const val MASTER_INDEX_KEY = "google_maven_master_index"
private const val ONE_DAY_MS = 24 * 60 * 60 * 1000L
internal const val GROUP_INDEX_TTL_MS = ONE_DAY_MS
private const val MASTER_INDEX_TTL_MS = ONE_DAY_MS
internal const val GROUP_FETCH_LIMIT = 5

class LibrarySearchRepository(
    private val mavenCentralApi: MavenCentralApi,
    private val googleMavenApi: GoogleMavenApi,
    private val libraryDao: LibraryDao,
    private val groupDao: GoogleMavenGroupDao,
    private val syncMetaDao: SyncMetaDao,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val _networkError = MutableStateFlow(false)
    val networkError: StateFlow<Boolean> = _networkError.asStateFlow()

    fun search(query: String): Flow<List<LibraryEntity>> =
        libraryDao.search(query).onStart {
            val masterOk = ensureGoogleMavenMasterIndex(force = false)
            val centralOk = refreshMavenCentral(query)
            val groupsOk = refreshGoogleMavenGroups(query)
            _networkError.value = !(masterOk && centralOk && groupsOk)
        }

    suspend fun refreshGoogleMavenIndex(): Boolean = ensureGoogleMavenMasterIndex(force = true)

    private suspend fun ensureGoogleMavenMasterIndex(force: Boolean): Boolean {
        val now = clock()
        if (!force) {
            val syncedAt = syncMetaDao.syncedAt(MASTER_INDEX_KEY)
            if (syncedAt != null && now - syncedAt < MASTER_INDEX_TTL_MS) return true
        }
        return runCatching {
            val groupIds = googleMavenApi.fetchMasterIndex()
            groupDao.insertNew(groupIds.map { GoogleMavenGroupEntity(it, artifactsIndexedAt = null) })
            syncMetaDao.upsert(SyncMetaEntity(MASTER_INDEX_KEY, now))
        }.logOnFailure("Google Maven master-index 갱신 실패").isSuccess
    }

    private suspend fun refreshMavenCentral(query: String): Boolean = runCatching {
        val now = clock()
        val docs = mavenCentralApi.search(query)
        val entities = docs.map { doc ->
            LibraryEntity(LibrarySource.MAVEN_CENTRAL, doc.g, doc.a, doc.latestVersion, now)
        }
        libraryDao.upsertAll(entities)
    }.logOnFailure("Maven Central 검색 실패: query=$query").isSuccess

    private suspend fun refreshGoogleMavenGroups(query: String): Boolean {
        val now = clock()
        val candidates = groupDao.findGroupsNeedingIndex(query, now - GROUP_INDEX_TTL_MS, GROUP_FETCH_LIMIT)
        var allOk = true
        for (group in candidates) {
            val ok = runCatching {
                val artifacts = googleMavenApi.fetchGroupIndex(group.groupId)
                val entities = artifacts.map { (artifactId, versions) ->
                    LibraryEntity(LibrarySource.GOOGLE_MAVEN, group.groupId, artifactId, latestOf(versions), now)
                }
                libraryDao.upsertAll(entities)
                groupDao.markIndexed(group.groupId, now)
            }.logOnFailure("Google Maven group-index 갱신 실패: groupId=${group.groupId}").isSuccess
            if (!ok) allOk = false
        }
        return allOk
    }
}
```

- [ ] **Step 4: 테스트 통과 확인**

Run: `./gradlew testDebugUnitTest --tests "com.touktw.devtool.feature.librarysearch.LibrarySearchRepositoryTest"`
Expected: PASS (7개 테스트 모두)

- [ ] **Step 5: 커밋**

```bash
git add app/src/main/java/com/touktw/devtool/feature/librarysearch/LibrarySearchRepository.kt \
        app/src/test/java/com/touktw/devtool/feature/librarysearch/LibrarySearchRepositoryTest.kt
git commit -m "Gradle 의존성 검색: Repository 추가 (Room SSOT, TTL, lazy 인덱싱)"
```

---

### Task 7: LibrarySearchViewModel

**Files:**
- Create: `app/src/main/java/com/touktw/devtool/feature/librarysearch/LibrarySearchViewModel.kt`
- Test: `app/src/test/java/com/touktw/devtool/feature/librarysearch/LibrarySearchViewModelTest.kt`

**Interfaces:**
- Consumes: `LibrarySearchRepository.search(query): Flow<List<LibraryEntity>>`, `.networkError: StateFlow<Boolean>`, `.refreshGoogleMavenIndex(): Boolean`(Task 6)
- Produces: `data class LibrarySearchUiState(query: String, results: List<LibraryEntity>, networkError: Boolean)`, `class LibrarySearchViewModel(repository, debounceMs: Long = 400) : BaseViewModel() { val state: StateFlow<LibrarySearchUiState>; fun updateQuery(query: String); fun manualRefresh() }`

- [ ] **Step 1: 실패하는 테스트 작성**

`app/src/test/java/com/touktw/devtool/feature/librarysearch/LibrarySearchViewModelTest.kt`:

```kotlin
package com.touktw.devtool.feature.librarysearch

import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

@ExperimentalCoroutinesApi
class LibrarySearchViewModelTest {

    private val dispatcher = StandardTestDispatcher()
    private val repository = mockk<LibrarySearchRepository>()
    private val libraryEntity = LibraryEntity(LibrarySource.MAVEN_CENTRAL, "com.squareup.retrofit2", "retrofit", "2.11.0", 0L)

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        every { repository.networkError } returns MutableStateFlow(false)
    }

    @AfterEach
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `debounces query updates before calling the repository`() = runTest(dispatcher) {
        every { repository.search("retrofit") } returns flowOf(listOf(libraryEntity))
        val viewModel = LibrarySearchViewModel(repository, debounceMs = 400)

        viewModel.updateQuery("r")
        viewModel.updateQuery("re")
        viewModel.updateQuery("retrofit")
        dispatcher.scheduler.advanceUntilIdle()

        assertEquals(listOf(libraryEntity), viewModel.state.value.results)
        verify(exactly = 0) { repository.search("r") }
        verify(exactly = 0) { repository.search("re") }
        verify(exactly = 1) { repository.search("retrofit") }
    }

    @Test
    fun `blank query clears results without calling the repository`() = runTest(dispatcher) {
        val viewModel = LibrarySearchViewModel(repository, debounceMs = 400)

        viewModel.updateQuery("   ")
        dispatcher.scheduler.advanceUntilIdle()

        assertEquals(emptyList<LibraryEntity>(), viewModel.state.value.results)
        verify(exactly = 0) { repository.search(any()) }
    }

    @Test
    fun `reflects repository network error in state`() = runTest(dispatcher) {
        val networkError = MutableStateFlow(false)
        every { repository.networkError } returns networkError
        every { repository.search("retrofit") } returns flowOf(listOf(libraryEntity))
        val viewModel = LibrarySearchViewModel(repository, debounceMs = 400)

        viewModel.updateQuery("retrofit")
        dispatcher.scheduler.advanceUntilIdle()
        assertTrue(!viewModel.state.value.networkError)

        networkError.value = true
        dispatcher.scheduler.advanceUntilIdle()

        assertTrue(viewModel.state.value.networkError)
    }

    @Test
    fun `manualRefresh delegates to the repository`() = runTest(dispatcher) {
        coEvery { repository.refreshGoogleMavenIndex() } returns true
        val viewModel = LibrarySearchViewModel(repository, debounceMs = 400)

        viewModel.manualRefresh()
        dispatcher.scheduler.advanceUntilIdle()

        coVerify { repository.refreshGoogleMavenIndex() }
    }
}
```

- [ ] **Step 2: 테스트가 실패하는지 확인**

Run: `./gradlew testDebugUnitTest --tests "com.touktw.devtool.feature.librarysearch.LibrarySearchViewModelTest"`
Expected: FAIL — `LibrarySearchViewModel`/`LibrarySearchUiState`가 존재하지 않아 컴파일 실패.

- [ ] **Step 3: 구현 작성**

`app/src/main/java/com/touktw/devtool/feature/librarysearch/LibrarySearchViewModel.kt`:

```kotlin
package com.touktw.devtool.feature.librarysearch

import androidx.lifecycle.viewModelScope
import com.touktw.devtool.architecture.BaseViewModel
import com.touktw.devtool.support.CommonEvent
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch

data class LibrarySearchUiState(
    val query: String = "",
    val results: List<LibraryEntity> = emptyList(),
    val networkError: Boolean = false,
)

@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
class LibrarySearchViewModel(
    private val repository: LibrarySearchRepository,
    private val debounceMs: Long = 400,
) : BaseViewModel() {

    private val _state = MutableStateFlow(LibrarySearchUiState())
    val state: StateFlow<LibrarySearchUiState> = _state.asStateFlow()

    private val query = MutableStateFlow("")

    init {
        viewModelScope.launch {
            val results = query
                .debounce(debounceMs)
                .flatMapLatest { q ->
                    if (q.isBlank()) flowOf(emptyList()) else repository.search(q)
                }

            combine(results, repository.networkError) { list, hasError -> list to hasError }
                .collect { (list, hasError) ->
                    _state.update { copy(results = list, networkError = hasError) }
                }
        }
    }

    fun updateQuery(newQuery: String) {
        _state.update { copy(query = newQuery) }
        query.value = newQuery
    }

    fun manualRefresh() {
        viewModelScope.launch {
            val ok = repository.refreshGoogleMavenIndex()
            if (!ok) {
                CommonEvent.Error("Google Maven 인덱스 새로고침에 실패했습니다").send()
            }
        }
    }
}
```

- [ ] **Step 4: 테스트 통과 확인**

Run: `./gradlew testDebugUnitTest --tests "com.touktw.devtool.feature.librarysearch.LibrarySearchViewModelTest"`
Expected: PASS (4개 테스트 모두)

- [ ] **Step 5: 커밋**

```bash
git add app/src/main/java/com/touktw/devtool/feature/librarysearch/LibrarySearchViewModel.kt \
        app/src/test/java/com/touktw/devtool/feature/librarysearch/LibrarySearchViewModelTest.kt
git commit -m "Gradle 의존성 검색: ViewModel 추가 (디바운스 검색, 수동 새로고침)"
```

---

### Task 8: Screen + DI + 네비게이션 + 홈 화면 통합

**Files:**
- Create: `app/src/main/java/com/touktw/devtool/feature/librarysearch/LibrarySearchScreen.kt`
- Modify: `app/src/main/java/com/touktw/devtool/core/di/AppModule.kt`
- Modify: `app/src/main/java/com/touktw/devtool/core/ui/Navigation.kt`
- Modify: `app/src/main/java/com/touktw/devtool/feature/home/HomeScreen.kt`

**Interfaces:**
- Consumes: `LibrarySearchViewModel`(Task 7), `LibrarySearchRepository`/DAO들/API들(Task 3~6), `CommonContainer`, `CommonButton`(기존 `ui/components`)

이 태스크는 Compose UI + DI 배선이라 유닛 테스트가 없다(이 프로젝트는 Compose UI 테스트를 범위 밖으로 둠 — `docs/superpowers/specs/2026-08-07-android-developer-toolbox-design.md` 테스트 섹션 참고). 빌드 성공 + 수동 실행으로 검증한다.

- [ ] **Step 1: Screen 작성**

`app/src/main/java/com/touktw/devtool/feature/librarysearch/LibrarySearchScreen.kt`:

```kotlin
package com.touktw.devtool.feature.librarysearch

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.touktw.devtool.ui.components.CommonContainer
import kotlinx.coroutines.launch
import org.koin.androidx.compose.koinViewModel

private fun LibraryEntity.gradleCoordinate(): String = "implementation(\"$groupId:$artifactId:$latestVersion\")"

private fun LibrarySource.label(): String = when (this) {
    LibrarySource.MAVEN_CENTRAL -> "Maven Central"
    LibrarySource.GOOGLE_MAVEN -> "Google Maven"
}

@Composable
fun LibrarySearchScreen(viewModel: LibrarySearchViewModel = koinViewModel()) {
    val state by viewModel.state.collectAsState()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()

    CommonContainer(
        title = "라이브러리 검색",
        viewModel = viewModel,
        snackbarHostState = snackbarHostState,
    ) {
        Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = state.query,
                    onValueChange = viewModel::updateQuery,
                    label = { Text("라이브러리명 또는 group ID") },
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = viewModel::manualRefresh) {
                    Icon(Icons.Filled.Refresh, contentDescription = "Google Maven 인덱스 새로고침")
                }
            }

            if (state.networkError) {
                Text("네트워크 오류 - 캐시된 결과만 표시 중", modifier = Modifier.padding(vertical = 8.dp))
            }

            LazyColumn(modifier = Modifier.fillMaxSize()) {
                items(state.results, key = { "${it.source}:${it.groupId}:${it.artifactId}" }) { library ->
                    Card(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(library.source.label())
                                Text("${library.groupId}:${library.artifactId}")
                                Text(library.latestVersion)
                            }
                            IconButton(onClick = {
                                val clipboard =
                                    context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                clipboard.setPrimaryClip(
                                    ClipData.newPlainText("gradle dependency", library.gradleCoordinate())
                                )
                                coroutineScope.launch { snackbarHostState.showSnackbar("복사됨") }
                            }) {
                                Icon(Icons.Filled.ContentCopy, contentDescription = "클립보드 복사")
                            }
                        }
                    }
                }
            }
        }
    }
}
```

- [ ] **Step 2: DI 등록**

`app/src/main/java/com/touktw/devtool/core/di/AppModule.kt` 상단 import 블록에 추가:

```kotlin
import androidx.room.Room
import com.touktw.devtool.feature.librarysearch.GoogleMavenApi
import com.touktw.devtool.feature.librarysearch.LibrarySearchDatabase
import com.touktw.devtool.feature.librarysearch.LibrarySearchRepository
import com.touktw.devtool.feature.librarysearch.LibrarySearchViewModel
import com.touktw.devtool.feature.librarysearch.MavenCentralApi
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.json.Json
```

`appModule = module { ... }` 블록의 마지막 `viewModel { QuickLaunchViewModel(...) }` 다음, `// Each feature task appends ...` 주석 바로 앞에 추가:

```kotlin
    single {
        HttpClient(OkHttp) {
            install(ContentNegotiation) {
                json(Json { ignoreUnknownKeys = true })
            }
        }
    }
    single {
        Room.databaseBuilder(androidContext(), LibrarySearchDatabase::class.java, "library_search.db").build()
    }
    single { get<LibrarySearchDatabase>().libraryDao() }
    single { get<LibrarySearchDatabase>().googleMavenGroupDao() }
    single { get<LibrarySearchDatabase>().syncMetaDao() }
    single { MavenCentralApi(get()) }
    single { GoogleMavenApi(get()) }
    single { LibrarySearchRepository(get(), get(), get(), get(), get()) }
    viewModel { LibrarySearchViewModel(get()) }
```

- [ ] **Step 3: 네비게이션 등록**

`app/src/main/java/com/touktw/devtool/core/ui/Navigation.kt`에 import 추가:

```kotlin
import com.touktw.devtool.feature.librarysearch.LibrarySearchScreen
```

`LogcatKey` 선언 다음 줄에 추가:

```kotlin
@Serializable
data object LibrarySearchKey : NavKey
```

`entry<LogcatKey> { LogcatScreen() }` 다음 줄에 추가:

```kotlin
            entry<LibrarySearchKey> { LibrarySearchScreen() }
```

- [ ] **Step 4: 홈 화면 타일 추가**

`app/src/main/java/com/touktw/devtool/feature/home/HomeScreen.kt`에 import 추가:

```kotlin
import com.touktw.devtool.core.ui.LibrarySearchKey
```

`defaultHomeTools` 리스트의 마지막 항목(`quick_launch`) 다음 줄에 추가:

```kotlin
    HomeTool("library_search", "라이브러리 검색", LibrarySearchKey),
```

- [ ] **Step 5: 전체 빌드 및 테스트 확인**

Run: `./gradlew :app:assembleDebug :app:testDebugUnitTest`
Expected: BUILD SUCCESSFUL, 모든 유닛 테스트 PASS.

- [ ] **Step 6: 수동 실행 확인**

기기/에뮬레이터에 설치 후: 홈 화면에 "라이브러리 검색" 타일이 보이는지, 탭하면 검색 화면으로 이동하는지, "retrofit" 입력 후 잠깐 기다리면 Maven Central 결과가 뜨는지, "activity" 입력 시 Google Maven(androidx) 결과가 섞여 뜨는지, 복사 버튼을 누르면 스낵바 "복사됨"이 뜨고 클립보드에 `implementation("...")` 형식으로 붙여넣어지는지, 기기 네트워크를 끈 상태로 재실행해도 이전 검색 결과가 캐시에서 그대로 보이는지 확인한다.

- [ ] **Step 7: 커밋**

```bash
git add app/src/main/java/com/touktw/devtool/feature/librarysearch/LibrarySearchScreen.kt \
        app/src/main/java/com/touktw/devtool/core/di/AppModule.kt \
        app/src/main/java/com/touktw/devtool/core/ui/Navigation.kt \
        app/src/main/java/com/touktw/devtool/feature/home/HomeScreen.kt
git commit -m "Gradle 의존성 검색: 화면/DI/네비게이션/홈 통합"
```
