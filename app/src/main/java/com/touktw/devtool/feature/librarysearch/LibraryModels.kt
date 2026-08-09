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
