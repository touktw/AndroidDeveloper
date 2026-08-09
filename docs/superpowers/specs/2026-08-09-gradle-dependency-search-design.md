# Gradle 의존성 검색 도구 설계 스펙

이슈 #12. Maven Central/Google Maven에서 라이브러리 최신 버전과 Gradle 좌표를 검색해
클립보드로 복사할 수 있는 도구를 추가한다. 이 앱의 첫 네트워크 호출 기능이자 첫 Room
도입 기능이다.

## 목표

- 라이브러리명/그룹으로 Maven Central과 Google Maven을 함께 검색한다.
- 각 결과의 최신 버전과 Kotlin DSL Gradle 좌표(`implementation("group:artifact:version")`)를
  보여주고 클립보드로 복사한다.
- 화면은 항상 Room(로컬 캐시)만 관찰한다 — 네트워크 응답을 화면에 직접 그리지 않고, Room에
  upsert된 결과가 Flow로 재방출되며 갱신되는 offline-first 구조.

## 아키텍처

새 `feature/librarysearch` 패키지. 기존 feature 패턴(Provider/Repository 인터페이스 +
Android 구현체 + ViewModel + Screen)을 따르되, 이 기능만을 위한 Room DB를 feature 패키지
안에 둔다(다른 feature가 영속화가 필요해지면 그때 `core/db`로 승격 — YAGNI).

### 데이터 흐름

```
[검색어 입력, 400ms 디바운스]
        │
        ▼
LibrarySearchViewModel.updateQuery()
        │  flatMapLatest
        ▼
LibrarySearchRepository.search(query): Flow<List<LibraryEntity>>
        │
        ├─ Flow 자체는 LibraryDao.search(query)를 그대로 반환 (Room Flow)
        └─ onStart { }에서 백그라운드로:
              ├─ ensureGoogleMavenMasterIndex()  — TTL 24h 지나면 master-index.xml 재수집
              ├─ refreshMavenCentral(query)      — 항상 네트워크 호출, 실패는 흡수
              └─ refreshGoogleMavenGroups(query)  — 캐시된 group 중 query와 매칭되는
                                                     상위 5개만 group-index.xml lazy fetch
        │
        ▼  (upsert되는 순간 Room Flow가 재방출)
화면은 LibraryEntity 리스트만 observe
```

### Entities

```kotlin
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
    val artifactsIndexedAt: Long?,   // null이면 아직 group-index.xml을 가져온 적 없음
)

@Entity(tableName = "sync_meta")
data class SyncMetaEntity(
    @PrimaryKey val key: String,     // "google_maven_master_index" 등
    val syncedAt: Long,
)
```

Maven Central과 Google Maven 검색 결과를 `LibraryEntity` 하나에 통합해 DAO/쿼리를
하나로 유지한다. `GoogleMavenGroupEntity`는 master-index.xml로 채워지는 전체 group
목록이며, `artifactsIndexedAt`으로 "이 group의 artifact들을 아직 안 가져왔음/오래됨"을
추적해 lazy fetch 대상을 고른다.

### DAO

```kotlin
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

@Dao
interface GoogleMavenGroupDao {
    @Upsert
    suspend fun upsertAll(groups: List<GoogleMavenGroupEntity>)

    @Query(
        "SELECT * FROM google_maven_group WHERE groupId LIKE '%' || :query || '%' " +
            "AND (artifactsIndexedAt IS NULL OR artifactsIndexedAt < :staleBefore) LIMIT :limit"
    )
    suspend fun findGroupsNeedingIndex(query: String, staleBefore: Long, limit: Int = 5): List<GoogleMavenGroupEntity>

    @Query("UPDATE google_maven_group SET artifactsIndexedAt = :now WHERE groupId = :groupId")
    suspend fun markIndexed(groupId: String, now: Long)

    @Query("SELECT COUNT(*) FROM google_maven_group")
    suspend fun count(): Int
}

@Dao
interface SyncMetaDao {
    @Query("SELECT syncedAt FROM sync_meta WHERE key = :key")
    suspend fun syncedAt(key: String): Long?

    @Upsert
    suspend fun upsert(meta: SyncMetaEntity)
}
```

`findGroupsNeedingIndex`의 `LIMIT 5`: 검색어가 넓으면(예: "android") 매칭 group이
수백 개일 수 있어 한 디바운스 사이클에 최대 5개 group-index.xml만 fetch한다. 사용자가
계속 타이핑해 검색어를 좁히거나, 같은 검색어를 유지한 채 재검색하면 다음 사이클에서
나머지 group이 점진적으로 채워진다.

### AppDatabase

```kotlin
@Database(
    entities = [LibraryEntity::class, GoogleMavenGroupEntity::class, SyncMetaEntity::class],
    version = 1,
)
abstract class LibrarySearchDatabase : RoomDatabase() {
    abstract fun libraryDao(): LibraryDao
    abstract fun googleMavenGroupDao(): GoogleMavenGroupDao
    abstract fun syncMetaDao(): SyncMetaDao
}
```

### MavenCentralApi

```kotlin
@Serializable
data class SolrResponse(val response: SolrResponseBody)

@Serializable
data class SolrResponseBody(val docs: List<SolrDoc>)

@Serializable
data class SolrDoc(val g: String, val a: String, val latestVersion: String)

class MavenCentralApi(private val client: HttpClient) {
    suspend fun search(query: String): List<SolrDoc> =
        client.get("https://search.maven.org/solrsearch/select") {
            parameter("q", query)
            parameter("rows", 20)
            parameter("wt", "json")
        }.body<SolrResponse>().response.docs
}
```

실패 시 예외는 이 레이어에서 잡지 않고 `LibrarySearchRepository`에서 흡수한다(호출부가
"네트워크 실패 시 캐시 유지" 정책을 갖도록 일원화).

### GoogleMavenApi

```kotlin
class GoogleMavenApi(private val client: HttpClient) {
    suspend fun fetchMasterIndex(): List<String> {
        val xml = client.get("https://dl.google.com/dl/android/maven2/master-index.xml").bodyAsText()
        return parseMasterIndex(xml)
    }

    suspend fun fetchGroupIndex(groupId: String): Map<String, List<String>> {
        val path = groupId.replace('.', '/')
        val xml = client.get("https://dl.google.com/dl/android/maven2/$path/group-index.xml").bodyAsText()
        return parseGroupIndex(xml)
    }
}

// 순수 함수로 분리 - 문자열 in/out이라 플랫폼 의존 없이 유닛 테스트 가능
// (logcat feature의 parseLogcatLine()과 동일한 패턴)
fun parseMasterIndex(xml: String): List<String>
fun parseGroupIndex(xml: String): Map<String, List<String>>   // artifactId -> 원본 버전 목록(정렬 안 됨)
```

XML 파싱은 `android.util.Xml`(XmlPullParser)로 구현한다. Ktor는 XML content
negotiation을 지원하지 않으므로 `bodyAsText()`로 원문을 받아 직접 파싱한다.

### 버전 비교기

```kotlin
object VersionComparator : Comparator<String> {
    // 세그먼트를 숫자/비숫자로 나눠 숫자는 수치 비교, 비숫자는 사전식 비교.
    // "1.2.3" < "1.10.0", "1.0.0-alpha01" < "1.0.0" 케이스를 다룬다.
}

fun latestOf(versions: List<String>): String = versions.maxWith(VersionComparator)
```

### LibrarySearchRepository

```kotlin
class LibrarySearchRepository(
    private val mavenCentralApi: MavenCentralApi,
    private val googleMavenApi: GoogleMavenApi,
    private val libraryDao: LibraryDao,
    private val groupDao: GoogleMavenGroupDao,
    private val syncMetaDao: SyncMetaDao,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    fun search(query: String): Flow<List<LibraryEntity>> =
        libraryDao.search(query).onStart {
            ensureGoogleMavenMasterIndex()
            refreshMavenCentral(query)
            refreshGoogleMavenGroups(query)
        }

    suspend fun refreshGoogleMavenIndex(force: Boolean = true) { /* TTL 무시하고 master-index 재수집 */ }

    private suspend fun ensureGoogleMavenMasterIndex() { /* syncMetaDao로 24h TTL 체크 후 stale이면 재수집 */ }
    private suspend fun refreshMavenCentral(query: String) { /* runCatching { mavenCentralApi.search(query) } 후 upsert */ }
    private suspend fun refreshGoogleMavenGroups(query: String) {
        /* findGroupsNeedingIndex(query, ..., limit=5) 순회 → googleMavenApi.fetchGroupIndex(groupId)로
           artifactId -> 버전 목록을 받아 artifactId별 latestOf(versions)를 계산해 LibraryEntity로
           upsert, 완료 후 markIndexed(groupId, now) */
    }
}
```

**검색 트리거**: `libraryDao.search(query)`가 Flow이므로, `onStart`에서 네트워크
리프레시가 완료돼 Room에 upsert되는 순간 같은 Flow가 자동 재방출된다(Room Flow의 표준
invalidation 동작). 별도의 "새로고침 후 다시 읽기" 코드가 필요 없다.

### LibrarySearchViewModel

```kotlin
data class LibrarySearchUiState(
    val query: String = "",
    val results: List<LibraryEntity> = emptyList(),
    val networkError: Boolean = false,   // soft error 배지용, 리스트는 계속 표시
)

class LibrarySearchViewModel(
    private val repository: LibrarySearchRepository,
) : BaseViewModel() {
    // query StateFlow를 400ms 디바운스 후 flatMapLatest { repository.search(it) }로 구독
    fun updateQuery(query: String)
    fun manualRefresh()   // repository.refreshGoogleMavenIndex(force = true)
}
```

### LibrarySearchScreen

- 상단바: 제목 + 수동 새로고침 `IconButton`
- 검색 `TextField`
- `networkError`일 때 상단에 "네트워크 오류 - 캐시된 결과만 표시 중" 배지 (크래시 없이 우아하게 저하 — 기존 앱 원칙과 동일)
- `LazyColumn`: 각 row = 출처 칩(Maven Central/Google Maven) + `groupId:artifactId` + `latestVersion` + 복사 `IconButton`
  - 복사 버튼 클릭 시 `implementation("groupId:artifactId:latestVersion")`을 클립보드에 복사하고 Snackbar("복사됨") 표시

## 네비게이션 & 홈 화면

- `Navigation.kt`에 `LibrarySearchKey : NavKey` 추가, `entry<LibrarySearchKey> { LibrarySearchScreen() }` 등록
- `HomeScreen.kt`의 `defaultHomeTools`에 `HomeTool("library_search", "라이브러리 검색", LibrarySearchKey)` 추가

## DI (AppModule.kt)

```kotlin
single {
    HttpClient(OkHttp) {
        install(ContentNegotiation) { json() }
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

## 매니페스트

`<uses-permission android:name="android.permission.INTERNET" />` 추가 — 이 앱의 첫
네트워크 기능이라 지금까지는 선언된 적이 없었다.

## 신규 Gradle 의존성

- Room: `androidx.room:room-runtime`, `androidx.room:room-ktx` + KSP 컴파일러 플러그인(`com.google.devtools.ksp`)
- Ktor: `io.ktor:ktor-client-core`, `io.ktor:ktor-client-okhttp`(엔진), `io.ktor:ktor-client-content-negotiation`, `io.ktor:ktor-serialization-kotlinx-json`

## 테스트

- `parseMasterIndex`/`parseGroupIndex`: 정상 XML 픽스처, 빈 마스터 인덱스, 빈 group
- `VersionComparator`/`latestOf`: 프리릴리즈 태그, 자릿수 차이("1.2" vs "1.10"), 동일 버전
- `SolrDoc` 역직렬화: 정상 응답, 필드 누락 시 동작
- `LibrarySearchRepository`: 가짜 API/DAO로 TTL 만료 판단, group 후보 `LIMIT` 동작, 네트워크 실패 시 예외 흡수 후 캐시 유지 검증
- `LibrarySearchViewModel`: 디바운스, 수동 새로고침 액션 호출

## 범위에서 제외한 것

- 버전 이력(과거 버전 목록) 화면: 이슈 AC에 없음 — 최신 버전만 표시
- Groovy DSL 좌표 형식 토글: 이 프로젝트가 Kotlin DSL만 쓰므로 제외
- Google Maven 전체 group을 한 번에 프리페치: 네트워크/저장공간 낭비라 lazy + TTL로 제한
- 검색 기록/즐겨찾기: 이슈 AC에 없음
