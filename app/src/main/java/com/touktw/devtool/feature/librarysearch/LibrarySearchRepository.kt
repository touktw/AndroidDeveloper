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
        return runCatching {
            if (!force) {
                val syncedAt = syncMetaDao.syncedAt(MASTER_INDEX_KEY)
                if (syncedAt != null && now - syncedAt < MASTER_INDEX_TTL_MS) return@runCatching
            }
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
        val candidates = runCatching {
            groupDao.findGroupsNeedingIndex(query, now - GROUP_INDEX_TTL_MS, GROUP_FETCH_LIMIT)
        }.logOnFailure("Google Maven group 후보 조회 실패: query=$query").getOrNull()
            ?: return false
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
