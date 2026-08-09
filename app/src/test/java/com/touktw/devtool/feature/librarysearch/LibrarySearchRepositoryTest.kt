package com.touktw.devtool.feature.librarysearch

import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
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
        val first = results.first()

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

        repository(now).search("androidx").first()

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

        repository(now).search("androidx").first()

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

        repository(now).search("activity").first()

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
        val first = repo.search("retrofit").first()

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
        repo.search("retrofit").first()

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

    @Test
    fun `a syncMetaDao read failure is absorbed and reported via networkError, cached results still returned`() = runTest {
        coEvery { syncMetaDao.syncedAt(any()) } throws RuntimeException("db error")
        coEvery { mavenCentralApi.search(any()) } returns emptyList()
        coEvery { groupDao.findGroupsNeedingIndex(any(), any(), any()) } returns emptyList()
        coEvery { libraryDao.search(any()) } returns flowOf(
            listOf(LibraryEntity(LibrarySource.MAVEN_CENTRAL, "g", "a", "1.0.0", 0L))
        )

        val repo = repository()
        val first = repo.search("retrofit").first()

        assertEquals(1, first.size) // 캐시된 결과는 그대로 노출됨
        assertTrue(repo.networkError.value)
    }

    @Test
    fun `a groupDao findGroupsNeedingIndex failure is absorbed and reported via networkError, cached results still returned`() = runTest {
        coEvery { syncMetaDao.syncedAt(any()) } returns 1_000_000L
        coEvery { mavenCentralApi.search(any()) } returns emptyList()
        coEvery { groupDao.findGroupsNeedingIndex(any(), any(), any()) } throws RuntimeException("db error")
        coEvery { libraryDao.search(any()) } returns flowOf(
            listOf(LibraryEntity(LibrarySource.MAVEN_CENTRAL, "g", "a", "1.0.0", 0L))
        )

        val repo = repository()
        val first = repo.search("retrofit").first()

        assertEquals(1, first.size) // 캐시된 결과는 그대로 노출됨
        assertTrue(repo.networkError.value)
    }
}
