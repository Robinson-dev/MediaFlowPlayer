package com.mediaflow.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "cache_entries",
    foreignKeys = [
        ForeignKey(
            entity = MediaEntity::class,
            parentColumns = ["id"],
            childColumns = ["media_id"],
            onDelete = ForeignKey.CASCADE,
        )
    ],
    indices = [Index("expires_at")]
)
data class CacheEntry(
    @PrimaryKey
    @ColumnInfo(name = "media_id") val mediaId: String,
    @ColumnInfo(name = "local_path") val localPath: String,
    @ColumnInfo(name = "downloaded_at") val downloadedAt: Long,
    @ColumnInfo(name = "expires_at") val expiresAt: Long,
    @ColumnInfo(name = "size_bytes") val sizeBytes: Long = 0L,
    @ColumnInfo(name = "cache_type", defaultValue = "AUDIO") val cacheType: String = "AUDIO",
)
