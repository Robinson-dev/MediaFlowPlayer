package com.mediaflow.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.mediaflow.domain.model.Source

@Entity(
    tableName = "media_items",
    indices = [
        Index("source"),
        Index("is_favorite"),
        Index(value = ["last_played_at"], orders = [Index.Order.DESC]),
        Index("media_type"),
    ]
)
data class MediaEntity(
    @PrimaryKey
    val id: String,
    val title: String,
    val artist: String?,
    val album: String?,
    @ColumnInfo(name = "duration_ms") val durationMs: Long = 0L,
    val source: Source,
    @ColumnInfo(name = "file_path") val filePath: String?,
    @ColumnInfo(name = "drive_file_id") val driveFileId: String?,
    @ColumnInfo(name = "mime_type") val mimeType: String,
    @ColumnInfo(name = "size_bytes") val sizeBytes: Long = 0L,
    @ColumnInfo(name = "is_favorite") val isFavorite: Boolean = false,
    @ColumnInfo(name = "last_played_at") val lastPlayedAt: Long?,
    @ColumnInfo(name = "file_modified_at") val fileModifiedAt: Long?,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "media_type", defaultValue = "AUDIO") val mediaType: String = "AUDIO",
)
