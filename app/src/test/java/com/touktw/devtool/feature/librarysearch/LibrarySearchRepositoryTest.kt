package com.touktw.devtool.feature.librarysearch

import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

@ExperimentalCoroutinesApi
class LibrarySearchRepositoryTest {

    // Repository의 ioDispatcher로도 넘겨서, 네트워크/파싱 구간까지 전부 가상 시간 위에
    // 남도록 한다(LogcatViewModelTest와 동일한 패턴).
    private val dispatcher = StandardTestDispatcher()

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
        ioDispatcher = dispatcher,
        clock = { now },
    )

    /**
     * search()는 DAO Flow 방출과 네트워크 갱신을 **동시에** 진행하므로, 첫 방출만 받고
     * 끊으면(`first()`) 갱신 코루틴이 취소된다. 그래서 별도 job으로 수집한 뒤
     * [advanceUntilIdle]로 갱신까지 끝난 것을 보장하고 나서 검증한다.
     */
    private fun TestScope.collectSearch(
        repository: LibrarySearchRepository,
        query: String,
    ): List<List<LibraryEntity>> {
        val emissions = mutableListOf<List<LibraryEntity>>()
        val job = launch { repository.search(query).toList(emissions) }
        advanceUntilIdle()
        job.cancel()
        return emissions
    }

    @Test
    fun `search upserts maven central results and returns the dao flow`() = runTest(dispatcher) {
        coEvery { syncMetaDao.syncedAt(any()) } returns 1_000_000L // 캐시가 신선해 master-index 재수집 스킵
        coEvery { mavenCentralApi.search("retrofit") } returns listOf(SolrDoc("com.squareup.retrofit2", "retrofit", "2.11.0"))
        coEvery { groupDao.findGroupsNeedingIndex(any(), any(), any()) } returns emptyList()
        coEvery { libraryDao.search("retrofit") } returns flowOf(
            listOf(LibraryEntity(LibrarySource.MAVEN_CENTRAL, "com.squareup.retrofit2", "retrofit", "2.11.0", 1_000_000L))
        )

        val emissions = collectSearch(repository(), "retrofit")

        assertEquals(1, emissions.single().size)
        coVerify {
            libraryDao.upsertAll(
                listOf(LibraryEntity(LibrarySource.MAVEN_CENTRAL, "com.squareup.retrofit2", "retrofit", "2.11.0", 1_000_000L))
            )
        }
    }

    @Test
    fun `search emits cached results without waiting for the network refresh`() = runTest(dispatcher) {
        val cached = LibraryEntity(LibrarySource.MAVEN_CENTRAL, "g", "a", "1.0.0", 0L)
        val networkGate = CompletableDeferred<Unit>()
        coEvery { syncMetaDao.syncedAt(any()) } returns 1_000_000L
        coEvery { mavenCentralApi.search(any()) } coAnswers {
            networkGate.await() // 응답이 오지 않는 느린 네트워크를 흉내낸다
            emptyList()
        }
        coEvery { groupDao.findGroupsNeedingIndex(any(), any(), any()) } returns emptyList()
        // Room Flow처럼 스스로 완료되지 않는 Flow
        coEvery { libraryDao.search(any()) } returns MutableStateFlow(listOf(cached))

        val emissions = mutableListOf<List<LibraryEntity>>()
        val job = launch { repository().search("retrofit").toList(emissions) }
        advanceUntilIdle()

        // 네트워크가 아직 응답하지 않았는데도 캐시된 결과는 이미 노출된다.
        assertEquals(listOf(listOf(cached)), emissions)
        coVerify(exactly = 0) { libraryDao.upsertAll(any()) }

        networkGate.complete(Unit)
        advanceUntilIdle()
        coVerify(exactly = 1) { libraryDao.upsertAll(emptyList()) }
        job.cancel()
    }

    @Test
    fun `search refreshes the master index when the cached copy is stale`() = runTest(dispatcher) {
        val now = 1_000_000L
        coEvery { syncMetaDao.syncedAt(any()) } returns null // 캐시 없음 -> 항상 stale
        coEvery { googleMavenApi.fetchMasterIndex() } returns listOf("androidx.activity")
        coEvery { mavenCentralApi.search(any()) } returns emptyList()
        coEvery { groupDao.findGroupsNeedingIndex(any(), any(), any()) } returns emptyList()
        coEvery { libraryDao.search(any()) } returns flowOf(emptyList())

        collectSearch(repository(now), "androidx")

        coVerify { groupDao.insertNew(listOf(GoogleMavenGroupEntity("androidx.activity", null))) }
        coVerify { syncMetaDao.upsert(SyncMetaEntity("google_maven_master_index", now)) }
    }

    @Test
    fun `search does not refetch the master index within the ttl`() = runTest(dispatcher) {
        val now = 1_000_000L
        coEvery { syncMetaDao.syncedAt(any()) } returns now - 1_000L // 1초 전 동기화 -> TTL(24h) 이내
        coEvery { mavenCentralApi.search(any()) } returns emptyList()
        coEvery { groupDao.findGroupsNeedingIndex(any(), any(), any()) } returns emptyList()
        coEvery { libraryDao.search(any()) } returns flowOf(emptyList())

        collectSearch(repository(now), "androidx")

        coVerify(exactly = 0) { googleMavenApi.fetchMasterIndex() }
    }

    @Test
    fun `an empty master index is treated as a failure and does not mark the sync as fresh`() = runTest(dispatcher) {
        val now = 1_000_000L
        coEvery { syncMetaDao.syncedAt(any()) } returns null
        coEvery { googleMavenApi.fetchMasterIndex() } returns emptyList() // 오류 페이지 등으로 파싱 결과가 빔
        coEvery { mavenCentralApi.search(any()) } returns emptyList()
        coEvery { groupDao.findGroupsNeedingIndex(any(), any(), any()) } returns emptyList()
        coEvery { libraryDao.search(any()) } returns flowOf(emptyList())

        val repo = repository(now)
        collectSearch(repo, "androidx")

        coVerify(exactly = 0) { syncMetaDao.upsert(any()) } // TTL 마커를 남기지 않아 다음 검색에서 재시도된다
        coVerify(exactly = 0) { groupDao.insertNew(any()) }
        assertTrue(repo.networkError.value)
    }

    @Test
    fun `search fetches at most the given limit of stale google maven groups and upserts their latest versions`() = runTest(dispatcher) {
        val now = 1_000_000L
        coEvery { syncMetaDao.syncedAt(any()) } returns now
        coEvery { mavenCentralApi.search(any()) } returns emptyList()
        coEvery { groupDao.findGroupsNeedingIndex("activity", now - GROUP_INDEX_TTL_MS, GROUP_FETCH_LIMIT) } returns
            listOf(GoogleMavenGroupEntity("androidx.activity", null))
        coEvery { googleMavenApi.fetchGroupIndex("androidx.activity") } returns
            mapOf("activity" to listOf("1.7.0", "1.9.0", "1.8.0"))
        coEvery { libraryDao.search(any()) } returns flowOf(emptyList())

        collectSearch(repository(now), "activity")

        coVerify {
            libraryDao.upsertAll(
                listOf(LibraryEntity(LibrarySource.GOOGLE_MAVEN, "androidx.activity", "activity", "1.9.0", now))
            )
        }
        coVerify { groupDao.markIndexed("androidx.activity", now) }
    }

    @Test
    fun `like wildcards typed by the user are escaped before being bound to the dao queries`() = runTest(dispatcher) {
        val now = 1_000_000L
        coEvery { syncMetaDao.syncedAt(any()) } returns now
        coEvery { mavenCentralApi.search(any()) } returns emptyList()
        coEvery { groupDao.findGroupsNeedingIndex(any(), any(), any()) } returns emptyList()
        coEvery { libraryDao.search(any()) } returns flowOf(emptyList())

        collectSearch(repository(now), "a_b%c")

        coVerify { libraryDao.search("a\\_b\\%c") }
        coVerify { groupDao.findGroupsNeedingIndex("a\\_b\\%c", any(), any()) }
    }

    @Test
    fun `network failure is absorbed and reported via networkError, cached results still returned`() = runTest(dispatcher) {
        coEvery { syncMetaDao.syncedAt(any()) } returns 1_000_000L
        coEvery { mavenCentralApi.search(any()) } throws RuntimeException("no network")
        coEvery { groupDao.findGroupsNeedingIndex(any(), any(), any()) } returns emptyList()
        coEvery { libraryDao.search(any()) } returns flowOf(
            listOf(LibraryEntity(LibrarySource.MAVEN_CENTRAL, "g", "a", "1.0.0", 0L))
        )

        val repo = repository()
        val emissions = collectSearch(repo, "retrofit")

        assertEquals(1, emissions.single().size) // 캐시된 결과는 그대로 노출됨
        assertTrue(repo.networkError.value)
    }

    @Test
    fun `networkError is false after a fully successful search`() = runTest(dispatcher) {
        coEvery { syncMetaDao.syncedAt(any()) } returns 1_000_000L
        coEvery { mavenCentralApi.search(any()) } returns emptyList()
        coEvery { groupDao.findGroupsNeedingIndex(any(), any(), any()) } returns emptyList()
        coEvery { libraryDao.search(any()) } returns flowOf(emptyList())

        val repo = repository()
        collectSearch(repo, "retrofit")

        assertFalse(repo.networkError.value)
    }

    @Test
    fun `cancelling a search does not report a network error`() = runTest(dispatcher) {
        val networkGate = CompletableDeferred<Unit>()
        coEvery { syncMetaDao.syncedAt(any()) } returns 1_000_000L
        coEvery { mavenCentralApi.search(any()) } coAnswers {
            networkGate.await() // 사용자가 계속 타이핑하는 동안 아직 진행 중인 요청
            emptyList()
        }
        coEvery { groupDao.findGroupsNeedingIndex(any(), any(), any()) } returns emptyList()
        coEvery { libraryDao.search(any()) } returns MutableStateFlow(emptyList())

        val repo = repository()
        val job = launch { repo.search("retro").toList(mutableListOf()) }
        advanceUntilIdle()

        // flatMapLatest가 오래된 쿼리를 취소하는 상황
        job.cancel()
        advanceUntilIdle()

        assertFalse(repo.networkError.value) // 취소는 실패가 아니다
    }

    @Test
    fun `refreshGoogleMavenIndex forces a master index refetch regardless of ttl`() = runTest(dispatcher) {
        val now = 1_000_000L
        coEvery { syncMetaDao.syncedAt(any()) } returns now - 1_000L // TTL 이내라도
        coEvery { googleMavenApi.fetchMasterIndex() } returns listOf("androidx.activity")

        val repo = repository(now)
        val ok = repo.refreshGoogleMavenIndex()

        assertTrue(ok)
        coVerify { googleMavenApi.fetchMasterIndex() }
        assertFalse(repo.networkError.value)
    }

    @Test
    fun `a successful manual refresh clears a previously reported network error`() = runTest(dispatcher) {
        val now = 1_000_000L
        coEvery { syncMetaDao.syncedAt(any()) } returns null
        coEvery { mavenCentralApi.search(any()) } throws RuntimeException("no network")
        coEvery { groupDao.findGroupsNeedingIndex(any(), any(), any()) } returns emptyList()
        coEvery { libraryDao.search(any()) } returns flowOf(emptyList())
        coEvery { googleMavenApi.fetchMasterIndex() } returns listOf("androidx.activity")

        val repo = repository(now)
        collectSearch(repo, "retrofit")
        assertTrue(repo.networkError.value)

        assertTrue(repo.refreshGoogleMavenIndex())
        assertFalse(repo.networkError.value)
    }

    @Test
    fun `a syncMetaDao read failure is absorbed and reported via networkError, cached results still returned`() = runTest(dispatcher) {
        coEvery { syncMetaDao.syncedAt(any()) } throws RuntimeException("db error")
        coEvery { mavenCentralApi.search(any()) } returns emptyList()
        coEvery { groupDao.findGroupsNeedingIndex(any(), any(), any()) } returns emptyList()
        coEvery { libraryDao.search(any()) } returns flowOf(
            listOf(LibraryEntity(LibrarySource.MAVEN_CENTRAL, "g", "a", "1.0.0", 0L))
        )

        val repo = repository()
        val emissions = collectSearch(repo, "retrofit")

        assertEquals(1, emissions.single().size) // 캐시된 결과는 그대로 노출됨
        assertTrue(repo.networkError.value)
    }

    @Test
    fun `a groupDao findGroupsNeedingIndex failure is absorbed and reported via networkError, cached results still returned`() = runTest(dispatcher) {
        coEvery { syncMetaDao.syncedAt(any()) } returns 1_000_000L
        coEvery { mavenCentralApi.search(any()) } returns emptyList()
        coEvery { groupDao.findGroupsNeedingIndex(any(), any(), any()) } throws RuntimeException("db error")
        coEvery { libraryDao.search(any()) } returns flowOf(
            listOf(LibraryEntity(LibrarySource.MAVEN_CENTRAL, "g", "a", "1.0.0", 0L))
        )

        val repo = repository()
        val emissions = collectSearch(repo, "retrofit")

        assertEquals(1, emissions.single().size) // 캐시된 결과는 그대로 노출됨
        assertTrue(repo.networkError.value)
    }
}
