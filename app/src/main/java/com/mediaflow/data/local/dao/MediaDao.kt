package com.mediaflow.data.local.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Query
import androidx.room.Upsert
import com.mediaflow.data.local.entity.MediaEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface MediaDao {

    @Upsert
    suspend fun upsertAll(items: List<MediaEntity>)

    @Query("SELECT * FROM media_items ORDER BY title ASC")
    fun getAll(): Flow<List<MediaEntity>>

    @Query("SELECT * FROM media_items WHERE id = :id")
    suspend fun getById(id: String): MediaEntity?

    @Query("DELETE FROM media_items WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM media_items WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<String>)

    @Query("SELECT * FROM media_items WHERE is_favorite = 1 ORDER BY title ASC")
    fun getFavorites(): Flow<List<MediaEntity>>

    @Query("SELECT id, file_path, file_modified_at, is_favorite, last_played_at, created_at FROM media_items WHERE source = 'LOCAL'")
    suspend fun getLocalFileIndex(): List<LocalFileIndex>

    data class LocalFileIndex(
        val id: String,
        val file_path: String?,
        val file_modified_at: Long?,
        val is_favorite: Boolean,
        val last_played_at: Long?,
        val created_at: Long,
    )
}
