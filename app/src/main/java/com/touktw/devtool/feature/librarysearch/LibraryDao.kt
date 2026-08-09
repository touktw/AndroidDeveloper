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
