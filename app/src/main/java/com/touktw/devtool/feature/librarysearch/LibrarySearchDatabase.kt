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
