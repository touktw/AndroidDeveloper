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
