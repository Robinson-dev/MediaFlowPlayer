package com.mediaflow.data.local.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import com.mediaflow.data.local.entity.PlaylistEntity
import com.mediaflow.data.local.entity.PlaylistItemEntity
import com.mediaflow.data.local.entity.PlaylistWithItems
import kotlinx.coroutines.flow.Flow

@Dao
interface PlaylistDao {

    @Upsert
    suspend fun upsertPlaylist(playlist: PlaylistEntity)

    @Query("DELETE FROM playlists WHERE id = :id")
    suspend fun deletePlaylist(id: String)

    @Query("SELECT * FROM playlists ORDER BY updated_at DESC")
    fun getAllPlaylists(): Flow<List<PlaylistEntity>>

    @Transaction
    @Query("SELECT * FROM playlists WHERE id = :playlistId")
    fun getPlaylistWithItems(playlistId: String): Flow<PlaylistWithItems?>

    @Transaction
    @Query("SELECT * FROM playlists ORDER BY updated_at DESC")
    fun getAllPlaylistsWithItems(): Flow<List<PlaylistWithItems>>

    @Upsert
    suspend fun upsertItem(item: PlaylistItemEntity)

    @Query("DELETE FROM playlist_items WHERE playlist_id = :playlistId AND media_id = :mediaId")
    suspend fun removeItem(playlistId: String, mediaId: String)

    @Query("UPDATE playlist_items SET position = :position WHERE playlist_id = :playlistId AND media_id = :mediaId")
    suspend fun updateItemPosition(playlistId: String, mediaId: String, position: Int)
}
