package com.touktw.devtool.feature.librarysearch

import com.touktw.devtool.core.util.logOnFailure
import com.touktw.devtool.core.util.runCatchingCancellable
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val _networkError = MutableStateFlow(false)
    val networkError: StateFlow<Boolean> = _networkError.asStateFlow()

    /**
     * Room을 single source of truth로 두고, 이미 캐시된 결과를 **즉시** 흘려보내면서
     * 네트워크 갱신은 그와 동시에 백그라운드로 진행한다.
     *
     * `onStart`를 쓰면 그 블록이 끝날 때까지 업스트림 수집 자체가 시작되지 않아,
     * 느린 네트워크에서 이미 DB에 있는 결과조차 수십 초 뒤에야 보인다. 그래서
     * [channelFlow] 안에서 갱신 작업을 별도 코루틴으로 띄우고, DAO Flow는 곧바로
     * 수집해 그대로 내려보낸다. 갱신 결과는 Room upsert를 통해 다시 이 Flow로 들어온다.
     */
    fun search(query: String): Flow<List<LibraryEntity>> = channelFlow {
        launch { refreshAll(query) }
        libraryDao.search(query.escapeLikeArgument()).collect { send(it) }
        // DAO Flow가 (테스트의 유한 Flow처럼) 먼저 끝나더라도 갱신 코루틴이 끝날 때까지
        // channelFlow 스코프가 유지되므로 갱신이 중간에 잘리지 않는다.
    }

    suspend fun refreshGoogleMavenIndex(): Boolean =
        withContext(ioDispatcher) { ensureGoogleMavenMasterIndex(force = true) }
            .also { ok -> _networkError.value = !ok }

    private suspend fun refreshAll(query: String) = withContext(ioDispatcher) {
        val masterOk = ensureGoogleMavenMasterIndex(force = false)
        val centralOk = refreshMavenCentral(query)
        val groupsOk = refreshGoogleMavenGroups(query)
        _networkError.value = !(masterOk && centralOk && groupsOk)
    }

    private suspend fun ensureGoogleMavenMasterIndex(force: Boolean): Boolean {
        val now = clock()
        return runCatchingCancellable {
            if (!force) {
                val syncedAt = syncMetaDao.syncedAt(MASTER_INDEX_KEY)
                if (syncedAt != null && now - syncedAt < MASTER_INDEX_TTL_MS) return@runCatchingCancellable
            }
            val groupIds = googleMavenApi.fetchMasterIndex()
            // master-index가 비어 있는 건 정상 응답일 수 없다(CDN 오류 페이지나 파싱 실패).
            // 여기서 실패로 끊지 않으면 아무것도 저장하지 않은 채 "방금 동기화함" 마커만
            // 남아 TTL(24h) 동안 Google Maven 결과가 통째로 사라진다.
            check(groupIds.isNotEmpty()) { "master-index 응답이 비어 있음" }
            groupDao.insertNew(groupIds.map { GoogleMavenGroupEntity(it, artifactsIndexedAt = null) })
            syncMetaDao.upsert(SyncMetaEntity(MASTER_INDEX_KEY, now))
        }.logOnFailure("Google Maven master-index 갱신 실패").isSuccess
    }

    private suspend fun refreshMavenCentral(query: String): Boolean = runCatchingCancellable {
        val now = clock()
        val docs = mavenCentralApi.search(query)
        val entities = docs.map { doc ->
            LibraryEntity(LibrarySource.MAVEN_CENTRAL, doc.g, doc.a, doc.latestVersion, now)
        }
        libraryDao.upsertAll(entities)
    }.logOnFailure("Maven Central 검색 실패: query=$query").isSuccess

    private suspend fun refreshGoogleMavenGroups(query: String): Boolean {
        val now = clock()
        val candidates = runCatchingCancellable {
            groupDao.findGroupsNeedingIndex(query.escapeLikeArgument(), now - GROUP_INDEX_TTL_MS, GROUP_FETCH_LIMIT)
        }.logOnFailure("Google Maven group 후보 조회 실패: query=$query").getOrNull()
            ?: return false
        var allOk = true
        for (group in candidates) {
            val ok = runCatchingCancellable {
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
