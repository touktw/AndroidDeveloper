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

    /** [escapedQuery]는 [escapeLikeArgument]를 거친 값이어야 한다. */
    @Query(
        "SELECT * FROM google_maven_group WHERE groupId LIKE '%' || :escapedQuery || '%' ESCAPE '\\' " +
            "AND (artifactsIndexedAt IS NULL OR artifactsIndexedAt < :staleBefore) LIMIT :limit"
    )
    suspend fun findGroupsNeedingIndex(
        escapedQuery: String,
        staleBefore: Long,
        limit: Int,
    ): List<GoogleMavenGroupEntity>

    @Query("UPDATE google_maven_group SET artifactsIndexedAt = :now WHERE groupId = :groupId")
    suspend fun markIndexed(groupId: String, now: Long)
}
