package com.mediaflow.data.local.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.mediaflow.data.local.entity.CacheEntry
import kotlinx.coroutines.flow.Flow

@Dao
interface CacheDao {

    @Upsert
    suspend fun insert(entry: CacheEntry)

    @Query("SELECT * FROM cache_entries WHERE media_id = :mediaId")
    suspend fun getByMediaId(mediaId: String): CacheEntry?

    @Query("DELETE FROM cache_entries WHERE expires_at < :before")
    suspend fun deleteExpired(before: Long)

    @Query("SELECT COALESCE(SUM(size_bytes), 0) FROM cache_entries")
    suspend fun getTotalSize(): Long

    @Query("SELECT * FROM cache_entries ORDER BY (SELECT last_played_at FROM media_items WHERE id = media_id) ASC LIMIT 1")
    suspend fun getLruEntry(): CacheEntry?

    @Query("SELECT * FROM cache_entries")
    fun getAllEntries(): Flow<List<CacheEntry>>

    @Query("DELETE FROM cache_entries WHERE media_id = :mediaId")
    suspend fun deleteByMediaId(mediaId: String)

    @Query("SELECT COALESCE(SUM(size_bytes), 0) FROM cache_entries WHERE cache_type = :cacheType")
    suspend fun getTotalSizeByType(cacheType: String): Long

    @Query("""
        SELECT ce.* FROM cache_entries ce
        INNER JOIN media_items mi ON ce.media_id = mi.id
        WHERE ce.cache_type = 'VIDEO'
        ORDER BY mi.last_played_at ASC
        LIMIT 1
    """)
    suspend fun getOldestVideoCacheEntry(): CacheEntry?
}
