package com.mediaflow.data.local.database

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import com.mediaflow.data.local.dao.CacheDao
import com.mediaflow.data.local.dao.MediaDao
import com.mediaflow.data.local.dao.PlaylistDao
import com.mediaflow.data.local.entity.CacheEntry
import com.mediaflow.data.local.entity.MediaEntity
import com.mediaflow.data.local.entity.PlaylistEntity
import com.mediaflow.data.local.entity.PlaylistItemEntity

@Database(
    entities = [
        MediaEntity::class,
        PlaylistEntity::class,
        PlaylistItemEntity::class,
        CacheEntry::class,
    ],
    version = 1,
    exportSchema = true,
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun mediaDao(): MediaDao
    abstract fun playlistDao(): PlaylistDao
    abstract fun cacheDao(): CacheDao
}
